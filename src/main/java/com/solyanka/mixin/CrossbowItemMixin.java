package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A5: «Quick Charge выше 5 уровня — исправить формулы, чтобы арбалет заряжался».
 *
 * Ванильная формула {@code 25 - 5 * level} при уровне > 5 даёт ноль или
 * отрицательное время заряжания. Ограничиваем минимум одним тиком.
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {

    @Inject(method = "getPullTime", at = @At("RETURN"), cancellable = true)
    private static void solyanka$getPullTime(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        if (!ConfigManager.get().getBool("enchant.uncapEffects")) {
            return;
        }
        int value = cir.getReturnValueI();
        if (value < 1) {
            cir.setReturnValue(1);
        }
    }
}
