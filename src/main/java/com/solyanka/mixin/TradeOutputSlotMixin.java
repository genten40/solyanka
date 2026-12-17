package com.solyanka.mixin;

import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.TradeOutputSlot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-22: торговля с жителями — при m > 1 игрок получает дополнительные товары.
 */
@Mixin(TradeOutputSlot.class)
public abstract class TradeOutputSlotMixin {

    @Inject(method = "onTakeItem", at = @At("TAIL"))
    private void solyanka$onTrade(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer && stack != null && !stack.isEmpty()) {
            MechanicHooks.onTakeResult(serverPlayer, TransferListener.Source.TRADE, stack);
        }
    }
}
