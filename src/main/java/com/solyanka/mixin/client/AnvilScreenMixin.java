package com.solyanka.mixin.client;

import com.solyanka.enchant.EnchantLimits;
import net.minecraft.client.gui.screen.ingame.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * A3 (клиентская часть): скрытие надписи «Too Expensive!».
 *
 * Сервер уже разрешает операцию (см. {@code AnvilScreenHandlerMixin}), но
 * ванильный экран рисует красный текст, если стоимость ≥ 40 уровней.
 * Миксин только на клиенте: на сервер не влияет.
 */
@Mixin(AnvilScreen.class)
public abstract class AnvilScreenMixin {

    @Redirect(method = "drawForeground",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/screen/AnvilScreenHandler;getLevelCost()I"))
    private int solyanka$hideTooExpensive(net.minecraft.screen.AnvilScreenHandler handler) {
        int cost = handler.getLevelCost();
        if (EnchantLimits.unlimitedAnvilCost() && cost >= EnchantLimits.vanillaExpensiveThreshold()) {
            return EnchantLimits.vanillaExpensiveThreshold() - 1;
        }
        return cost;
    }
}
