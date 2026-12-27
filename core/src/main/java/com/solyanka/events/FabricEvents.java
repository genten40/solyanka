package com.solyanka.events;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.FurnaceAccelerator;
import com.solyanka.core.LootScale;
import com.solyanka.core.PlayerState;
import com.solyanka.core.TickQueue;
import com.solyanka.core.TpsGuard;
import com.solyanka.api.ModuleRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;

/**
 * Подключение Fabric API к ядру мода.
 *
 * Все проверки «действие игрока» выполняются здесь: события Fabric
 * срабатывают только для реальных действий игрока, поэтому автоматические
 * фермы, воронки и диспенсеры бросков не получают (ТЗ B2).
 */
public final class FabricEvents {

    private FabricEvents() {
    }

    public static void register() {
        registerBlockEvents();
        registerUseEvents();
        registerTickEvents();
        registerConnectionEvents();
    }

    // ------------------------------------------------------------------
    // Блоки
    // ------------------------------------------------------------------

    private static void registerBlockEvents() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerWorld serverWorld) || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return true;
            }
            return MechanicHooks.onBlockBreak(serverPlayer, serverWorld, pos, state);
        });
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerWorld) {
                MechanicHooks.onBlockBreakFinished();
            }
        });
        // Подстраховка: если BEFORE не сработал (чужой мод отменил событие),
        // контекст дропа всё равно сбрасывается в конце тика.
    }

    // ------------------------------------------------------------------
    // Использование предметов и сущностей
    // ------------------------------------------------------------------

    private static void registerUseEvents() {
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!(world instanceof ServerWorld serverWorld) || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return ActionResult.PASS;
            }
            return MechanicHooks.onUseBlock(serverPlayer, serverWorld, hand, player.getStackInHand(hand), hitResult);
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!(world instanceof ServerWorld) || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return ActionResult.PASS;
            }
            return MechanicHooks.onUseEntity(serverPlayer, entity, hand);
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!(world instanceof ServerWorld serverWorld) || !(player instanceof ServerPlayerEntity serverPlayer)) {
                return TypedActionResult.pass(player.getStackInHand(hand));
            }
            ItemStack stack = player.getStackInHand(hand);
            ActionResult result = MechanicHooks.onUseItem(serverPlayer, serverWorld, hand, stack);
            if (result == ActionResult.PASS) {
                return TypedActionResult.pass(stack);
            }
            return new TypedActionResult<>(result, stack);
        });
    }

    // ------------------------------------------------------------------
    // Тики
    // ------------------------------------------------------------------

    private static void registerTickEvents() {
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            TpsGuard.onTickStart();
            MechanicHooks.resetContexts();
            LootScale.reset();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            TickQueue.tick();
            for (ServerWorld world : server.getWorlds()) {
                FurnaceAccelerator.tick(world);
                ModuleRegistry.tick(world);
                for (ServerPlayerEntity player : world.getPlayers()) {
                    PlayerState.tick(player);
                    if (ConfigManager.get().getBool("master")) {
                        MechanicHooks.onPlayerTick(player);
                    }
                }
            }
            TpsGuard.onTickEnd();
            LootScale.reset();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            TickQueue.clear();
            FurnaceAccelerator.reset();
            ModuleRegistry.stop();
            LootScale.reset();
            PlayerState.clearAll();
            com.solyanka.core.MultiplierCore.clearAllShared();
            TpsGuard.reset();
            com.solyanka.core.ActionbarNotifier.reset();
        });
    }

    private static void registerConnectionEvents() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            PlayerState.clear(handler.getPlayer().getUuid());
            com.solyanka.core.MultiplierCore.clearShared(handler.getPlayer());
        });
    }
}
