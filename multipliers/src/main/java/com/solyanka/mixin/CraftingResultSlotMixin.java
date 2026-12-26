package com.solyanka.mixin;

import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-14: результат крафта умножается на m (осознанный дюп, ингредиенты
 * тратятся один раз). По умолчанию механика выключена на серверах.
 *
 * Действует только в ванильных обработчиках крафта (верстак и инвентарь
 * игрока) — действия внутри чужих GUI игнорируются (модуль D).
 */
@Mixin(CraftingResultSlot.class)
public abstract class CraftingResultSlotMixin {

    @Inject(method = "onTakeItem", at = @At("TAIL"))
    private void solyanka$onCraft(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer && stack != null && !stack.isEmpty()) {
            MechanicHooks.onTakeResult(serverPlayer, TransferListener.Source.CRAFTING, stack);
        }
    }
}
