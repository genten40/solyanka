package com.solyanka.core;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Контекст взятия предмета из точила (C-33).
 *
 * Ванильный слот точила — анонимный класс, поэтому игрок передаётся
 * в обработчик выдачи опыта через этот контекст.
 */
public final class GrindstoneContext {

    private static final ThreadLocal<ServerPlayerEntity> PLAYER = new ThreadLocal<>();

    private GrindstoneContext() {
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
