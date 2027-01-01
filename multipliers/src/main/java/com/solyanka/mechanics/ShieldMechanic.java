package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShieldListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

/**
 * C-20 «Блокирование щитом».
 *
 * <p>Множитель меняет износ щита: при удаче (m &gt; 1) щит изнашивается
 * в m раз медленнее, при неудаче — быстрее (не более чем в
 * {@code mechanics.C20_maxWear} раз). Раньше было наоборот: удачный бросок
 * ломал щит, а неудачный — берёг. Исправлено в 1.2.9.
 */
public final class ShieldMechanic extends AbstractMechanic implements ShieldListener {

    public ShieldMechanic() {
        super("C-20", "C20_shield_block");
    }

    @Override
    public float modifyShieldBlock(ServerPlayerEntity player, float blockedDamage, double m) {
        if (m == 1.0 || blockedDamage <= 0.0f) {
            return blockedDamage;
        }
        int cap = Math.max(1, cfgInt("mechanics.C20_shieldCap"));
        double factor;
        if (m > 1.0) {
            // Удача: щит держит удар и почти не изнашивается.
            factor = Math.max(1.0 / m, 0.05);
        } else {
            if (!penaltiesOn()) {
                return blockedDamage;
            }
            double maxWear = Math.max(1.0, cfgDouble("mechanics.C20_maxWear"));
            factor = Math.min(maxWear, 1.0 / Math.max(m, com.solyanka.core.MultiplierRoll.MIN));
            // Щит не удержал — удар прошёл по руке.
            Karma.hurt(player, m, 1.5);
        }
        return (float) Math.min(Math.max(blockedDamage * factor, 0.0), cap);
    }
}
