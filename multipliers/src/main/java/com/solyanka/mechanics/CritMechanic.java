package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.AttackListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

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
            if (damage > 0.0f) {
                Karma.hurt(player, m, 0.6);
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
