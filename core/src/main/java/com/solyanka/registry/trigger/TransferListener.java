package com.solyanka.registry.trigger;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок забрал результат из слота» (C-14 крафт, C-15 печка/варка,
 * C-22 торговля, C-25 наковальня, C-33 точило).
 *
 * Действия внутри чужих GUI автоматически игнорируются: хуки вызываются только
 * из ванильных обработчиков экранов (модуль D, изоляция от Upgrader Items).
 */
public interface TransferListener {

    /** Источник передачи предмета. */
    enum Source {
        CRAFTING,
        FURNACE,
        BREWING,
        ANVIL,
        TRADE,
        GRINDSTONE
    }

    /**
     * @param result предмет, который получает игрок (можно изменять)
     */
    void onTakeResult(ServerPlayerEntity player, Source source, ItemStack result, double m);

    /**
     * Касается ли механику этот источник (крафт, печка, наковальня…).
     * Иначе бросок не делается — иначе «иксы крафта» выпадали при торговле.
     */
    default boolean supports(Source source) {
        return true;
    }
}
