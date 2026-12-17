package com.solyanka.mixin;

import com.solyanka.core.ActionContext;
import com.solyanka.enchant.EnchantLimits;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Модуль A1 (запись уровней чар) и контексты C-11/C-21.
 *
 * 1) Ванильный {@code ItemStack.addEnchantment} записывает уровень как byte,
 *    из-за чего уровни больше 127 превращаются в отрицательные. Для таких
 *    уровней используется {@code EnchantmentHelper.set} (short/целый тег).
 *
 * 2) При питье зелья/съедании золотого яблока выставляются контексты, по
 *    которым C-11 (длительность эффектов) и C-21 (лечение) понимают, что
 *    источник — действие игрока.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Inject(method = "addEnchantment", at = @At("HEAD"), cancellable = true)
    private void solyanka$addEnchantment(Enchantment enchantment, int level, CallbackInfo ci) {
        if (level <= 127 || enchantment == null) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        Map<Enchantment, Integer> map = new LinkedHashMap<>(EnchantmentHelper.get(self));
        map.put(enchantment, EnchantLimits.clampLevel(level));
        EnchantmentHelper.set(map, self);
        ci.cancel();
    }

    @Inject(method = "finishUsing", at = @At("HEAD"))
    private void solyanka$beginUsing(World world, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
        if (world.isClient() || !(user instanceof ServerPlayerEntity)) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        if (self.getItem() instanceof PotionItem) {
            ActionContext.set(ActionContext.POTION, 1.0);
            ActionContext.set(ActionContext.HEAL, 1.0);
        } else if (self.isOf(Items.GOLDEN_APPLE) || self.isOf(Items.ENCHANTED_GOLDEN_APPLE)) {
            ActionContext.set(ActionContext.HEAL, 1.0);
        }
    }

    @Inject(method = "finishUsing", at = @At("RETURN"))
    private void solyanka$endUsing(World world, LivingEntity user, CallbackInfoReturnable<ItemStack> cir) {
        if (world.isClient()) {
            return;
        }
        ActionContext.clear(ActionContext.POTION);
        ActionContext.clear(ActionContext.HEAL);
    }
}
