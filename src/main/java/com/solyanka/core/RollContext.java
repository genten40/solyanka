package com.solyanka.core;

import net.minecraft.entity.player.PlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Контекст одного «броска» множителя и защита от рекурсии (B2).
 *
 * Ключевые правила из ТЗ:
 *  - Множитель применяется только к действиям игрока (не мобы, не автоматика).
 *  - Рекурсия запрещена: эффекты, вызванные множителем (доп. блоки, урон, дроп),
 *    не должны генерировать новые броски. Для этого используется флаг processing.
 *  - При m == 1.0 поведение полностью ванильное, без сообщений и звуков.
 *
 * Реализация флага:
 *  - ThreadLocal<Boolean> processing — действует на весь поток серверного тика,
 *    т.е. любые вложенные вызовы (в том числе через события Fabric) видят флаг;
 *  - дополнительно глубина nesting-а (int) для повторного входа из разных механик.
 */
public final class RollContext {

    private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

    /** Идентификаторы последних сработавших «внутренних» действий по игроку (короткий cooldown). */
    private static final Map<UUID, Long> LAST_ACTION_TICK = new HashMap<>();

    private RollContext() {}

    /** Активна ли сейчас внутренняя обработка (запрет повторного броска). */
    public static boolean isProcessing() {
        return DEPTH.get() > 0;
    }

    public static int depth() {
        return DEPTH.get();
    }

    /** Выполнить действие, помеченное как «внутреннее» (без новых бросков). */
    public static void runInternal(Runnable action) {
        DEPTH.set(DEPTH.get() + 1);
        try {
            action.run();
        } finally {
            DEPTH.set(DEPTH.get() - 1);
        }
    }

    /** Аналогично, но с возвращаемым значением. */
    public static <T> T callInternal(java.util.function.Supplier<T> action) {
        DEPTH.set(DEPTH.get() + 1);
        try {
            return action.get();
        } finally {
            DEPTH.set(DEPTH.get() - 1);
        }
    }

    /** Сбросить состояние (при остановке сервера — на всякий случай). */
    public static void reset() {
        DEPTH.remove();
        LAST_ACTION_TICK.clear();
    }

    /**
     * Может ли игрок сейчас получить новый бросок.
     * Не-игроки и «внутренние» вызовы бросков не получают.
     */
    public static boolean canRoll(PlayerEntity player) {
        if (player == null) return false;
        if (isProcessing()) return false;
        return true;
    }
}
