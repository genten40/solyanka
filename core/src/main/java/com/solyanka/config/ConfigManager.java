package com.solyanka.config;

import com.solyanka.SolyankaMod;
import com.solyanka.core.BlockOps;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Чтение/запись config/solyanka.toml и горячая перезагрузка (/solyanka reload).
 *
 * Реализован собственный минимальный TOML-парсер (без внешних зависимостей):
 * поддерживаются секции [name], пары key = value, значения boolean / int / long /
 * double / string, комментарии #. Этого достаточно для структуры из ТЗ (раздел 9).
 */
public final class ConfigManager {

    private static final Path CONFIG_PATH =
            FabricLoader.getInstance().getConfigDir().resolve("solyanka.toml");

    private static volatile SolyankaConfig config = SolyankaConfig.defaults();

    private ConfigManager() {
    }

    /** Текущая конфигурация (никогда не null). */
    public static SolyankaConfig get() {
        return config;
    }

    /** Путь к файлу конфигурации. */
    public static Path path() {
        return CONFIG_PATH;
    }

    /** Горячая перезагрузка (/solyanka reload). */
    public static void reload() {
        load();
        SolyankaMod.LOGGER.info("[Solyanka] Конфигурация перезагружена из {}", CONFIG_PATH);
    }

    /** Загрузка конфигурации (при старте и по команде reload). */
    public static synchronized void load() {
        SolyankaConfig merged = SolyankaConfig.defaults();
        boolean created = false;
        boolean oldSchema = false;
        boolean migrated = false;
        try {
            if (Files.exists(CONFIG_PATH)) {
                String text = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                Map<String, Object> parsed = parseToml(text);
                // Конфиг без отметки версии — от 1.4.x и старше: потолки в нём
                // старые, и без обновления новые эффекты упрутся в них.
                oldSchema = !parsed.containsKey("config.version");
                for (Map.Entry<String, Object> entry : parsed.entrySet()) {
                    String key = entry.getKey();
                    Object value = entry.getValue();
                    if (!merged.has(key)) {
                        // Неизвестный ключ — сохраняем как есть и помечаем пользовательским.
                        merged.setUserValue(key, value);
                        continue;
                    }
                    merged.setUserValue(key, coerce(merged.get(key), value));
                }
            } else {
                created = true;
            }
        } catch (Exception ex) {
            SolyankaMod.LOGGER.error("[Solyanka] Не удалось прочитать {}: {}", CONFIG_PATH, ex.toString());
            merged = SolyankaConfig.defaults();
        }

        applyPreset(merged);
        if (oldSchema || merged.getInt("config.version") < SCHEMA_VERSION) {
            migrated = migrate(merged);
        }
        validate(merged);
        config = merged;

        // Побочные эффекты применения конфигурации.
        BlockOps.reloadProtectedBlocks(merged.getStr("performance.extraProtectedBlocks"));

        if (migrated) {
            save(merged);
            SolyankaMod.LOGGER.info("[Solyanka] Конфиг обновлён до схемы {}: подняты потолки силы",
                    SCHEMA_VERSION);
        }
        if (created) {
            save(merged);
            SolyankaMod.LOGGER.info("[Solyanka] Создан файл конфигурации по умолчанию: {}", CONFIG_PATH);
        } else {
            SolyankaMod.LOGGER.info("[Solyanka] Конфигурация загружена: preset={}, master={}, enchant.mode={}",
                    merged.getStr("preset"), merged.getBool("master"), merged.getStr("enchant.mode"));
        }
    }

    /** Текущая версия схемы конфига (см. {@link #migrate}). */
    private static final int SCHEMA_VERSION = 4;

    /**
     * Обновление конфига со старой схемы.
     *
     * <p>Зачем: значения по умолчанию изменились (выше потолки силы у стрел,
     * копки, постройки, дропа), но в уже созданном {@code solyanka.toml}
     * лежат старые. Без обновления игрок поставил бы новый jar и не увидел
     * никакой разницы — мод честно упёрся бы в старые потолки.
     *
     * <p>Правило: обновляем только те ключи, где стоит РОВНО прежнее значение
     * по умолчанию. Если игрок задал своё — не трогаем.
     */
    private static boolean migrate(SolyankaConfig c) {
        boolean changed = false;
        // Цепочка: если стоит любое из ПРЕЖНИХ значений по умолчанию — поднимаем
        // до нового. Своё значение игрока (не совпавшее ни с одним) не трогаем.
        changed |= upgradeIntChain(c, "mechanics.C18_maxArrows", new int[]{32, 64}, 256);
        changed |= upgradeDoubleChain(c, "mechanics.C18_explosionRadiusMax", new double[]{8.0, 18.0}, 26.0);
        changed |= upgradeDoubleChain(c, "mechanics.C18_explosionPowerMax", new double[]{12.0, 22.0}, 30.0);
        changed |= upgradeIntChain(c, "mechanics.C18_explosionsPerTick", new int[]{8}, 24);
        changed |= upgradeIntChain(c, "mechanics.C05_maxBlocks", new int[]{64, 1000}, 12000);
        changed |= upgradeIntChain(c, "mechanics.C01_sphereRadius", new int[]{10, 14}, 16);
        changed |= upgradeIntChain(c, "mechanics.C01_maxBlocks", new int[]{4096, 8192}, 16384);
        changed |= upgradeIntChain(c, "mechanics.C30_maxRadius", new int[]{32, 48}, 64);
        changed |= upgradeIntChain(c, "mechanics.C04_maxLaunch", new int[]{64}, 120);
        changed |= upgradeIntChain(c, "performance.maxQueueBlocks", new int[]{4096, 8192}, 16384);
        changed |= upgradeIntChain(c, "mechanics.C28_cooldownTicks", new int[]{300}, 1200);
        changed |= upgradeIntChain(c, "mechanics.C03_damageCap", new int[]{1024}, 1000000000);
        changed |= upgradeIntChain(c, "mechanics.C02_dropCap", new int[]{1024}, 16384);
        changed |= upgradeIntChain(c, "mechanics.C07_xpCap", new int[]{10000}, 1000000);
        changed |= upgradeDoubleChain(c, "mechanics.C18_explosionRadiusMax",
                new double[]{8.0, 18.0, 26.0}, 64.0);
        changed |= upgradeDoubleChain(c, "mechanics.C18_explosionPowerMax",
                new double[]{12.0, 22.0, 30.0}, 10000000.0);
        changed |= upgradeDoubleChain(c, "mechanics.C18_maxDamage", new double[]{1000000.0}, 1000000000.0);
        changed |= upgradeIntChain(c, "mechanics.C09_maxRadius", new int[]{16}, 64);
        changed |= upgradeIntChain(c, "mechanics.C09_maxBlocks", new int[]{256}, 4096);
        changed |= upgradeIntChain(c, "mechanics.C10_maxBabies", new int[]{8}, 64);
        changed |= upgradeDoubleChain(c, "mechanics.C14_cap", new double[]{1024.0}, 4096.0);
        changed |= upgradeIntChain(c, "mechanics.C22_cap", new int[]{1024}, 4096);
        changed |= upgradeIntChain(c, "mechanics.C21_healCap", new int[]{1024}, 1000000);
        changed |= upgradeIntChain(c, "mechanics.C17_foodCap", new int[]{1024, 100000}, 1000000);
        changed |= upgradeIntChain(c, "mechanics.C19_maxRadius", new int[]{32}, 1024);
        changed |= upgradeIntChain(c, "mechanics.C09_maxBlocks", new int[]{256, 4096}, 16384);
        changed |= upgradeIntChain(c, "mechanics.C15_maxFactor", new int[]{4096}, 10000);
        changed |= upgradeIntChain(c, "mechanics.C31_maxSources", new int[]{16}, 10000);
        changed |= upgradeDoubleChain(c, "mechanics.C14_cap", new double[]{1024.0, 4096.0}, 16384.0);
        changed |= upgradeIntChain(c, "mechanics.C22_cap", new int[]{1024, 4096}, 16384);
        if (c.has("config.version")) {
            if (c.getInt("config.version") != SCHEMA_VERSION) {
                c.setRaw("config.version", SCHEMA_VERSION);
                changed = true;
            }
        } else {
            c.setRaw("config.version", SCHEMA_VERSION);
            changed = true;
        }
        return changed;
    }

    private static boolean upgradeIntChain(SolyankaConfig c, String key, int[] oldValues, int newValue) {
        if (!c.has(key) || !(c.get(key) instanceof Number number)) {
            return false;
        }
        double value = number.doubleValue();
        for (int old : oldValues) {
            if (Math.abs(value - old) < 1e-9) {
                c.setRaw(key, newValue);
                return true;
            }
        }
        return false;
    }

    private static boolean upgradeDoubleChain(SolyankaConfig c, String key, double[] oldValues, double newValue) {
        if (!c.has(key) || !(c.get(key) instanceof Number number)) {
            return false;
        }
        double value = number.doubleValue();
        for (double old : oldValues) {
            if (Math.abs(value - old) < 1e-9) {
                c.setRaw(key, newValue);
                return true;
            }
        }
        return false;
    }



    /**
     * Пресеты из ТЗ (раздел 9): vanilla_off, balanced, chaos, apocalypse.
     * Пресет меняет только те ключи, которые пользователь не задал явно.
     */
    private static void applyPreset(SolyankaConfig c) {
        String preset = c.getStr("preset");
        switch (preset) {
            case "vanilla_off" -> {
                presetDefault(c, "master", false);
            }
            case "chaos" -> {
                presetDefault(c, "multiplier.weights", "chaos_table");
                presetDefault(c, "enchant.mode", "experimental");
                presetDefault(c, "enchant.maxEnchantLevel", 1000);
                presetDefault(c, "smartMobs.mode", "smart");
                presetDefault(c, "arrows.homingThreshold", 10);
                presetDefault(c, "arrows.explosiveThreshold", 50);
            }
            case "apocalypse" -> {
                presetDefault(c, "multiplier.weights", "apocalypse_table");
                presetDefault(c, "smartMobs.mode", "apocalypse");
                presetDefault(c, "smartMobs.smartRadius", 64);
                presetDefault(c, "arrows.skeletonSpawnChance", 0.25);
            }
            default -> {
                // balanced — значения по умолчанию
            }
        }
    }

    private static void presetDefault(SolyankaConfig c, String key, Object value) {
        if (!c.isUserKey(key)) {
            c.setRaw(key, value);
        }
    }

    /** Проверка и приведение значений к безопасным диапазонам. */
    private static void validate(SolyankaConfig c) {
        String mode = c.getStr("enchant.mode");
        int experimentalCap = Math.max(1, c.getInt("enchant.experimentalCap"));
        int maxLevel = c.getInt("enchant.maxEnchantLevel");
        if ("experimental".equals(mode)) {
            maxLevel = Math.min(Math.max(maxLevel, 1), experimentalCap);
        } else {
            maxLevel = Math.min(Math.max(maxLevel, 1), 255);
        }
        c.setRaw("enchant.maxEnchantLevel", maxLevel);

        if (c.getInt("enchant.maxAnvilCost") <= 0) {
            c.setRaw("enchant.maxAnvilCost", Integer.MAX_VALUE);
        }
        if (c.getInt("performance.blocksPerTick") <= 0) {
            c.setRaw("performance.blocksPerTick", 256);
        }
        if (c.getInt("performance.maxQueueBlocks") <= 0) {
            c.setRaw("performance.maxQueueBlocks", 16384);
        }
        if (c.getInt("smartMobs.smartRadius") < 16 || c.getInt("smartMobs.smartRadius") > 128) {
            c.setRaw("smartMobs.smartRadius", Math.min(Math.max(c.getInt("smartMobs.smartRadius"), 16), 128));
        }
        double budget = c.getDouble("smartMobs.aiBudgetMsPerTick");
        if (budget <= 0.0 || budget > 20.0) {
            c.setRaw("smartMobs.aiBudgetMsPerTick", 3.0);
        }
        double protection = c.getDouble("enchant.maxDamageReductionPercent");
        if (protection <= 0.0 || protection > 95.0) {
            c.setRaw("enchant.maxDamageReductionPercent", 95.0);
        }
        if (!SolyankaConfig.PRESETS.contains(c.getStr("preset"))) {
            c.setRaw("preset", "balanced");
        }
    }

    /** Сохранить конфигурацию в файл. */
    public static void save(SolyankaConfig c) {
        try {
            Path parent = CONFIG_PATH.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(CONFIG_PATH, renderToml(c), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            SolyankaMod.LOGGER.error("[Solyanka] Не удалось записать {}: {}", CONFIG_PATH, ex.toString());
        }
    }

    // ------------------------------------------------------------------
    // TOML: парсинг
    // ------------------------------------------------------------------

    public static Map<String, Object> parseToml(String text) {
        Map<String, Object> out = new LinkedHashMap<>();
        String section = "";
        for (String rawLine : text.split("\n")) {
            String line = rawLine;
            int hash = indexOfUnquoted(line, '#');
            if (hash >= 0) {
                line = line.substring(0, hash);
            }
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1).trim();
                continue;
            }
            int eq = indexOfUnquoted(line, '=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String valueRaw = line.substring(eq + 1).trim();
            String fullKey = section.isEmpty() ? key : section + "." + key;
            out.put(fullKey, parseValue(valueRaw));
        }
        return out;
    }

    private static int indexOfUnquoted(String s, char c) {
        boolean inString = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"' && (i == 0 || s.charAt(i - 1) != '\\')) {
                inString = !inString;
            }
            if (!inString && ch == c) {
                return i;
            }
        }
        return -1;
    }

    private static Object parseValue(String raw) {
        if (raw.equals("true")) {
            return Boolean.TRUE;
        }
        if (raw.equals("false")) {
            return Boolean.FALSE;
        }
        if (raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
            return raw.substring(1, raw.length() - 1)
                    .replace("\\\"", "\"")
                    .replace("\\\\", "\\");
        }
        try {
            if (raw.contains(".") || raw.contains("e") || raw.contains("E")) {
                return Double.parseDouble(raw);
            }
            long value = Long.parseLong(raw);
            if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE) {
                return (int) value;
            }
            return value;
        } catch (NumberFormatException ignored) {
            return raw;
        }
    }

    private static Object coerce(Object current, Object parsed) {
        if (current instanceof Boolean) {
            return parsed instanceof Boolean ? parsed : current;
        }
        if (current instanceof Integer || current instanceof Long) {
            if (parsed instanceof Number number) {
                long value = number.longValue();
                return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE
                        ? (Object) (int) value : (Object) value;
            }
            return current;
        }
        if (current instanceof Double) {
            return parsed instanceof Number number ? (Object) number.doubleValue() : current;
        }
        if (current instanceof String) {
            return String.valueOf(parsed);
        }
        return parsed;
    }

    // ------------------------------------------------------------------
    // TOML: сериализация
    // ------------------------------------------------------------------

    public static String renderToml(SolyankaConfig c) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Solyanka — конфигурация мода (Minecraft 1.20.1, Fabric)\n");
        sb.append("# Горячая перезагрузка: /solyanka reload\n");
        sb.append("# Mod ID: solyanka | Документация: см. README.md и ARCHITECTURE.md\n\n");

        Map<String, Map<String, Object>> sections = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : c.allValues().entrySet()) {
            String key = entry.getKey();
            int dot = key.lastIndexOf('.');
            String section = dot < 0 ? "" : key.substring(0, dot);
            String name = dot < 0 ? key : key.substring(dot + 1);
            sections.computeIfAbsent(section, k -> new LinkedHashMap<>()).put(name, entry.getValue());
        }

        Map<String, Object> root = sections.getOrDefault("", Map.of());
        for (Map.Entry<String, Object> entry : root.entrySet()) {
            String comment = c.allComments().get(entry.getKey());
            if (comment != null && !comment.isEmpty()) {
                sb.append("# ").append(comment).append('\n');
            }
            sb.append(entry.getKey()).append(" = ").append(formatValue(entry.getValue())).append('\n');
        }
        for (Map.Entry<String, Map<String, Object>> section : sections.entrySet()) {
            if (section.getKey().isEmpty()) {
                continue;
            }
            sb.append('\n').append('[').append(section.getKey()).append("]\n");
            for (Map.Entry<String, Object> entry : section.getValue().entrySet()) {
                String fullKey = section.getKey() + "." + entry.getKey();
                String comment = c.allComments().get(fullKey);
                if (comment != null && !comment.isEmpty()) {
                    sb.append("# ").append(comment).append('\n');
                }
                sb.append(entry.getKey()).append(" = ").append(formatValue(entry.getValue())).append('\n');
            }
        }
        return sb.toString();
    }

    private static String formatValue(Object v) {
        if (v instanceof Boolean b) {
            return b ? "true" : "false";
        }
        if (v instanceof Number n) {
            return String.valueOf(n);
        }
        return "\"" + String.valueOf(v).replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
