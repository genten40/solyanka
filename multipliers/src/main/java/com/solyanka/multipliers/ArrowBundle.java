package com.solyanka.multipliers;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.config.ConfigManager;
import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * Поведение стрел в моде «Иксы» (C-18).
 *
 * <p>Множитель действует на обычную ванильную стрельбу игрока:
 * <ul>
 *   <li>при m ≥ {@code mechanics.C18_volleyFrom} вылетает не одна стрела,
 *       а <b>пучок</b> — стрелы идут плотной группой в одном направлении
 *       (это не «веер», а именно связка);</li>
 *   <li>при m ≥ {@code mechanics.C18_homingThreshold} <b>весь пучок</b>
 *       самонаводится;</li>
 *   <li>при m ≥ {@code mechanics.C18_explosiveThreshold} <b>весь пучок</b>
 *       взрывается при попадании (в моба и в блок), радиус растёт с множителем.</li>
 * </ul>
 *
 * <p>Если установлен мод «Стрелы» (или включён {@code arrows.takeOverShooting}),
 * иксы на стрелы не действуют — стрельбой занимается тот мод.
 */
public final class ArrowBundle {

    /** Множитель, с которым летит стрела. */
    public static final String KEY_MULT = "c18_m";
    /** Стрела самонаводится. */
    public static final String KEY_HOMING = "c18_homing";
    /** Стрела взрывается при попадании. */
    public static final String KEY_EXPLOSIVE = "c18_explosive";
    /** Стрела из пучка (не запускает новый бросок). */
    public static final String KEY_BUNDLE = "c18_bundle";

    private static final double GOLDEN_ANGLE = 2.399963229728653;

    /** Счётчик взрывов за текущий тик (защита от «ядерного пучка»). */
    private static long explosionTick = Long.MIN_VALUE;
    private static int explosionsThisTick = 0;

    private ArrowBundle() {
    }

    /**
     * Должны ли иксы молчать на стрелах: да, если стрельбой управляет
     * мод «Стрелы» (у него есть свои механики/предметы) или так задано в конфиге.
     */
    public static boolean iksOffForArrows() {
        if (ConfigManager.get().getBool("arrows.takeOverShooting")) {
            return true;
        }
        return ModuleRegistry.ids().contains("arrows") && ModuleRegistry.mechanicCount("arrows") > 0;
    }

    /** Повесить на стрелу свойства по выпавшему множителю. */
    public static void configure(ArrowEntity arrow, double m) {
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        data.solyanka$setDouble(KEY_MULT, m);
        if (m >= ConfigManager.get().getDouble("mechanics.C18_homingThreshold")) {
            data.solyanka$setBool(KEY_HOMING, true);
        }
        if (m >= ConfigManager.get().getDouble("mechanics.C18_explosiveThreshold")) {
            data.solyanka$setBool(KEY_EXPLOSIVE, true);
        }
    }

    /**
     * Сколько стрел в пучке — по общей кривой силы ({@link com.solyanka.core.Power}).
     *
     * <p>Якоря: 10× → 8, 100× → 32, 1000× → 96, 10000× → 160.
     * Прежний максимум (32) достигается уже на 100×, а 10000× стреляет в
     * 5 раз большим пучком и в 3 раза более сильными взрывами — вместе это
     * даёт ~117× по «мощности залпа» (см. BALANCE.md), как и требуется.
     */
    public static int bundleSize(double m) {
        int cap = Math.max(2, ConfigManager.get().getInt("mechanics.C18_maxArrows"));
        return Math.min(cap, com.solyanka.core.Power.curveInt(m, 8, 32, 96, 160, 2));
    }

    /**
     * Создать пучок: остальные стрелы летят рядом, в том же направлении.
     * Вызывается из {@code TickQueue}, когда основная стрела уже в мире.
     */
    public static void spawnBundle(ServerPlayerEntity player, ArrowEntity base, int extra, double m) {
        if (!(base.getWorld() instanceof ServerWorld world) || base.isRemoved()) {
            return;
        }
        Vec3d velocity = base.getVelocity();
        if (velocity.lengthSquared() < 1.0E-6) {
            return;
        }
        Vec3d dir = velocity.normalize();
        // Базис, перпендикулярный направлению полёта.
        Vec3d helper = Math.abs(dir.y) > 0.9 ? new Vec3d(1.0, 0.0, 0.0) : new Vec3d(0.0, 1.0, 0.0);
        Vec3d right = dir.crossProduct(helper).normalize();
        Vec3d up = right.crossProduct(dir).normalize();
        double speed = velocity.length();

        for (int i = 0; i < extra; i++) {
            double angle = i * GOLDEN_ANGLE;
            double radius = 0.22 * Math.sqrt(i + 1.0);
            Vec3d offset = right.multiply(Math.cos(angle) * radius).add(up.multiply(Math.sin(angle) * radius));
            ArrowEntity arrow = new ArrowEntity(world, player);
            arrow.setPos(base.getX() + offset.x, base.getY() + offset.y, base.getZ() + offset.z);
            // Пучок: то же направление, без разброса по углу.
            arrow.setVelocity(dir.x * speed, dir.y * speed, dir.z * speed,
                    (float) speed, 0.0f);
            arrow.setDamage(base.getDamage());
            arrow.setCritical(base.isCritical());
            SolyankaEntityData data = (SolyankaEntityData) arrow;
            data.solyanka$setBool(KEY_BUNDLE, true);
            configure(arrow, m);
            world.spawnEntity(arrow);
        }
    }

    /** Тик стрелы: самонаведение и взрыв при попадании в блок. */
    public static void tick(ArrowEntity arrow, ServerWorld world) {
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        if (data.solyanka$getBool(KEY_HOMING)) {
            if (arrow.age > 240) {
                // Стрела наводилась слишком долго и никого не нашла — прекращаем.
                data.solyanka$setBool(KEY_HOMING, false);
            } else {
                steer(arrow, world);
            }
        }
        if (data.solyanka$getBool(KEY_EXPLOSIVE)
                && arrow.age > 2
                && arrow.getVelocity().lengthSquared() < 0.01
                && !arrow.isRemoved()) {
            // Скорость упала — стрела воткнулась в блок/землю.
            explode(arrow, world);
        }
    }

    /** Попадание в сущность: взрыв (если положено). */
    public static void onHit(ArrowEntity arrow, ServerWorld world) {
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        if (data.solyanka$getBool(KEY_EXPLOSIVE)) {
            explode(arrow, world);
        }
    }

    // ------------------------------------------------------------------
    // Внутренности
    // ------------------------------------------------------------------

    /** Довернуть стрелу к ближайшей цели (не более N градусов за тик). */
    private static void steer(ArrowEntity arrow, ServerWorld world) {
        LivingEntity target = findTarget(arrow, world);
        if (target == null) {
            return;
        }
        Vec3d from = arrow.getPos();
        Vec3d to = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
        Vec3d velocity = arrow.getVelocity();
        double speed = velocity.length();
        if (speed < 1.0E-4) {
            return;
        }
        Vec3d desired = to.subtract(from).normalize();
        Vec3d current = velocity.normalize();
        double dot = Math.max(-1.0, Math.min(1.0, current.dotProduct(desired)));
        double angle = Math.acos(dot);
        double maxTurn = Math.toRadians(Math.max(0.5,
                ConfigManager.get().getDouble("mechanics.C18_homingTurnDegPerTick")));
        Vec3d next = current;
        if (angle > maxTurn) {
            double t = maxTurn / angle;
            next = current.multiply(1.0 - t).add(desired.multiply(t)).normalize();
        } else {
            next = desired;
        }
        arrow.setVelocity(next.x * speed, next.y * speed, next.z * speed);
        arrow.velocityModified = true;
    }

    /** Ближайшая подходящая цель в радиусе наведения. */
    private static LivingEntity findTarget(ArrowEntity arrow, ServerWorld world) {
        double range = Math.max(4.0, ConfigManager.get().getDouble("mechanics.C18_homingRange"));
        Entity owner = arrow.getOwner();
        List<Entity> candidates = world.getOtherEntities(arrow, arrow.getBoundingBox().expand(range));
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Entity entity : candidates) {
            if (!(entity instanceof LivingEntity living) || living == owner) {
                continue;
            }
            if (!living.isAlive() || living.isSpectator()) {
                continue;
            }
            if (owner != null && living.isTeammate(owner)) {
                continue;
            }
            double distance = arrow.squaredDistanceTo(living);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = living;
            }
        }
        return best;
    }

    /** Взорвать стрелу. Радиус растёт с множителем: 1000× и 10000× заметно отличаются. */
    /** Базовый радиус взрыва при 1× — как у ТНТ (4 блока диаметра). */
    private static final double BASE_EXPLOSION_RADIUS = 2.0;
    /** Базовый урон взрыва при 1×. */
    private static final double BASE_EXPLOSION_DAMAGE = 8.0;

    /**
     * Радиус взрыва: объём растёт ровно в m раз, значит радиус — в ∛m.
     *
     * <p>1× → 2, 10× → 4.3, 100× → 9.3, 1000× → 20, 10000× → 43 блока.
     * Это и есть «в 10 000 раз сильнее»: во столько же раз больше объём,
     * в котором всё умирает. Потолок — {@code mechanics.C18_explosionRadiusMax}.
     */
    public static double explosionRadius(double m) {
        double maxRadius = ConfigManager.get().getDouble("mechanics.C18_explosionRadiusMax");
        return Math.min(maxRadius, BASE_EXPLOSION_RADIUS * Math.cbrt(Math.max(1.0, m)));
    }

    /** Урон взрыва одной стрелы: ровно в m раз больше базового (1.7.0, было 3.5…25 без связи с m). */
    public static double explosionPower(double m) {
        double powerMax = ConfigManager.get().getDouble("mechanics.C18_explosionPowerMax");
        return Math.min(powerMax, BASE_EXPLOSION_DAMAGE * Math.max(1.0, m));
    }

    /**
     * «Мощность залпа» — сколько вреда наносит один выстрел целиком:
     * число стрел × площадь взрыва × сила взрыва.
     *
     * <p>Требование игрока: 10000× должно быть примерно в 100 раз мощнее 100×.
     * Считается функцией, чтобы это проверял selftest, а не глаз.
     */
    public static double volleyPower(double m) {
        double radius = explosionRadius(m);
        return bundleSize(m) * radius * radius * explosionPower(m);
    }

    private static void explode(ArrowEntity arrow, ServerWorld world) {
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        data.solyanka$setBool(KEY_EXPLOSIVE, false);
        data.solyanka$setBool(KEY_HOMING, false);
        if (arrow.isRemoved()) {
            return;
        }
        double m = Math.max(1.0, data.solyanka$getDouble(KEY_MULT));
        // Радиус и сила — по общей кривой: 10× → 3.5, 100× → 7.3 (прежний
        // максимум!), 1000× → 13, 10000× → 20. Потолки из конфига остаются
        // последней страховкой. Ключи …RadiusBase/…PerLog больше не используются
        // (оставлены, чтобы не ломать старые конфиги).
        float radius = (float) explosionRadius(m);
        float power = (float) explosionPower(m);

        double x = arrow.getX();
        double y = arrow.getBodyY(0.5);
        double z = arrow.getZ();
        arrow.discard();

        if (!allowExplosion(world)) {
            world.spawnParticles(net.minecraft.particle.ParticleTypes.CRIT, x, y, z, 8, 0.3, 0.3, 0.3, 0.05);
            return;
        }
        boolean breakBlocks = ConfigManager.get().getBool("mechanics.C18_explosiveBreakBlocks");
        if (breakBlocks) {
            // Разрушать блоки взрывом — осознанный выбор игрока, тогда ведём себя как ТНТ.
            // Разрушение мира силой 80 000 сотрёт сервер — для блоков ограничиваем
            // силу, для сущностей она остаётся пропорциональной множителю.
            world.createExplosion(arrow, x, y, z, Math.min(32.0f, power), World.ExplosionSourceType.TNT);
            return;
        }
        // Обычный режим: бьём только мобов, блоки целы, стрелок не страдает.
        areaDamage(arrow, world, x, y, z, radius, power);
        int particles = (int) Math.min(80, 12 + Math.round(power * 5.0));
        world.spawnParticles(net.minecraft.particle.ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticles(net.minecraft.particle.ParticleTypes.EXPLOSION, x, y, z, particles,
                radius * 0.35, radius * 0.35, radius * 0.35, 0.0);
        world.playSound(null, x, y, z, net.minecraft.sound.SoundEvents.ENTITY_GENERIC_EXPLODE,
                net.minecraft.sound.SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    /**
     * Урон по площади вокруг точки взрыва.
     *
     * <p>Умышленно не используем ванильный {@code createExplosion} в режиме «без
     * разрушений»: там стрелок попадает под свой же взрыв, если стреляет в упор.
     * Здесь урон распределяем сами — по убыванию к краю радиуса, — и стрелка
     * никогда не задеваем.
     */
    private static void areaDamage(ArrowEntity arrow, ServerWorld world,
                                   double x, double y, double z, float radius, float power) {
        Entity owner = arrow.getOwner();
        DamageSource source = world.getDamageSources().explosion(arrow, owner);
        Box box = new Box(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        Vec3d center = new Vec3d(x, y, z);
        for (Entity entity : world.getOtherEntities(arrow, box)) {
            if (entity == owner || !(entity instanceof LivingEntity living) || !living.isAlive()) {
                continue;
            }
            double distance = living.getPos().distanceTo(center);
            if (distance > radius) {
                continue;
            }
            if (owner != null && living.isTeammate(owner)) {
                continue;
            }
            float falloff = (float) Math.max(0.15, 1.0 - distance / radius);
            // power уже умножен на m, поэтому урон взрыва тоже растёт ровно в m раз.
            living.damage(source, Math.max(1.0f, power * 4.0f * falloff));
            if (!living.isAlive()) {
                continue;
            }
            Vec3d push = living.getPos().subtract(center);
            if (push.lengthSquared() < 1.0E-6) {
                push = new Vec3d(0.0, 1.0, 0.0);
            }
            // Отталкивание — параметр взрыва, но физика не терпит скорости
            // в десятки блоков за тик: ограничиваем только толчок, не урон.
            push = push.normalize().multiply(Math.min(2.0, 0.35 * power * falloff));
            living.addVelocity(push.x, push.y + 0.25, push.z);
            living.velocityModified = true;
        }
    }

    /** Ограничение числа взрывов за тик, чтобы пучок не убивал сервер. */
    private static boolean allowExplosion(ServerWorld world) {
        long now = world.getTime();
        if (now != explosionTick) {
            explosionTick = now;
            explosionsThisTick = 0;
        }
        int limit = Math.max(1, ConfigManager.get().getInt("mechanics.C18_explosionsPerTick"));
        if (explosionsThisTick >= limit) {
            return false;
        }
        explosionsThisTick++;
        return true;
    }
}
