package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ItemUseListener;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-23 «Телепортация (эндер-перл / хорус)».
 *
 * При m &gt; 1 дистанция телепортации увеличивается: эндер-перл несёт игрока
 * по направлению взгляда (с проверкой коллизий и ванильным уроном 5), хорус
 * телепортирует на увеличенное расстояние в случайную сторону.
 * Кап дополнительной дистанции — {@code mechanics.C23_maxTeleport}.
 */
public final class TeleportMechanic extends AbstractMechanic implements ItemUseListener {

    public TeleportMechanic() {
        super("C-23", "C23_teleport");
    }

    @Override
    public boolean acceptsItem(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (stack.isOf(Items.ENDER_PEARL)) {
            // По просьбе: на эндер-пёрлы иксы не распространяются.
            return cfgBool("mechanics.C23_enderPearl");
        }
        return stack.isOf(Items.CHORUS_FRUIT);
    }

    @Override
    public ActionResult onUseItem(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack, double m) {
        boolean pearl = stack.isOf(Items.ENDER_PEARL);
        boolean chorus = stack.isOf(Items.CHORUS_FRUIT);
        if (!pearl && !chorus) {
            return ActionResult.PASS;
        }
        boolean lucky = m > 1.0;
        if (!lucky) {
            // Неудача: перл/хорус иногда «уводит не туда» — случайная точка рядом.
            if (m == 1.0 || !penaltiesOn() || player.getRandom().nextDouble() >= 1.0 - m) {
                return ActionResult.PASS;
            }
        }
        int cap = Math.max(1, cfgInt("mechanics.C23_maxTeleport"));
        double base = pearl ? 24.0 : 8.0;
        double distance = lucky ? Math.min(base * m, cap + base) : 8.0;
        Vec3d destination = (pearl && lucky)
                ? lookTarget(player, world, distance)
                : randomTarget(player, world, distance);

        player.requestTeleport(destination.x, destination.y, destination.z);
        player.fallDistance = 0.0f;
        if (!lucky) {
            // Неудача: перенос «в никуда» — вверх, откуда больно падать.
            // Высота — по ступени: мелочь подбрасывает, катастрофа уносит
            // под облака.
            double up = switch (Mishap.tier(m)) {
                case SOFT -> 3.0;
                case MEDIUM -> 8.0;
                case HARD -> 14.0;
                default -> 24.0;
            };
            player.requestTeleport(destination.x, destination.y + up, destination.z);
            player.fallDistance = 0.0f;
            // СВОЙ провал переноса: точка в небе, дальше — честное падение.
            Mishap.damage(player, m, 2.0, world.getDamageSources().fall());
        }
        // Перл всегда бьёт по пять единиц, но на неудаче добавлять к падению
        // это же наказание дважды нельзя — только со ступени «тяжело».
        if (pearl && (lucky || Mishap.atLeast(m, Mishap.Tier.HARD))) {
            player.damage(world.getDamageSources().fall(), 5.0f);
        }
        if (!player.getAbilities().creativeMode) {
            stack.decrement(1);
        }
        world.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT,
                SoundCategory.PLAYERS, 1.0f, 1.0f);
        return ActionResult.SUCCESS;
    }

    private static Vec3d lookTarget(ServerPlayerEntity player, ServerWorld world, double distance) {
        Vec3d start = player.getPos().add(0.0, player.getStandingEyeHeight(), 0.0);
        Vec3d end = start.add(player.getRotationVec(1.0f).multiply(distance));
        HitResult hit = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        Vec3d point = hit.getType() == HitResult.Type.MISS ? end : hit.getPos();
        return point.subtract(player.getRotationVec(1.0f).multiply(1.0));
    }

    private static Vec3d randomTarget(ServerPlayerEntity player, ServerWorld world, double distance) {
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = world.random.nextDouble() * Math.PI * 2.0;
            Vec3d offset = new Vec3d(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
            Vec3d candidate = player.getPos().add(offset);
            if (world.isSpaceEmpty(player, player.getBoundingBox().offset(offset))) {
                return candidate;
            }
        }
        return player.getPos();
    }
}
