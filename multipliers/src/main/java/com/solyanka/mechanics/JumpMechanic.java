package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-27 «Прыжок».
 *
 * При m &gt; 1 высота прыжка умножается на m (скорость растёт как √m,
 * с физическим капом). При m &lt; 1 прыжок становится ниже.
 * Slow Falling не накладывается: он делал прыжок неуправляемым.
 */
public final class JumpMechanic extends AbstractMechanic implements PlayerTickListener {

    /** Максимальная вертикальная скорость прыжка (м/тик). */
    private static final double MAX_JUMP_VELOCITY = 2.0;

    public JumpMechanic() {
        super("C-27", "C27_jump");
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        boolean onGround = player.isOnGround();
        boolean wasOnGround = PlayerState.get(player, "C27_ground") > 0.5;
        PlayerState.set(player, "C27_ground", onGround ? 1.0 : 0.0, 5);
        if (onGround || !wasOnGround) {
            return;
        }
        Vec3d velocity = player.getVelocity();
        if (velocity.y <= 0.05) {
            return;
        }
        // Прыжок — самое частое действие в игре; чтобы «иксы» не сыпались
        // на каждый прыжок, бросок не чаще раза в 2 секунды.
        if (!PlayerState.tryCooldown(player, "C27roll", 40)) {
            return;
        }
        double m = roll(player);
        if (m == 1.0) {
            return;
        }
        if (m > 1.0) {
            double factor = Math.min(Math.sqrt(m), 100.0);
            player.setVelocity(velocity.x, Math.min(velocity.y * factor, MAX_JUMP_VELOCITY), velocity.z);
            player.velocityModified = true;
            // Slow Falling больше не накладывается: он ломал управление прыжком
            // (игрок «зависал» в воздухе). Прыжок только выше/ниже. (фикс 1.1.1)
        } else {
            player.setVelocity(velocity.x, velocity.y * Math.max(m, 0.15), velocity.z);
            player.velocityModified = true;
            // СВОЙ провал прыжка: прыжок ниже всегда, а хромота — со средней
            // ступени (мелкий провал не должен превращать игру в ходьбу).
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.SLOWNESS, m, 60, 0);
            }
        }
    }
}
