package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShieldListener;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-20 «Блокирование щитом»: поглощение урона умножается на m
 * (кап {@code mechanics.C20_shieldCap}). Итоговое поглощение всё равно
 * ограничивается входящим уроном в ванильной логике щита.
 */
public final class ShieldMechanic extends AbstractMechanic implements ShieldListener {

    public ShieldMechanic() {
        super("C-20", "C20_shield_block");
    }

    @Override
    public float modifyShieldBlock(ServerPlayerEntity player, float blockedDamage, double m) {
        if (m == 1.0) {
            return blockedDamage;
        }
        int cap = Math.max(1, cfgInt("mechanics.C20_shieldCap"));
        return (float) Math.min(Math.max(blockedDamage * m, 0.0), cap);
    }
}
