package com.solyanka.registry.trigger;

import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «на игрока накладывается эффект зелья» (C-11).
 */
public interface EffectListener {

    /** @return изменённый эффект (длительность/усиление) */
    StatusEffectInstance modifyEffect(ServerPlayerEntity player, StatusEffectInstance effect, double m);
}
