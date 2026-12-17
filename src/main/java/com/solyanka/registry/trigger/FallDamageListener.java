package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок получил урон от падения» (C-04).
 */
public interface FallDamageListener {

    /** @return true — урон отменяется полностью (игрок подбрасывается вверх) */
    boolean cancelsFallDamage(ServerPlayerEntity player, float fallDistance, double m);

    /** @return множитель урона от падения */
    float modifyFallDamageMultiplier(ServerPlayerEntity player, float multiplier, double m);
}
