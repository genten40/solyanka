package com.solyanka.mixin;

import com.solyanka.enchant.EnchantLimits;
import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.Property;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Модуль A3: наковальня.
 *
 *  - снятие лимита «Too Expensive!» (стоимость операции больше 39 уровней);
 *  - режимы штрафа repair_cost: vanilla / flat / disabled;
 *  - объединение одинаковых уровней в режиме sum (L + L = 2L);
 *  - сохранение ванильных правил несовместимости чар (Бесконечность+Починка);
 *  - C-25: ремонт в наковальне с множителем (прочность восстанавливается сильнее).
 *
 * @Overwrite не используется — только @Inject и @Redirect, поэтому мод
 * совместим с другими модами, меняющими наковальню.
 */
@Mixin(AnvilScreenHandler.class)
public abstract class AnvilScreenHandlerMixin {

    @Shadow
    @Final
    private Property levelCost;

    /**
     * A3: чтение стоимости внутри {@code updateResult} ограничивается 39, чтобы
     * ванильные проверки «слишком дорого» не срабатывали. Реальная стоимость
     * (поле {@code levelCost}) остаётся настоящей и списывается при взятии.
     */
    @Redirect(method = "updateResult",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/screen/Property;get()I"))
    private int solyanka$capCostRead(Property property) {
        int real = property.get();
        if (EnchantLimits.unlimitedAnvilCost() && real >= EnchantLimits.vanillaExpensiveThreshold()) {
            return EnchantLimits.vanillaExpensiveThreshold() - 1;
        }
        return real;
    }

    /** A3: режимы штрафа за предыдущие работы (repair_cost). */
    @Redirect(method = "updateResult",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getRepairCost()I"))
    private int solyanka$repairCost(ItemStack stack) {
        int override = EnchantLimits.repairCostOverride();
        if (override >= 0) {
            return override;
        }
        return stack.getRepairCost();
    }

    /** A3: запись нового значения repair_cost после операции. */
    @Redirect(method = "updateResult",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/screen/AnvilScreenHandler;getNextCost(I)I"))
    private static int solyanka$nextCost(int cost) {
        int override = EnchantLimits.repairCostOverride();
        if (override >= 0) {
            return override;
        }
        return AnvilScreenHandler.getNextCost(cost);
    }

    /** A3/A1: разрешаем объединять уровни выше ванильного максимума. */
    @Redirect(method = "updateResult",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/enchantment/Enchantment;getMaxLevel()I"))
    private int solyanka$maxLevel(Enchantment enchantment) {
        return Math.max(enchantment.getMaxLevel(), EnchantLimits.maxLevel());
    }

    /**
     * A3: режим sum — при объединении двух предметов с одинаковым уровнем чары
     * итоговый уровень равен сумме (L + L = 2L), а не L + 1.
     *
     * Логика выполняется после ванильного расчёта: ванильный результат уже
     * учитывает совместимость чар (несовместимые не попадают в результат),
     * поэтому мы лишь поднимаем уровень тех чар, которые есть в обоих слотах
     * с одинаковым уровнем.
     */
    @Inject(method = "updateResult", at = @At("TAIL"))
    private void solyanka$sumCombine(CallbackInfo ci) {
        if (!EnchantLimits.combineSum()) {
            return;
        }
        ForgingScreenHandlerAccessor accessor = (ForgingScreenHandlerAccessor) (Object) this;
        ItemStack first = accessor.solyanka$input().getStack(0);
        ItemStack second = accessor.solyanka$input().getStack(1);
        ItemStack result = accessor.solyanka$output().getStack(0);
        if (first.isEmpty() || second.isEmpty() || result.isEmpty()) {
            return;
        }
        boolean secondIsBook = second.isOf(Items.ENCHANTED_BOOK);
        if (!secondIsBook && !result.isOf(first.getItem())) {
            return;
        }
        Map<Enchantment, Integer> firstMap = EnchantmentHelper.get(first);
        Map<Enchantment, Integer> secondMap = EnchantmentHelper.get(second);
        if (firstMap.isEmpty() || secondMap.isEmpty()) {
            return;
        }
        Map<Enchantment, Integer> resultMap = new LinkedHashMap<>(EnchantmentHelper.get(result));
        boolean changed = false;
        for (Map.Entry<Enchantment, Integer> entry : resultMap.entrySet()) {
            Enchantment enchantment = entry.getKey();
            Integer a = firstMap.get(enchantment);
            Integer b = secondMap.get(enchantment);
            if (a == null || b == null || !a.equals(b)) {
                continue;
            }
            int sum = a + b;
            int max = Math.max(enchantment.getMaxLevel(), EnchantLimits.maxLevel());
            int target = Math.min(sum, max);
            if (target > entry.getValue()) {
                entry.setValue(target);
                changed = true;
            }
        }
        if (changed) {
            EnchantmentHelper.set(resultMap, result);
        }
    }

    /**
     * C-25: множитель ремонта в наковальне — восстанавливаемая прочность
     * умножается на m. Обрабатывается механикой через общий триггер передачи
     * предмета, чтобы не дублировать расчёты.
     */
    @Inject(method = "onTakeOutput", at = @At("HEAD"))
    private void solyanka$onTakeOutput(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player == null || stack == null || stack.isEmpty()) {
            return;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            MechanicHooks.onTakeResult(serverPlayer, TransferListener.Source.ANVIL, stack);
        }
    }
}
