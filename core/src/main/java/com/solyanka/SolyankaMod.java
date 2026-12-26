package com.solyanka;

import com.solyanka.api.ModuleRegistry;
import com.solyanka.api.SolyankaModule;
import com.solyanka.config.ConfigManager;
import com.solyanka.core.ActionbarNotifier;
import com.solyanka.core.BlockOps;
import com.solyanka.events.FabricEvents;
import com.solyanka.registry.MechanicRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Точка входа ядра Solyanka.
 *
 * <p>Сам по себе мод {@code solyanka} — это каркас: конфигурация, реестр
 * механик, множители, статистика, команды и события. Реальные механики живут в
 * отдельных модах-модулях ({@code solyanka-multipliers}, {@code solyanka-enchant},
 * {@code solyanka-mobs}, {@code solyanka-arrows}), которые находятся через точку
 * входа {@code "solyanka"} и могут быть установлены в любом наборе.
 *
 * <p>Порядок важен:
 *  1) конфигурация (нужна всем);
 *  2) инициализация модулей (регистрируют свои механики);
 *  3) подписка на события Fabric API;
 *  4) регистрация команд.
 */
public class SolyankaMod implements ModInitializer {

    /** Идентификатор ядра (совпадает с {@code fabric.mod.json}). */
    public static final String MOD_ID = "solyanka";

    /** Логгер ядра и модулей. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        long start = System.nanoTime();

        ConfigManager.load();
        ConfigManager.get();
        BlockOps.reloadProtectedBlocks(ConfigManager.get().getStr("performance.extraProtectedBlocks"));

        MechanicRegistry.clearRuntimeOverrides();
        ModuleRegistry.clear();

        List<SolyankaModule> modules = FabricLoader.getInstance()
                .getEntrypoints("solyanka", SolyankaModule.class);
        for (SolyankaModule module : modules) {
            try {
                module.onInitialize();
            } catch (Throwable throwable) {
                LOGGER.error("[Solyanka] Модуль {} не инициализирован", module.id(), throwable);
            }
        }

        FabricEvents.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                com.solyanka.command.SolyankaCommand.register(dispatcher));

        ActionbarNotifier.reset();

        LOGGER.info("[Solyanka] Ядро готово за {} мс: модулей {} ({}), механик {}",
                (System.nanoTime() - start) / 1_000_000,
                ModuleRegistry.ids().size(), String.join(", ", ModuleRegistry.ids()),
                MechanicRegistry.size());
    }
}
