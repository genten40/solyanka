package com.solyanka.core;

import java.util.HashMap;
import java.util.Map;

/**
 * Контекст текущего действия игрока (B2).
 *
 * Некоторые механики применяются не в точке броска, а глубже в ванильном коде
 * (например, длительность зелья меняется в момент добавления эффекта, лечение —
 * в {@code LivingEntity#heal}, еда — в {@code HungerManager#eat}). Чтобы передать
 * туда уже выпавший множитель, не делая повторный бросок, используется этот
 * потокобезопасный контекст.
 *
 * Все значения живут только внутри одного синхронного вызова серверного потока.
 */
public final class ActionContext {

    /** Ключ: выпитая игроком порция зелья (C-11). */
    public static final String POTION = "potion";
    /** Ключ: лечение игрока (C-21). */
    public static final String HEAL = "heal";
    /** Ключ: приём пищи (C-17). */
    public static final String FOOD = "food";
    /** Ключ: блокирование щитом (C-20). */
    public static final String SHIELD = "shield";
    /** Ключ: входящий урон (C-34). */
    public static final String INCOMING = "incoming";

    private static final ThreadLocal<Map<String, Double>> VALUES =
            ThreadLocal.withInitial(HashMap::new);

    private ActionContext() {
    }

    /** Записать значение (0 — отсутствие значения). */
    public static void set(String key, double value) {
        if (value == 0.0) {
            VALUES.get().remove(key);
        } else {
            VALUES.get().put(key, value);
        }
    }

    /** Прочитать значение; 0.0 — контекст не активен. */
    public static double get(String key) {
        Double value = VALUES.get().get(key);
        return value == null ? 0.0 : value;
    }

    /** Активен ли контекст. */
    public static boolean has(String key) {
        return get(key) != 0.0;
    }

    /** Убрать значение. */
    public static void clear(String key) {
        VALUES.get().remove(key);
    }

    /** Полный сброс контекста потока. */
    public static void clearAll() {
        VALUES.get().clear();
    }
}
