package com.solyanka.registry;

import com.solyanka.config.ConfigManager;
import com.solyanka.config.SolyankaConfig;

import java.util.Random;

/**
 * Базовый интерфейс механики (архитектурное требование ТЗ: «Реестр механик должен
 * позволять добавлять новые функции путем создания одного нового класса»).
 *
 * Каждая механика:
 *  - имеет уникальный ID (например "C-01");
 *  - ключ конфигурации (например "mechanics.C01_mining");
 *  - собственный обработчик, который вызывает {@link com.solyanka.core.MultiplierCore#roll}
 *    и применяет результат.
 *
 * Чтобы добавить новую механику, достаточно:
 *   1) создать класс, расширяющий AbstractMechanic;
 *   2) зарегистрировать его в MechanicRegistry.register(new MyMechanic());
 * Ничего больше менять не нужно.
 */
public interface Mechanic {

    /** Уникальный ID механики, например "C-01". */
    String id();

    /** Ключ конфигурации, например "mechanics.C01_mining". */
    String configKey();

    /**
     * Имя механики без префикса секции, например "C01_mining".
     * Используется для ключей локализации {@code solyanka.mechanic.<имя>}.
     */
    default String configName() {
        String key = configKey();
        int dot = key.indexOf('.');
        return dot < 0 ? key : key.substring(dot + 1);
    }

    /** Человекочитаемое имя (для команд/логов). */
    String displayName();

    /** Включена ли механика сейчас (учитывает master, config и runtime-toggle). */
    boolean isEnabled();

    /** Принудительно включить/выключить (команда /solyanka toggle). */
    void setRuntimeEnabled(boolean enabled);

    /** Сбросить runtime-переопределение (после reload). */
    void clearRuntimeOverride();

    /**
     * Обёртка над общим броском множителя с учётом включённости и настроек.
     */
    default double roll(Random random) {
        return com.solyanka.core.MultiplierCore.basicRoll(id());
    }

    /** Получить сам конфиг для удобства наследников. */
    default SolyankaConfig cfg() {
        return ConfigManager.get();
    }
}
