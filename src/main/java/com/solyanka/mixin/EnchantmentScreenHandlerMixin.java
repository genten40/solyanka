package com.solyanka.mixin;

import com.solyanka.core.EnchantTableContext;
import com.solyanka.enchant.EnchantLimits;
import com.solyanka.events.MechanicHooks;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.screen.EnchantmentScreenHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * Модуль A2 + C-24: стол зачарований.
 *
 * Стоимость (power) рассчитывается ванильно из числа книжных полок, а вот
 * полученный уровень чары умножается на множитель механики C-24. Уровни
 * ограничиваются потолком из конфига (A1), поэтому в safe-режиме максимум 255.
 */
@Mixin(EnchantmentScreenHandler.class)
public abstract class EnchantmentScreenHandlerMixin {

    @Inject(method = "onButtonClick", at = @At("HEAD"))
    private void solyanka$beginEnchant(PlayerEntity player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            EnchantTableContext.set(serverPlayer);
        }
    }

    @Inject(method = "onButtonClick", at = @At("RETURN"))
    private void solyanka$endEnchant(PlayerEntity player, int id, CallbackInfoReturnable<Boolean> cir) {
        EnchantTableContext.clear();
    }

    @Inject(method = "generateEnchantments", at = @At("RETURN"), cancellable = true)
    private void solyanka$modifyLevels(net.minecraft.item.ItemStack stack, int slot, int level,
                                        CallbackInfoReturnable<List<EnchantmentLevelEntry>> cir) {
        ServerPlayerEntity player = EnchantTableContext.get();
        if (player == null) {
            return;
        }
        List<EnchantmentLevelEntry> original = cir.getReturnValue();
        if (original == null || original.isEmpty()) {
            return;
        }
        List<EnchantmentLevelEntry> modified = MechanicHooks.onEnchantOffers(player, original);
        if (modified == original) {
            return;
        }
        List<EnchantmentLevelEntry> clamped = new ArrayList<>(modified.size());
        for (EnchantmentLevelEntry entry : modified) {
            int lvl = EnchantLimits.clampLevel(entry.level);
            clamped.add(lvl == entry.level ? entry : new EnchantmentLevelEntry(entry.enchantment, lvl));
        }
        cir.setReturnValue(clamped);
    }
}
