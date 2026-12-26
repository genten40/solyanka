package com.solyanka.registry.trigger;

import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок получает урон» (C-34 обратная полярность).
 */
public interface IncomingDamageListener {

    /** @return изменённый урон */
    float modifyIncomingDamage(ServerPlayerEntity player, DamageSource source, float amount, double m);
}
