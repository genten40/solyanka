package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.FoodListener;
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
            player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                    net.minecraft.entity.effect.StatusEffects.HUNGER, 30 * 20, 1, false, true, true));
            if (m <= 0.2) {
                player.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(
                        net.minecraft.entity.effect.StatusEffects.NAUSEA, 10 * 20, 0, false, true, true));
            }
        }
        int cap = Math.max(1, cfgInt("mechanics.C17_foodCap"));
        float newHunger = (float) Math.min(Math.max(hunger * m, 0.0), cap);
        float newSaturation = (float) Math.min(Math.max(saturation * m, 0.0), cap);
        return new float[]{newHunger, newSaturation};
    }
}
