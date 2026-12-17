package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок заблокировал удар щитом» (C-20).
 */
public interface ShieldListener {

    /**
     * @param blockedDamage урон, который был заблокирован щитом
     * @return новое значение заблокированного урона (используется для износа щита)
     */
    float modifyShieldBlock(ServerPlayerEntity player, float blockedDamage, double m);
}
