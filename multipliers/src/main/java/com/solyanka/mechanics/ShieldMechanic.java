package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShieldListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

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
            // Ступени: мелочь — удар проходит чуть глубже, дальше растёт
            // и добавляется износ щита, на катастрофе он трещит по швам.
            factor = switch (Mishap.tier(m)) {
                case SOFT -> 1.2;
                case MEDIUM -> 1.7;
                case HARD -> Math.min(maxWear, 3.0);
                default -> maxWear;
            };
            // СВОЙ провал щита: он не удержал удар и трещит — при глубоком
            // провале разлетается в щепки прямо в руке.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.wear(player, net.minecraft.entity.EquipmentSlot.OFFHAND, m,
                        Mishap.atLeast(m, Mishap.Tier.CATASTROPHE) ? 16.0 : 4.0);
            }
        }
        return (float) Math.min(Math.max(blockedDamage * factor, 0.0), cap);
    }
}
