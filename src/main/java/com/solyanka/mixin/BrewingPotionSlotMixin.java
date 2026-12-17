package com.solyanka.mixin;

import com.solyanka.events.MechanicHooks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-15: ускорение варки зелий в варочной стойке.
 *
 * Внутренний класс {@code BrewingStandScreenHandler$PotionSlot} — ванильный
 * слот для зелий; других модов он не касается.
 */
@Mixin(targets = "net.minecraft.screen.BrewingStandScreenHandler$PotionSlot")
public abstract class BrewingPotionSlotMixin {

    @Inject(method = "onTakeItem", at = @At("TAIL"))
    private void solyanka$onTake(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            Slot self = (Slot) (Object) this;
            MechanicHooks.onBrewingTake(serverPlayer, self.inventory);
        }
    }
}
