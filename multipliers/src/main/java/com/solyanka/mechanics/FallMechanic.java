package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.FallDamageListener;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-04 «Падение».
 *
 *  m &gt; 1: урон от падения обнуляется, игрок подбрасывается вверх на
 *         clamp(m, 1, 64) блоков с эффектом Slow Falling.
 *  m &lt; 1: урон увеличивается по формуле урон × (1 + (1−m) × 4).
 */
public final class FallMechanic extends AbstractMechanic implements FallDamageListener {

    public FallMechanic() {
        super("C-04", "C04_fall_damage");
    }

    @Override
    public boolean cancelsFallDamage(ServerPlayerEntity player, float fallDistance, double m) {
        if (m <= 1.0 || fallDistance < 3.0f) {
            return false;
        }
        double maxLaunch = Math.max(1, cfgInt("mechanics.C04_maxLaunch"));
        double launch = Math.min(m, maxLaunch);
        // Скорость подброса ограничена физикой: 1 блок ≈ 0.42 м/с вверх.
        double velocity = Math.min(launch * 0.42, 3.0);
        player.setVelocity(player.getVelocity().x, velocity, player.getVelocity().z);
        player.velocityModified = true;
        player.fallDistance = 0.0f;
        int duration = 100 + (int) Math.min(launch * 4, 400);
        if (m >= 3.0) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, duration, 0,
                    false, true, true));
        }
        return true;
    }

    @Override
    public float modifyFallDamageMultiplier(ServerPlayerEntity player, float multiplier, double m) {
        if (m >= 1.0) {
            return multiplier;
        }
        return (float) (multiplier * (1.0 + (1.0 - m) * 4.0));
    }
}
