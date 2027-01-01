package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.AttackListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-13 «Критический удар».
 *
 * Шанс крита растёт с множителем (до значения из конфига), сила крита
 * растёт логарифмически — так «иксы» не превращаются в мгновенную смерть
 * любого моба, но ощутимо усиливают удары.
 */
public final class CritMechanic extends AbstractMechanic implements AttackListener {

    public CritMechanic() {
        super("C-13", "C13_critical_hit");
    }

    @Override
    public float modifyAttackDamage(ServerPlayerEntity player, LivingEntity target, float damage, double m) {
        if (m < 1.0) {
            // СВОЙ провал крита по ступеням: замах сорвался — удар слабее;
            // ощутимый провал ещё и тупит оружие, тяжёлый — рука немеет.
            if (damage > 0.0f) {
                if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                    Mishap.wearMainHand(player, m, 1.0);
                }
                if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                    Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.WEAKNESS, m, 100, 0);
                }
                return damage * 0.85f;
            }
            return damage;
        }
        if (m == 1.0 || damage <= 0.0f) {
            return damage;
        }
        double maxChance = cfgDouble("mechanics.C13_maxCritChance");
        if (maxChance <= 0.0) {
            maxChance = 0.75;
        }
        double chance = Math.min((m - 1.0) * 0.15, maxChance);
        if (player.getRandom().nextDouble() >= chance) {
            return damage;
        }
        double strength = 1.5 + Math.log10(Math.max(m, 1.0)) * 0.8;
        if (m >= 100.0) {
            strength += 1.5;
        }
        return (float) (damage * Math.min(strength, 4.0));
    }
}
