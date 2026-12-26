package com.solyanka.core;

/**
 * Подавление дропа для одного события (C-01: при m &lt; 1 шанс дропа равен m).
 *
 * Механика взводит флаг, а общий расчёт коэффициента дропа превращает его
 * в коэффициент 0.0 — предметы не выпадают, но блок ломается.
 */
public final class DropSuppression {

    private static final ThreadLocal<Boolean> SUPPRESSED = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private DropSuppression() {
    }

    public static void suppress() {
        SUPPRESSED.set(Boolean.TRUE);
    }

    /** Забрать флаг (сбрасывается при чтении). */
    public static boolean consume() {
        boolean value = SUPPRESSED.get();
        SUPPRESSED.set(Boolean.FALSE);
        return value;
    }

    public static void clear() {
        SUPPRESSED.set(Boolean.FALSE);
    }
}
