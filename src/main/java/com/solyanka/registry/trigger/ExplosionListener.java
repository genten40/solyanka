package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок вызвал взрыв» (C-19).
 */
public interface ExplosionListener {

    /** @return множитель силы взрыва */
    float modifyExplosionPower(ServerPlayerEntity player, double m);
}
