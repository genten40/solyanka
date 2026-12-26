package com.solyanka.api;

import net.minecraft.server.world.ServerWorld;

/**
 * Контракт модуля Solyanka.
 *
 * <p>Ядро ({@code solyanka}) не знает о конкретных модулях: оно находит их через
 * точку входа {@code "solyanka"} в {@code fabric.mod.json} каждого мода-модуля
 * и вызывает {@link #onInitialize()}. Поэтому модули можно ставить и убирать по
 * отдельности — неиспользуемый код просто не попадёт в игру.
 *
 * <p>Порядок гарантирован ядром: сначала {@code ConfigManager.load()}, затем
 * {@link #onInitialize()} всех модулей, затем подписка на события и регистрация
 * команд.
 */
public interface SolyankaModule {

    /** Технический ID модуля: {@code multipliers}, {@code enchant}, {@code mobs}, {@code arrows}. */
    String id();

    /** Человеческое название для {@code /solyanka modules}. */
    String displayName();

    /** Зарегистрировать механики и подписки модуля (вызывается один раз при старте). */
    void onInitialize();

    /** Тик сервера (20 раз в секунду); вызывается только если модуль включён. */
    default void onServerTick(ServerWorld world) {
    }

    /** Сервер остановлен — сбросить состояние. */
    default void onServerStopped() {
    }

    /** Конфигурация перечитана ({@code /solyanka reload}). */
    default void onReload() {
    }
}
