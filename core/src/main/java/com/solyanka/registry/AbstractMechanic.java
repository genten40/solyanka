package com.solyanka.registry;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.MultiplierCore;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Базовая реализация механики.
 *
 * Наследнику достаточно передать ID, имя ключа конфигурации и русское/английское
 * название (через ключи локализации {@code solyanka.mechanic.<configName>}).
 * Вся логика включения/выключения, runtime-переключателей и броска множителя
 * уже реализована здесь.
 */
public abstract class AbstractMechanic implements Mechanic {

    private final String id;
    private final String configName;
    private final String configKey;

    /** Runtime-переопределение (команда /solyanka toggle); null — не задано. */
    private Boolean runtimeOverride;

    protected AbstractMechanic(String id, String configName) {
        this.id = id;
        this.configName = configName;
        this.configKey = "mechanics." + configName;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final String configKey() {
        return configKey;
    }

    @Override
    public final String configName() {
        return configName;
    }

    @Override
    public String displayName() {
        return "solyanka.mechanic." + configName;
    }

    /** Включена ли механика: главный выключатель + конфиг + runtime-флаг. */
    @Override
    public boolean isEnabled() {
        if (!ConfigManager.get().getBool("master")) {
            return false;
        }
        Boolean override = runtimeOverride;
        if (override != null) {
            return override;
        }
        if (!ConfigManager.get().has(configKey)) {
            // Ключа нет — механика считается включённой (обратная совместимость).
            return true;
        }
        return ConfigManager.get().getBool(configKey);
    }

    @Override
    public void setRuntimeEnabled(boolean enabled) {
        this.runtimeOverride = enabled;
    }

    @Override
    public void clearRuntimeOverride() {
        this.runtimeOverride = null;
    }

    /** Задано ли runtime-переопределение. */
    public boolean hasRuntimeOverride() {
        return runtimeOverride != null;
    }

    /** Значение из конфига (bool). */
    protected boolean cfgBool(String key) {
        return ConfigManager.get().getBool(key);
    }

    /** Значение из конфига (int). */
    protected int cfgInt(String key) {
        return ConfigManager.get().getInt(key);
    }

    /** Значение из конфига (double). */
    protected double cfgDouble(String key) {
        return ConfigManager.get().getDouble(key);
    }

    /** Значение из конфига (строка). */
    protected String cfgStr(String key) {
        return ConfigManager.get().getStr(key);
    }

    /**
     * Бросок множителя для этой механики.
     * Возвращает 1.0, если механика выключена или действует запрет рекурсии.
     */
    protected double roll(ServerPlayerEntity player) {
        return MultiplierCore.roll(player, id);
    }

    /** Бросок без уведомления (для служебных проверок). */
    protected double rollSilent(ServerPlayerEntity player) {
        return MultiplierCore.roll(player, id, false);
    }

    /**
     * Включены ли «штрафы за неудачу» ({@code balance.penalties}).
     *
     * <p>Если выключены, при m < 1 механика просто не даёт бонуса — как в 1.2.x.
     * Если включены (по умолчанию), неудачный бросок даёт ощутимый минус:
     * меньше дропа, слабее удар, потерянный предмет и так далее.
     */
    protected boolean penaltiesOn() {
        return ConfigManager.get().getBool("balance.penalties");
    }

    /**
     * Бросок «испортился»: m < 1 и штрафы включены.
     * Удобная проверка для механик, у которых есть только бонусная ветка.
     */
    protected boolean unlucky(double m) {
        return m < 1.0 && penaltiesOn();
    }

    /** Доступна ли механика прямо сейчас (без броска). */
    protected boolean active() {
        return isEnabled();
    }

    @Override
    public String toString() {
        return id + " (" + configName + ")";
    }
}
