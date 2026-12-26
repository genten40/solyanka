package com.solyanka.smart;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.BlockOps;
import com.solyanka.core.SolyankaEntityData;
import com.solyanka.core.TpsGuard;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.RangedAttackMob;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Модуль E1: ядро SmartBrain.
 *
 * Что делает:
 *  - память о последней известной позиции цели ({@code MobEntity.setPositionTarget})
 *    — моб продолжает идти к укрытию игрока, а не теряет интерес;
 *  - тактики конкретных мобов (E2–E7): скелеты, зомби, эндермены, пауки,
 *    криперы, ведьмы;
 *  - бюджет вычислений: не более {@code smartMobs.aiBudgetMsPerTick} мс на тик
 *    (с учётом TPS-Guard) и радиус активности {@code smartMobs.smartRadius};
 *  - каждый моб обрабатывается не чаще, чем раз в 10 тиков.
 *
 * Никаких новых сущностей: всё хранится в данных ванильных мобов
 * ({@link SolyankaEntityData}).
 */
public final class SmartBrain {

    /** Признак «мы сейчас вызываем выстрел союзника» — защита от рекурсии залпа. */
    private static final ThreadLocal<Boolean> VOLLEY = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** Паутина, поставленная пауками: позиция → тик, когда её нужно убрать. */
    private static final Map<ServerWorld, Map<BlockPos, Long>> WEBS = new HashMap<>();

    private static final UUID STEALTH_SPEED = UUID.fromString("1b6f2b9c-0a8f-4d3c-9a7e-4d1e8f0a2b31");

    private SmartBrain() {
    }

    /** Включён ли умный ИИ. */
    public static boolean enabled() {
        return !"off".equalsIgnoreCase(ConfigManager.get().getStr("smartMobs.mode"));
    }

    // ------------------------------------------------------------------
    // Главный цикл
    // ------------------------------------------------------------------

    /** Вызывается раз в серверный тик для каждого мира. */
    public static void tick(ServerWorld world) {
        cleanupWebs(world);
        if (!enabled()) {
            return;
        }
        double budgetMs = Math.max(0.5, ConfigManager.get().getDouble("smartMobs.aiBudgetMsPerTick"));
        long budgetNanos = (long) (budgetMs * 1_000_000.0 * TpsGuard.budgetScale());
        long start = System.nanoTime();
        int radius = Math.max(8, ConfigManager.get().getInt("smartMobs.smartRadius"));
        long time = world.getTime();

        for (ServerPlayerEntity player : world.getPlayers()) {
            if (!player.isAlive() || player.isSpectator()) {
                continue;
            }
            Box box = player.getBoundingBox().expand(radius);
            for (MobEntity mob : world.getEntitiesByClass(MobEntity.class, box, SmartBrain::isSmartCandidate)) {
                if (System.nanoTime() - start > budgetNanos) {
                    return;
                }
                if ((mob.getId() + time) % 10 != 0) {
                    continue;
                }
                try {
                    process(world, mob, player);
                } catch (RuntimeException ignored) {
                    // Ошибка одной тактики не должна ломать тик сервера.
                }
            }
        }
    }

    /** Каких мобов вообще обрабатываем. */
    private static boolean isSmartCandidate(MobEntity mob) {
        if (!mob.isAlive() || mob.isRemoved() || mob.hasVehicle()) {
            return false;
        }
        return mob instanceof ZombieEntity
                || mob instanceof AbstractSkeletonEntity
                || mob instanceof EndermanEntity
                || mob instanceof CreeperEntity
                || mob instanceof SpiderEntity
                || mob instanceof WitchEntity;
    }

    private static void process(ServerWorld world, MobEntity mob, ServerPlayerEntity player) {
        initTraits(mob);
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        updateMemory(world, mob, target);

        if (mob instanceof ZombieEntity zombie) {
            zombieTactics(world, zombie, target);
        } else if (mob instanceof CreeperEntity creeper) {
            creeperTactics(world, creeper, player);
        } else if (mob instanceof EndermanEntity enderman) {
            endermanTactics(world, enderman, target, player);
        } else if (mob instanceof SpiderEntity spider) {
            spiderTactics(world, spider, target);
        } else if (mob instanceof WitchEntity witch) {
            witchTactics(world, witch);
        }
    }

    // ------------------------------------------------------------------
    // Инициализация особенностей при первом тике
    // ------------------------------------------------------------------

    /** Выдать мобу его особенности (идемпотентно). */
    private static void initTraits(MobEntity mob) {
        SolyankaEntityData data = (SolyankaEntityData) mob;
        if (data.solyanka$getBool("smartInit")) {
            return;
        }
        data.solyanka$setBool("smartInit", true);

        if (mob instanceof AbstractSkeletonEntity skeleton) {
            // E2: часть скелетов вооружена и мечом — тогда работает ближний бой.
            if (ConfigManager.get().getBool("smartMobs.skeletonMelee")
                    && skeleton.getRandom().nextDouble() < 0.25) {
                ItemStack bow = skeleton.getMainHandStack();
                if (bow.isOf(Items.BOW)) {
                    skeleton.setStackInHand(Hand.OFF_HAND, bow.copy());
                    skeleton.setStackInHand(Hand.MAIN_HAND, new ItemStack(
                            skeleton.getRandom().nextBoolean() ? Items.IRON_SWORD : Items.STONE_SWORD));
                }
            }
            // Модуль F: скелеты иногда стреляют особыми стрелами.
            double chance = ConfigManager.get().getDouble("arrows.skeletonSpawnChance");
            if (ConfigManager.get().getBool("arrows.enabled") && skeleton.getRandom().nextDouble() < chance) {
                if (skeleton.getRandom().nextBoolean()) {
                    data.solyanka$setBool("arrowHoming", true);
                } else {
                    data.solyanka$setBool("arrowExplosive", true);
                }
            }
        } else if (mob instanceof SpiderEntity spider) {
            data.solyanka$setInt("webCharges", Math.max(0, ConfigManager.get().getInt("smartMobs.spiderWebCharges")));
            if (ConfigManager.get().getBool("smartMobs.spiderWeb")) {
                spider.setCanPickUpLoot(spider.canPickUpLoot());
            }
        }
    }

    // ------------------------------------------------------------------
    // E1: память о цели
    // ------------------------------------------------------------------

    private static void updateMemory(ServerWorld world, MobEntity mob, LivingEntity target) {
        SolyankaEntityData data = (SolyankaEntityData) mob;
        int memoryTicks = Math.max(20, ConfigManager.get().getInt("smartMobs.memoryTicks"));
        if (mob.canSee(target)) {
            data.solyanka$setInt("seenTick", (int) world.getTime());
            data.solyanka$setInt("memX", target.getBlockX());
            data.solyanka$setInt("memY", target.getBlockY());
            data.solyanka$setInt("memZ", target.getBlockZ());
            mob.setPositionTarget(target.getBlockPos(), memoryTicks);
            return;
        }
        long seenAt = data.solyanka$getInt("seenTick");
        if (seenAt <= 0 || world.getTime() - seenAt > memoryTicks || !data.solyanka$has("memX")) {
            return;
        }
        BlockPos remembered = new BlockPos(data.solyanka$getInt("memX"), data.solyanka$getInt("memY"),
                data.solyanka$getInt("memZ"));
        mob.setPositionTarget(remembered, memoryTicks);
        if (mob.getNavigation().isIdle()) {
            mob.getNavigation().startMovingTo(remembered.getX() + 0.5, remembered.getY(), remembered.getZ() + 0.5, 1.0);
        }
    }

    // ------------------------------------------------------------------
    // E3: зомби
    // ------------------------------------------------------------------

    private static void zombieTactics(ServerWorld world, ZombieEntity zombie, LivingEntity target) {
        String variant = ZombieVariants.of(zombie);
        if (ZombieVariants.MINER.equals(variant) && ConfigManager.get().getBool("smartMobs.zombieMiner")) {
            int perTick = Math.max(1, ConfigManager.get().getInt("smartMobs.minerBlocksPerTick"));
            if (!zombie.canSee(target) || zombie.getNavigation().isIdle()) {
                mineTowards(world, zombie, target, perTick);
            }
        }
        if (ZombieVariants.JUMPER.equals(variant) && ConfigManager.get().getBool("smartMobs.zombieJumper")) {
            if ((zombie.horizontalCollision || zombie.getVelocity().lengthSquared() < 0.001)
                    && target.getY() > zombie.getY() + 0.6
                    && zombie.isOnGround()) {
                zombie.getJumpControl().setActive();
            }
        }
    }

    /** Шахтёр: пробивает до N блоков по прямой к цели. */
    private static void mineTowards(ServerWorld world, ZombieEntity zombie, LivingEntity target, int limit) {
        if (!ConfigManager.get().getBool("performance.respectMobGriefing") || BlockOps.mobGriefingAllowed(world)) {
            // ok — либо гриферинг не ограничен, либо разрешён правилом мира
        } else {
            return;
        }
        Vec3d from = new Vec3d(zombie.getX(), zombie.getEyeY(), zombie.getZ());
        Vec3d to = new Vec3d(target.getX(), target.getY() + 1.0, target.getZ());
        Vec3d delta = to.subtract(from);
        double distance = delta.length();
        if (distance < 1.0 || distance > 24.0) {
            return;
        }
        Vec3d step = delta.multiply(1.0 / distance);
        int broken = 0;
        for (double travelled = 1.0; travelled < distance && broken < limit; travelled += 1.0) {
            Vec3d point = from.add(step.multiply(travelled));
            BlockPos pos = BlockPos.ofFloored(point);
            if (!BlockOps.isPosLoaded(world, pos)) {
                return;
            }
            BlockState state = world.getBlockState(pos);
            if (state.isAir() || !BlockOps.isBreakable(world, pos)) {
                continue;
            }
            world.breakBlock(pos, false, zombie);
            broken++;
            if (broken >= limit) {
                return;
            }
        }
    }

    // ------------------------------------------------------------------
    // E5: криперы (стелс)
    // ------------------------------------------------------------------

    private static void creeperTactics(ServerWorld world, CreeperEntity creeper, ServerPlayerEntity player) {
        if (!ConfigManager.get().getBool("smartMobs.creeperStealth")) {
            return;
        }
        double range = Math.max(4.0, ConfigManager.get().getDouble("smartMobs.creeperStealthRange"));
        double distance = creeper.distanceTo(player);
        if (distance > range) {
            removeStealth(creeper);
            return;
        }
        boolean noticed = isNoticed(player, creeper);
        EntityAttributeInstance speed = creeper.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (!noticed) {
            // Игрок не смотрит: крипер подкрадывается быстрее и не шипит.
            if (speed != null && speed.getModifier(STEALTH_SPEED) == null) {
                speed.addTemporaryModifier(new EntityAttributeModifier(STEALTH_SPEED, "solyanka_stealth",
                        0.25, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
            }
            if (distance > 1.5) {
                creeper.setFuseSpeed(-1);
            }
        } else {
            removeStealth(creeper);
            if (distance <= 6.0 && !creeper.isIgnited()) {
                creeper.setFuseSpeed(1);
            }
        }
    }

    private static void removeStealth(CreeperEntity creeper) {
        EntityAttributeInstance speed = creeper.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(STEALTH_SPEED) != null) {
            speed.removeModifier(STEALTH_SPEED);
        }
    }

    /** Смотрит ли игрок на моба (поле зрения ~70° + прямая видимость). */
    private static boolean isNoticed(ServerPlayerEntity player, LivingEntity mob) {
        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d direction = mob.getPos().add(0.0, mob.getHeight() * 0.5, 0.0)
                .subtract(player.getEyePos()).normalize();
        if (look.dotProduct(direction) < 0.34) {
            return false;
        }
        if (!(player.getWorld() instanceof ServerWorld world)) {
            return false;
        }
        HitResult hit = world.raycast(new RaycastContext(player.getEyePos(), mob.getEyePos(),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------
    // E4: эндермены
    // ------------------------------------------------------------------

    private static void endermanTactics(ServerWorld world, EndermanEntity enderman, LivingEntity target,
                                        ServerPlayerEntity player) {
        // Кража кровати у спящего игрока.
        if (ConfigManager.get().getBool("smartMobs.endermanBedSteal") && player.isSleeping()
                && enderman.distanceTo(player) <= 8.0) {
            stealBed(world, enderman, player);
        }
        // Лодка: эндермен в воде садится в ближайшую лодку и гребёт к цели.
        if (ConfigManager.get().getBool("smartMobs.endermanBoat")) {
            if (enderman.isTouchingWater() && enderman.getVehicle() == null) {
                BoatEntity boat = null;
                double best = Double.MAX_VALUE;
                for (BoatEntity candidate : world.getEntitiesByClass(BoatEntity.class,
                        enderman.getBoundingBox().expand(8.0), b -> !b.hasPassengers())) {
                    double distance = enderman.squaredDistanceTo(candidate);
                    if (distance < best) {
                        best = distance;
                        boat = candidate;
                    }
                }
                if (boat != null) {
                    enderman.startRiding(boat, true);
                }
            }
            if (enderman.getVehicle() instanceof BoatEntity boat) {
                steerBoat(boat, target);
            }
        }
        // Строительство из несомого блока.
        if (ConfigManager.get().getBool("smartMobs.endermanBlocks")) {
            buildStairs(world, enderman, target, player);
        }
    }

    private static void stealBed(ServerWorld world, EndermanEntity enderman, ServerPlayerEntity player) {
        if (ConfigManager.get().getBool("performance.respectMobGriefing") && !BlockOps.mobGriefingAllowed(world)) {
            return;
        }
        BlockPos center = player.getBlockPos();
        for (BlockPos pos : BlockPos.iterate(center.add(-4, -2, -4), center.add(4, 2, 4))) {
            BlockState state = world.getBlockState(pos);
            if (state.isIn(net.minecraft.registry.tag.BlockTags.BEDS)) {
                if (!BlockOps.isPosLoaded(world, pos)) {
                    return;
                }
                world.breakBlock(pos, false, enderman);
                player.wakeUp();
                return;
            }
        }
    }

    private static void steerBoat(BoatEntity boat, LivingEntity target) {
        Vec3d toTarget = target.getPos().subtract(boat.getPos());
        double horizontal = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
        if (horizontal < 1.0E-4) {
            return;
        }
        float desiredYaw = (float) (Math.toDegrees(Math.atan2(-toTarget.x, toTarget.z)));
        boat.setYaw(desiredYaw);
        boat.setInputs(false, false, true, false);
        Vec3d forward = new Vec3d(-Math.sin(Math.toRadians(desiredYaw)), 0.0, Math.cos(Math.toRadians(desiredYaw)));
        boat.setVelocity(boat.getVelocity().add(forward.multiply(0.04)));
    }

    private static void buildStairs(ServerWorld world, EndermanEntity enderman, LivingEntity target,
                                    ServerPlayerEntity player) {
        BlockState carried = enderman.getCarriedBlock();
        if (carried == null || carried.isAir()) {
            return;
        }
        boolean blocked = enderman.horizontalCollision
                || (enderman.isOnGround() && target.getY() > enderman.getY() + 1.4);
        if (!blocked) {
            return;
        }
        if (ConfigManager.get().getBool("performance.respectMobGriefing") && !BlockOps.mobGriefingAllowed(world)) {
            return;
        }
        BlockPos base = enderman.getBlockPos().down();
        if (!world.getBlockState(base).isAir() || !BlockOps.canModify(world, player, base)) {
            return;
        }
        world.setBlockState(base, carried, 3);
        enderman.setCarriedBlock(null);
        enderman.setPositionTarget(target.getBlockPos(), 200);
    }

    // ------------------------------------------------------------------
    // E6: пауки
    // ------------------------------------------------------------------

    private static void spiderTactics(ServerWorld world, SpiderEntity spider, LivingEntity target) {
        if (!ConfigManager.get().getBool("smartMobs.spiderWeb")) {
            return;
        }
        SolyankaEntityData data = (SolyankaEntityData) spider;
        int charges = data.solyanka$getInt("webCharges");
        if (charges <= 0 || spider.distanceTo(target) > 5.0) {
            return;
        }
        if (ConfigManager.get().getBool("performance.respectMobGriefing") && !BlockOps.mobGriefingAllowed(world)) {
            return;
        }
        BlockPos webPos = target.getBlockPos();
        if (!world.getBlockState(webPos).isAir() || !BlockOps.isPosLoaded(world, webPos)) {
            return;
        }
        world.setBlockState(webPos, Blocks.COBWEB.getDefaultState(), 3);
        data.solyanka$setInt("webCharges", charges - 1);
        int lifetime = Math.max(20, ConfigManager.get().getInt("smartMobs.spiderWebLifetimeSeconds") * 20);
        WEBS.computeIfAbsent(world, w -> new HashMap<>()).put(webPos.toImmutable(), world.getTime() + lifetime);
    }

    private static void cleanupWebs(ServerWorld world) {
        Map<BlockPos, Long> webs = WEBS.get(world);
        if (webs == null || webs.isEmpty()) {
            return;
        }
        long now = world.getTime();
        Iterator<Map.Entry<BlockPos, Long>> iterator = webs.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<BlockPos, Long> entry = iterator.next();
            if (entry.getValue() > now) {
                continue;
            }
            if (BlockOps.isPosLoaded(world, entry.getKey())
                    && world.getBlockState(entry.getKey()).isOf(Blocks.COBWEB)) {
                world.setBlockState(entry.getKey(), Blocks.AIR.getDefaultState(), 3);
            }
            iterator.remove();
        }
    }

    // ------------------------------------------------------------------
    // E7: ведьмы
    // ------------------------------------------------------------------

    private static void witchTactics(ServerWorld world, WitchEntity witch) {
        if (!ConfigManager.get().getBool("smartMobs.witchHeal")) {
            return;
        }
        double range = Math.max(4.0, ConfigManager.get().getDouble("smartMobs.witchHealRange"));
        for (LivingEntity ally : world.getEntitiesByClass(LivingEntity.class, witch.getBoundingBox().expand(range),
                candidate -> candidate != witch
                        && candidate.isAlive()
                        && !(candidate instanceof PlayerEntity)
                        && candidate instanceof Monster
                        && candidate.getHealth() < candidate.getMaxHealth() * 0.75f)) {
            if (!witch.canSee(ally)) {
                continue;
            }
            // Нежить лечится зельем урона (инверсия лечения), живые мобы — зельем лечения.
            boolean undead = ally instanceof ZombieEntity || ally instanceof AbstractSkeletonEntity;
            witch.addStatusEffect(new StatusEffectInstance(undead ? StatusEffects.INSTANT_DAMAGE
                    : StatusEffects.INSTANT_HEALTH, 1, 1), witch);
            ally.addStatusEffect(new StatusEffectInstance(undead ? StatusEffects.INSTANT_DAMAGE
                    : StatusEffects.INSTANT_HEALTH, 1, 1), witch);
            witch.setDrinking(false);
            return;
        }
    }

    // ------------------------------------------------------------------
    // E2: залп скелетов
    // ------------------------------------------------------------------

    /**
     * Вызывается после выстрела скелета: до {@code smartMobs.volleySize}
     * скелетов рядом стреляют по той же цели одновременно.
     */
    public static void onSkeletonShot(AbstractSkeletonEntity shooter, LivingEntity target) {
        if (VOLLEY.get() || target == null || !ConfigManager.get().getBool("smartMobs.skeletonVolley")) {
            return;
        }
        if (!(shooter.getWorld() instanceof ServerWorld world)) {
            return;
        }
        int size = Math.max(1, ConfigManager.get().getInt("smartMobs.volleySize"));
        int fired = 1;
        VOLLEY.set(Boolean.TRUE);
        try {
            for (AbstractSkeletonEntity ally : world.getEntitiesByClass(AbstractSkeletonEntity.class,
                    shooter.getBoundingBox().expand(16.0), other -> other != shooter && other.isAlive())) {
                if (fired >= size) {
                    break;
                }
                if (ally.getTarget() != target || !ally.canSee(target)) {
                    continue;
                }
                followerShoot(ally, target);
                fired++;
            }
        } finally {
            VOLLEY.set(Boolean.FALSE);
        }
    }

    /** Выстрел союзника по команде (без рекурсивного залпа). */
    private static void followerShoot(AbstractSkeletonEntity ally, LivingEntity target) {
        ((RangedAttackMob) ally).attack(target, 1.0f);
    }

    /** Очистка состояния при остановке сервера. */
    public static void reset() {
        WEBS.clear();
    }

    /** Служебное: количество отслеживаемых паутин (для /solyanka stats). */
    public static int trackedWebs() {
        int total = 0;
        for (Map<BlockPos, Long> map : WEBS.values()) {
            total += map.size();
        }
        return total;
    }

    /** UUID моба для отладки (не используется в логике). */
    public static UUID debugId(Entity entity) {
        return entity.getUuid();
    }
}
