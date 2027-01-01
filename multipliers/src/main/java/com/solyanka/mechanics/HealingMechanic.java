package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.HealListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-21 «Лечение»: эффективность лечения умножается на m
 * (кап {@code mechanics.C21_healCap}). Не может превысить максимальное
 * здоровье — это делает ванильная {@code LivingEntity#heal}.
 */
public final class HealingMechanic extends AbstractMechanic implements HealListener {

    public HealingMechanic() {
        super("C-21", "C21_healing");
    }

    @Override
    public float modifyHeal(ServerPlayerEntity player, float amount, double m) {
        if (m == 1.0 || amount <= 0.0f) {
            return amount;
        }
        if (m < 1.0 && penaltiesOn()) {
            // СВОЙ провал лечения. Ступени: мягкая — лечит меньше (×m),
            // тяжёлая — вместо лечения яд, катастрофа — не лечит вообще.
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.POISON, m, 100, 0);
            }
            if (Mishap.atLeast(m, Mishap.Tier.CATASTROPHE)) {
                return 0.0f;
            }
        }
        int cap = Math.max(1, cfgInt("mechanics.C21_healCap"));
        return (float) Math.min(Math.max(amount * m, 0.0), cap);
    }
}
