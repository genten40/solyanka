package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «тик игрока» (C-06 плавание, C-26 элитры, C-27 прыжок,
 * C-28 движение, C-35 сон).
 *
 * Механики этого типа сами решают, когда делать бросок (по состоянию игрока
 * и по собственным кулдаунам), чтобы не генерировать тысячи бросков в секунду.
 */
public interface PlayerTickListener {

    void onPlayerTick(ServerPlayerEntity player);
}
