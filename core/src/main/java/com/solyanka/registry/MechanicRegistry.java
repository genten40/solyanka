package com.solyanka.registry;

import com.solyanka.SolyankaMod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Реестр механик (архитектурное требование ТЗ: добавление новой функции —
 * это один новый класс + одна строка регистрации).
 */
public final class MechanicRegistry {

    private static final Map<String, Mechanic> BY_ID = new LinkedHashMap<>();
    private static final Map<String, Mechanic> BY_CONFIG_KEY = new LinkedHashMap<>();

    private MechanicRegistry() {
    }

    /** Соответствие «ID механики → ID модуля». */
    private static final Map<String, String> MODULE_OF = new LinkedHashMap<>();

    /** Зарегистрировать механику (без привязки к модулю). */
    public static void register(Mechanic mechanic) {
        register(mechanic, null);
    }

    /** Зарегистрировать механику с привязкой к модулю. */
    public static void register(Mechanic mechanic, String moduleId) {
        if (mechanic == null) {
            return;
        }
        Mechanic existing = BY_ID.putIfAbsent(mechanic.id(), mechanic);
        if (existing != null) {
            SolyankaMod.LOGGER.error("[Solyanka] Механика с ID {} уже зарегистрирована — пропуск", mechanic.id());
            return;
        }
        BY_CONFIG_KEY.put(mechanic.configKey(), mechanic);
        if (moduleId != null) {
            MODULE_OF.put(mechanic.id(), moduleId);
        }
    }

    /** ID модуля, к которому относится механика (null — ядро). */
    public static String moduleOf(String mechanicId) {
        return MODULE_OF.get(mechanicId);
    }

    /** Механики указанного модуля. */
    public static List<Mechanic> byModule(String moduleId) {
        List<Mechanic> result = new ArrayList<>();
        for (Map.Entry<String, String> entry : MODULE_OF.entrySet()) {
            if (entry.getValue().equals(moduleId)) {
                Mechanic mechanic = BY_ID.get(entry.getKey());
                if (mechanic != null) {
                    result.add(mechanic);
                }
            }
        }
        return result;
    }

    /** Все механики в порядке регистрации. */
    public static Collection<Mechanic> all() {
        return BY_ID.values();
    }

    /** Поиск по ID ("C-01"). */
    public static Mechanic byId(String id) {
        return BY_ID.get(id);
    }

    /** Поиск по имени конфигурации ("C01_mining" или "mechanics.C01_mining"). */
    public static Mechanic byConfigName(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        Mechanic direct = BY_ID.get(name);
        if (direct != null) {
            return direct;
        }
        Mechanic byKey = BY_CONFIG_KEY.get(name);
        if (byKey != null) {
            return byKey;
        }
        return BY_CONFIG_KEY.get("mechanics." + name);
    }

    /** Все механики указанного типа (например, все BlockBreakListener). */
    public static <T> List<T> allOf(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Mechanic mechanic : BY_ID.values()) {
            if (type.isInstance(mechanic)) {
                out.add(type.cast(mechanic));
            }
        }
        return out;
    }

    /** Активные механики указанного типа (с учётом конфига и toggle). */
    public static <T> List<T> activeOf(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Mechanic mechanic : BY_ID.values()) {
            if (type.isInstance(mechanic) && mechanic.isEnabled()) {
                out.add(type.cast(mechanic));
            }
        }
        return out;
    }

    /** Сбросить runtime-переопределения (после /solyanka reload). */
    public static void clearRuntimeOverrides() {
        for (Mechanic mechanic : BY_ID.values()) {
            mechanic.clearRuntimeOverride();
        }
    }

    /** Список ID для команд и статистики. */
    public static List<String> ids() {
        return new ArrayList<>(BY_ID.keySet());
    }

    /** Поиск с необязательным результатом. */
    public static Optional<Mechanic> find(String id) {
        return Optional.ofNullable(BY_ID.get(id));
    }

    /** Количество зарегистрированных механик. */
    public static int size() {
        return BY_ID.size();
    }
}
