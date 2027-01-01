package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.EffectListener;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-11 «Зелья».
 *
 * Длительность эффекта умножается на m с капом
 * {@code mechanics.C11_maxDurationHours} (8 часов).
 * Амплификатор растёт медленно (логарифмически) — «сила» эффекта не
 * масштабируется линейно, чтобы зелья не ломали баланс.
 */
public final class PotionMechanic extends AbstractMechanic implements EffectListener {

    public PotionMechanic() {
        super("C-11", "C11_potions");
    }

    @Override
    public StatusEffectInstance modifyEffect(ServerPlayerEntity player, StatusEffectInstance effect, double m) {
        if (m == 1.0) {
            return effect;
        }
        if (m < 1.0 && penaltiesOn()) {
            // СВОЙ провал зелья: варка испорчена — вместо пользы яд и тошнота.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.NAUSEA, m, 80, 0);
            }
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.POISON, m, 100, 0);
            }
        }
        long maxTicks = (long) Math.max(1, cfgInt("mechanics.C11_maxDurationHours")) * 3600L * 20L;
        long duration = Math.round(effect.getDuration() * m);
        duration = Math.max(1L, Math.min(duration, maxTicks));
        int maxAmplifier = Math.max(0, cfgInt("mechanics.C11_maxAmplifier"));
        int bonus = 0;
        if (m > 1.0) {
            bonus = (int) Math.min(Math.max(0, Math.floor(m) - 1), maxAmplifier);
        }
        int amplifier = Math.min(effect.getAmplifier() + bonus, maxAmplifier);
        return new StatusEffectInstance(effect.getEffectType(), (int) Math.min(duration, Integer.MAX_VALUE),
                amplifier, effect.isAmbient(), effect.shouldShowParticles(), effect.shouldShowIcon());
    }
}
