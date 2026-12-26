package com.solyanka.mixin;

import com.solyanka.core.FoodContext;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-17: применение изменённых значений голода и насыщения, рассчитанных
 * механикой в {@code PlayerEntity#eatFood}.
 */
@Mixin(HungerManager.class)
public abstract class HungerManagerMixin {

    @Inject(method = "eat", at = @At("HEAD"), cancellable = true)
    private void solyanka$eat(Item item, ItemStack stack, CallbackInfo ci) {
        if (!FoodContext.active()) {
            return;
        }
        HungerManager self = (HungerManager) (Object) this;
        self.add(FoodContext.hunger(), FoodContext.saturation());
        FoodContext.clear();
        ci.cancel();
    }
}
