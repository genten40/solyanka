package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.FoodListener;
import com.solyanka.core.Mishap;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-17 «Еда»: насыщение и восстановление голода умножаются на m
 * (кап {@code mechanics.C17_foodCap}).
 *
 * Значения передаются обратно в {@code HungerManagerMixin} через
 * {@link com.solyanka.core.FoodContext} — так ванильный расчёт насыщения
 * переиспользуется без дублирования формул.
 */
public final class FoodMechanic extends AbstractMechanic implements FoodListener {

    public FoodMechanic() {
        super("C-17", "C17_food");
    }

    @Override
    public float[] modifyFood(ServerPlayerEntity player, int hunger, float saturation, double m) {
        if (m == 1.0) {
            return new float[]{hunger, saturation};
        }
        if (m < 1.0 && penaltiesOn()) {
            // СВОЙ провал еды: несварение — голод не восполнился, а тошнит.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.HUNGER, m, 30 * 20, 1);
            }
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.NAUSEA, m, 10 * 20, 0);
            }
        }
        int cap = Math.max(1, cfgInt("mechanics.C17_foodCap"));
        float newHunger = (float) Math.min(Math.max(hunger * m, 0.0), cap);
        float newSaturation = (float) Math.min(Math.max(saturation * m, 0.0), cap);
        return new float[]{newHunger, newSaturation};
    }
}
