package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок лечится» (C-21).
 */
public interface HealListener {

    /** @return изменённое количество здоровья */
    float modifyHeal(ServerPlayerEntity player, float amount, double m);
}
