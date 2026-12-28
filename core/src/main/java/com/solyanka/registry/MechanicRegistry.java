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

    /**
     * Привести ввод игрока к виду «C-18»: понимает «c18», «C 18», «с-18»
     * (кириллица), лишние пробелы. Возвращает исходную строку, если шаблон
     * не опознан.
     */
    public static String normalizeId(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim().toUpperCase(java.util.Locale.ROOT)
                .replace('С', 'C')          // кириллическая «С»
                .replace(" ", "")
                .replace("_", "-");
        if (value.matches("^C-?\\d+$")) {
            value = value.replace("C", "C-").replace("--", "-");
        }
        return value;
    }

    /**
     * Поиск механики по «человеческому» вводу: регистр, дефис, кириллица,
     * имя ключа конфига. Возвращает null, если ничего не найдено.
     */
    public static Mechanic findLoose(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String normalized = normalizeId(raw);
        Mechanic mechanic = BY_ID.get(normalized);
        if (mechanic == null) {
            mechanic = BY_ID.get(raw.trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (mechanic == null) {
            mechanic = byConfigName(raw.trim());
        }
        return mechanic;
    }

    /** Похожие ID (для подсказки в ошибке). */
    public static List<String> similar(String raw, int limit) {
        String needle = normalizeId(raw).replace("-", "");
        List<String> result = new ArrayList<>();
        for (String id : BY_ID.keySet()) {
            if (!needle.isEmpty() && id.replace("-", "").contains(needle)) {
                result.add(id);
            }
            if (result.size() >= limit) {
                break;
            }
        }
        if (result.isEmpty()) {
            result.addAll(BY_ID.keySet().stream().limit(Math.min(limit, BY_ID.size())).toList());
        }
        return result;
    }

    /** Количество зарегистрированных механик. */
    public static int size() {
        return BY_ID.size();
    }
}
