package com.solyanka.core;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Контекст зачарования в столе (C-24).
 *
 * {@code EnchantmentScreenHandler#generateEnchantments} не знает игрока,
 * поэтому игрок запоминается в {@code onButtonClick} и используется
 * при формировании списка чар.
 */
public final class EnchantTableContext {

    private static final ThreadLocal<ServerPlayerEntity> PLAYER = new ThreadLocal<>();

    private EnchantTableContext() {
    }

    public static void set(ServerPlayerEntity player) {
        PLAYER.set(player);
    }

    public static ServerPlayerEntity get() {
        return PLAYER.get();
    }

    public static void clear() {
        PLAYER.remove();
    }
}
