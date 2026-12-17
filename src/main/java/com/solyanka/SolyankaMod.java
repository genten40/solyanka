package com.solyanka;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.ActionbarNotifier;
import com.solyanka.core.BlockOps;
import com.solyanka.events.FabricEvents;
import com.solyanka.registry.MechanicBootstrap;
import com.solyanka.registry.MechanicRegistry;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Точка входа мода Solyanka.
 *
 * Порядок инициализации важен:
 *  1) конфигурация (нужна всем остальным компонентам);
 *  2) регистрация 35 механик модуля C;
 *  3) подписка на события Fabric API;
 *  4) регистрация команд.
 *
 * Миксины подключаются загрузчиком Fabric независимо от этого класса, но
 * читают только уже загруженный конфиг, поэтому {@link #LOGGER} и конфиг
 * инициализируются первыми.
 */
public class SolyankaMod implements ModInitializer {

    /** Идентификатор мода (совпадает с {@code fabric.mod.json}). */
    public static final String MOD_ID = "solyanka";

    /** Логгер мода. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        long start = System.nanoTime();

        ConfigManager.load();
        ConfigManager.get();
        BlockOps.reloadProtectedBlocks(ConfigManager.get().getStr("performance.extraProtectedBlocks"));

        MechanicBootstrap.registerAll();
        FabricEvents.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                com.solyanka.command.SolyankaCommand.register(dispatcher));

        ActionbarNotifier.reset();

        LOGGER.info("[Solyanka] Инициализация завершена за {} мс, механик зарегистрировано: {}",
                (System.nanoTime() - start) / 1_000_000, MechanicRegistry.size());
    }
}
