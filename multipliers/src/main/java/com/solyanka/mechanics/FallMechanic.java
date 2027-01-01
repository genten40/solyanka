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
 *  m &lt; 1: урон увеличивается в 1 + 8·severity раз (severity = −log10 m),
 *         то есть 0.5 → ×3.4, 0.2 → ×6.6, 0.01 → ×17, 0.0001 → ×33.
 *         Дополнительно короткое падение (от 1.5 блока) тоже бьёт: множитель
 *         действует на «минимальный» урон, поэтому падение с двух блоков
 *         при глубоком провале убивает (см. {@code LivingEntityMixin}).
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
        // СВОЙ провал падения: земля бьёт в разы сильнее, и даже короткое
        // падение (2 блока) при глубоком провале убивает (см. миксин).
        // Ступени: подвернул ногу — больнее вдвое; катастрофа — земля
        // встречает как бетон, без брони не выжить.
        double factor = switch (com.solyanka.core.Mishap.tier(m)) {
            case SOFT -> 1.8;
            case MEDIUM -> Math.min(10.0, 1.0 + com.solyanka.core.Karma.severity(m) * 5.0);
            case HARD -> Math.min(40.0, 1.0 + com.solyanka.core.Karma.severity(m) * 8.0);
            default -> 40.0;
        };
        if (com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD)) {
            // Кости хрустят — слышно на всю округу.
            com.solyanka.core.Mishap.sound(player,
                    net.minecraft.sound.SoundEvents.ENTITY_PLAYER_HURT_FREEZE, 0.7f, 0.5f);
        }
        return (float) (multiplier * factor);
    }
}
