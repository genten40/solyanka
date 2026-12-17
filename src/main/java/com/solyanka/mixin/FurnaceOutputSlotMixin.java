package com.solyanka.mixin;

import com.solyanka.events.MechanicHooks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.FurnaceOutputSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-15: ускорение плавки в печи/доменной печи/коптильне.
 * При взятии результата прогресс следующей плавки продвигается вперёд
 * пропорционально множителю (см. механику C-15).
 */
@Mixin(FurnaceOutputSlot.class)
public abstract class FurnaceOutputSlotMixin {

    @Inject(method = "onTakeItem", at = @At("TAIL"))
    private void solyanka$onTake(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            Slot self = (Slot) (Object) this;
            MechanicHooks.onFurnaceTake(serverPlayer, self.inventory);
        }
    }
}
