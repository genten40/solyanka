package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-35 «Сон».
 *
 * При m &gt; 1 спящий игрок получает бонусные эффекты (Regeneration,
 * Saturation, Haste) на {@code mechanics.C35_bonusTicks} тиков.
 * При m ≥ 10 ночь пропускается: время сдвигается к рассвету, и игрок
 * просыпается отдохнувшим.
 *
 * Бросок выполняется один раз за сон (кулдаун 600 тиков).
 */
public final class SleepMechanic extends AbstractMechanic implements PlayerTickListener {

    public SleepMechanic() {
        super("C-35", "C35_sleep");
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        if (!player.isSleeping()) {
            return;
        }
        if (!PlayerState.tryCooldown(player, "C35", 600)) {
            return;
        }
        double m = roll(player);
        if (m < 1.0) {
            // Неудача: кошмар — сон не даёт бонусов, зато вешает слабость.
            if (!penaltiesOn()) {
                return;
            }
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 200, 0,
                    false, true, true));
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 160, 0,
                    false, true, true));
            // СВОЙ провал сна по ступеням: средняя — слабость, тяжёлая —
            // кошмар будит, катастрофа — ещё и тьма наяву.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.WEAKNESS, m, 200, 0);
            }
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                player.wakeUp(true, false);
            }
            if (Mishap.atLeast(m, Mishap.Tier.CATASTROPHE)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.DARKNESS, m, 120, 0);
            }
            return;
        }
        if (m == 1.0) {
            return;
        }
        int ticks = Math.max(100, cfgInt("mechanics.C35_bonusTicks"));
        int amplifier = (int) Math.min(Math.floor(Math.log10(m) * 2.0), 3);
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, ticks, amplifier,
                false, true, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SATURATION, Math.max(20, ticks / 10), 0,
                false, true, true));
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, ticks, amplifier,
                false, true, true));

        if (m >= 10.0 && player.getWorld() instanceof ServerWorld world && world.isNight()) {
            long dayStart = (world.getTimeOfDay() / 24000L) * 24000L;
            world.setTimeOfDay(dayStart + 24000L + 1000L);
        }
    }
}
