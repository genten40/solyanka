package com.solyanka.api;

import com.solyanka.SolyankaMod;
import com.solyanka.config.ConfigManager;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Реестр модулей Solyanka.
 *
 * <p>Каждый модуль (отдельный мод в папке {@code mods}) при инициализации
 * передаёт сюда себя и свои механики. Реестр:
 *  <ul>
 *    <li>проверяет конфигурационный выключатель {@code module.<id>};</li>
 *    <li>регистрирует механики модуля в общем {@link MechanicRegistry};</li>
 *    <li>даёт команде {@code /solyanka modules} статус по каждому модулю;</li>
 *    <li>рассылает тик сервера только включённым модулям.</li>
 *  </ul>
 *
 * <p>Модуль, которого нет в игре, просто отсутствует в реестре — ядро работает
 * и без него (все проверки в событиях идут через {@link MechanicRegistry}).
 */
public final class ModuleRegistry {

    private static final Map<String, SolyankaModule> MODULES = new LinkedHashMap<>();
    private static final Map<String, List<Mechanic>> MECHANICS = new LinkedHashMap<>();
    private static final Map<String, Boolean> ENABLED = new LinkedHashMap<>();

    private ModuleRegistry() {
    }

    /** Зарегистрировать модуль и его механики (вызывается из самого модуля). */
    public static void register(SolyankaModule module, List<Mechanic> mechanics) {
        if (module == null) {
            return;
        }
        String id = module.id();
        MODULES.put(id, module);
        List<Mechanic> list = List.copyOf(mechanics);
        MECHANICS.put(id, list);
        for (Mechanic mechanic : list) {
            MechanicRegistry.register(mechanic, id);
        }
        boolean enabled = ConfigManager.get().getBool("module." + id);
        ENABLED.put(id, enabled);
        if (!enabled) {
            list.forEach(mechanic -> mechanic.setRuntimeEnabled(false));
        }
        SolyankaMod.LOGGER.info("[Solyanka] Модуль «{}» ({}): {} механик(и)",
                module.displayName(), id, list.size());
    }

    /** ID всех загруженных модулей в порядке регистрации. */
    public static Collection<String> ids() {
        return MODULES.keySet();
    }

    /** Название модуля по ID. */
    public static String displayName(String id) {
        SolyankaModule module = MODULES.get(id);
        return module == null ? id : module.displayName();
    }

    /** Включён ли модуль (учитывает конфиг и runtime-переключатель). */
    public static boolean isEnabled(String id) {
        return Boolean.TRUE.equals(ENABLED.get(id));
    }

    /** Механики модуля. */
    public static List<Mechanic> mechanics(String id) {
        return MECHANICS.getOrDefault(id, List.of());
    }

    /** Сколько механик у модуля. */
    public static int mechanicCount(String id) {
        return mechanics(id).size();
    }

    /**
     * Включить/выключить модуль на лету: меняет флаг в конфиге (сохраняется)
     * и применяет его ко всем механикам модуля.
     */
    public static boolean setEnabled(String id, boolean value) {
        SolyankaModule module = MODULES.get(id);
        if (module == null) {
            return false;
        }
        ENABLED.put(id, value);
        ConfigManager.get().setRaw("module." + id, value);
        ConfigManager.save(ConfigManager.get());
        for (Mechanic mechanic : mechanics(id)) {
            mechanic.setRuntimeEnabled(value);
        }
        return true;
    }

    /** Тик сервера — только включённым модулям. */
    public static void tick(ServerWorld world) {
        if (MODULES.isEmpty()) {
            return;
        }
        for (Map.Entry<String, SolyankaModule> entry : MODULES.entrySet()) {
            if (isEnabled(entry.getKey())) {
                try {
                    entry.getValue().onServerTick(world);
                } catch (Throwable throwable) {
                    SolyankaMod.LOGGER.error("[Solyanka] Ошибка в тике модуля {}", entry.getKey(), throwable);
                }
            }
        }
    }

    /** Сервер остановлен. */
    public static void stop() {
        MODULES.values().forEach(module -> {
            try {
                module.onServerStopped();
            } catch (Throwable throwable) {
                SolyankaMod.LOGGER.error("[Solyanka] Ошибка при остановке модуля {}", module.id(), throwable);
            }
        });
    }

    /** Конфигурация перечитана. */
    public static void reload() {
        for (String id : new ArrayList<>(MODULES.keySet())) {
            boolean enabled = ConfigManager.get().getBool("module." + id);
            ENABLED.put(id, enabled);
            mechanics(id).forEach(mechanic -> mechanic.setRuntimeEnabled(enabled));
            try {
                MODULES.get(id).onReload();
            } catch (Throwable throwable) {
                SolyankaMod.LOGGER.error("[Solyanka] Ошибка перезагрузки модуля {}", id, throwable);
            }
        }
    }

    /** Сбросить реестр (используется в тестах). */
    public static void clear() {
        MODULES.clear();
        MECHANICS.clear();
        ENABLED.clear();
    }
}
