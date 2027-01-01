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

    /**
     * Высота отскока в блоках — по общей кривой силы.
     *
     * <p>10× → 6 блоков, 100× → 20, 1000× → 45, 10000× → 80 (потолок
     * {@code mechanics.C04_maxLaunch}). Раньше высота считалась как
     * {@code min(m·0.42, 3.0)} по скорости, то есть упиралась в 3.0 уже
     * на 8× — из-за этого 1.5× и 173× ощущались одинаково.
     */
    public static double launchHeight(double m, double maxBlocks) {
        double height = com.solyanka.core.Power.curve(m, 6.0, 20.0, 45.0, 80.0);
        return Math.min(height, Math.max(1.0, maxBlocks));
    }

    /** Вертикальная скорость подброса под нужную высоту (g ≈ 0.08 блок/тик²). */
    public static double launchVelocity(double heightBlocks) {
        return Math.min(4.0, 0.4 * Math.sqrt(Math.max(0.0, heightBlocks)));
    }

    @Override
    public boolean cancelsFallDamage(ServerPlayerEntity player, float fallDistance, double m) {
        if (m <= 1.0 || fallDistance < 3.0f) {
            // Ниже трёх блоков ванильное падение и так не бьёт — множителю
            // нечего прощать. Это и есть ответ на «упал и не понял, что было».
            return false;
        }
        double height = launchHeight(m, cfgInt("mechanics.C04_maxLaunch"));
        double velocity = launchVelocity(height);
        player.setVelocity(player.getVelocity().x, velocity, player.getVelocity().z);
        player.velocityModified = true;
        player.fallDistance = 0.0f;
        // Slow Falling теперь всегда: отскок на 80 блоков без него — это смерть,
        // а не удача. Длительность — по высоте.
        int duration = (int) Math.min(1200, 60 + height * 8);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, duration, 0,
                false, true, true));
        // Отскок должен быть ВИДЕН и СЛЫШЕН: раньше на 1.5× и на 173× экран
        // показывал одно и то же «ничего».
        com.solyanka.core.Mishap.particles(player,
                net.minecraft.particle.ParticleTypes.CLOUD, 8 + (int) Math.min(48, height));
        player.getWorld().playSound(null, player.getBlockPos(),
                net.minecraft.sound.SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH,
                net.minecraft.sound.SoundCategory.PLAYERS,
                (float) Math.min(1.0, 0.4 + height / 100.0), 1.0f);
        if (height >= 6.0) {
            player.sendMessage(net.minecraft.text.Text.translatable(
                            "solyanka.fall.launch",
                            com.solyanka.core.MultiplierRoll.format(m),
                            String.format(java.util.Locale.ROOT, "%.0f", height))
                    .formatted(net.minecraft.util.Formatting.AQUA), true);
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
