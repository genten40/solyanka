package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.UUID;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-06 «Плавание».
 *
 *  m &gt; 1: скорость умножается на clamp(m, 1, C06_maxSpeedMultiplier)
 *         на 3 секунды (модификатор атрибута скорости передвижения).
 *  m ≥ 100: дополнительно «торпеда» — рывок вперёд до 64 блоков
 *         с проверкой коллизий (луч останавливается на первом препятствии).
 */
public final class SwimMechanic extends AbstractMechanic implements PlayerTickListener {

    private static final UUID SPEED_MODIFIER = UUID.fromString("1f6c9c62-9f14-4b0e-9a58-6a0e9c1a6c01");
    private static final String COOLDOWN_KEY = "C06";

    public SwimMechanic() {
        super("C-06", "C06_swimming");
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        if (!player.isTouchingWater() && !player.isSwimming()) {
            return;
        }
        int boostTicks = Math.max(20, cfgInt("mechanics.C06_boostTicks"));
        if (!PlayerState.tryCooldown(player, COOLDOWN_KEY, boostTicks)) {
            return;
        }
        double m = roll(player);
        if (m == 1.0) {
            return;
        }
        if (m < 1.0) {
            // Неудача: вода «тяжёлая» — вместо ускорения замедление.
            if (!penaltiesOn()) {
                return;
            }
            double slow = Math.max(0.25, m);
            PlayerState.applyTemporaryAttributeModifier(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, SPEED_MODIFIER,
                    "solyanka_swim", slow - 1.0, EntityAttributeModifier.Operation.MULTIPLY_TOTAL, boostTicks);
            PlayerState.set(player, "C06_boost", slow, boostTicks);
            // СВОЙ провал плавания: воздух выбивает тем сильнее, чем глубже
            // провал (не «всегда ноль» — иначе тонешь на каждом броске).
            if (player.isTouchingWater()) {
                Mishap.stealAir(player, m);
            }
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.SLOWNESS, m, 60, 1);
            }
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                Mishap.damage(player, m, 1.5,
                        ((ServerWorld) player.getWorld()).getDamageSources().drown());
            }
            return;
        }
        double cap = Math.max(1.0, cfgDouble("mechanics.C06_maxSpeedMultiplier"));
        double factor = Math.min(m, cap);
        PlayerState.applyTemporaryAttributeModifier(player, EntityAttributes.GENERIC_MOVEMENT_SPEED, SPEED_MODIFIER,
                "solyanka_swim", factor - 1.0, EntityAttributeModifier.Operation.MULTIPLY_TOTAL, boostTicks);
        PlayerState.set(player, "C06_boost", factor, boostTicks);

        if (m >= 100.0) {
            torpedo(player);
        }
    }

    /** Рывок «торпеда»: 64 блока по направлению взгляда, но не сквозь блоки. */
    private static void torpedo(ServerPlayerEntity player) {
        ServerWorld world = (ServerWorld) player.getWorld();
        Vec3d start = player.getPos();
        Vec3d look = player.getRotationVec(1.0f);
        Vec3d end = start.add(look.multiply(64.0));
        HitResult hit = world.raycast(new RaycastContext(start.add(0.0, player.getStandingEyeHeight(), 0.0),
                end.add(0.0, player.getStandingEyeHeight(), 0.0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        Vec3d destination = hit.getType() == HitResult.Type.MISS ? end : hit.getPos();
        Vec3d safe = destination.subtract(look.multiply(1.0));
        player.requestTeleport(safe.x, safe.y, safe.z);
        player.setVelocity(look.multiply(1.2));
        player.velocityModified = true;
        player.fallDistance = 0.0f;
    }
}
