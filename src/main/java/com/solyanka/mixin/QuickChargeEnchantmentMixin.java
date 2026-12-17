package com.solyanka.mixin;

import net.minecraft.enchantment.QuickChargeEnchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A5: «Для Lure и Quick Charge выше 5 уровня исправить формулы».
 *
 * У Quick Charge ванильный {@code getMaxPower} возвращает константу 50, из-за
 * чего при уровнях выше ванильного максимума чара не может быть выбрана столом
 * (min_power превышает max_power). Исправляем: диапазон строится от min_power.
 */
@Mixin(QuickChargeEnchantment.class)
public abstract class QuickChargeEnchantmentMixin {

    @Inject(method = "getMaxPower", at = @At("HEAD"), cancellable = true)
    private void solyanka$getMaxPower(int level, CallbackInfoReturnable<Integer> cir) {
        if (level > 3) {
            QuickChargeEnchantment self = (QuickChargeEnchantment) (Object) this;
            cir.setReturnValue(self.getMinPower(level) + 50);
        }
    }
}
