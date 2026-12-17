package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.IncomingDamageListener;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-34 «Входящий урон (обратная полярность)».
 *
 * m &gt; 1 — неудача: урон по игроку увеличивается (кап
 * {@code mechanics.C34_incomingCap}).
 * m &lt; 1 — повезло: урон уменьшается пропорционально m.
 *
 * Урон не может стать отрицательным; отражение и броня считаются ванильно.
 */
public final class IncomingDamageMechanic extends AbstractMechanic implements IncomingDamageListener {

    public IncomingDamageMechanic() {
        super("C-34", "C34_incoming_damage");
    }

    @Override
    public float modifyIncomingDamage(ServerPlayerEntity player, DamageSource source, float amount, double m) {
        if (m == 1.0 || amount <= 0.0f) {
            return amount;
        }
        int cap = Math.max(1, cfgInt("mechanics.C34_incomingCap"));
        return (float) Math.min(Math.max(amount * m, 0.0), cap);
    }
}
