package com.solyanka.mixin;

import com.solyanka.enchant.EnchantLimits;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Модуль A: безлимитные зачарования.
 *
 * A1 — снятие лимита максимального уровня. Ванильные чары переопределяют
 * {@code getMaxLevel} в своих классах, поэтому базовый метод трогаем аккуратно:
 * чары с единственным уровнем (Починка, Шёлковое касание, Бесконечность…)
 * сохраняют уровень 1, остальные получают потолок из конфига.
 *
 * A4 — отображение уровней выше 10 арабскими цифрами (без сырых ключей
 * локализации вида enchantment.level.127).
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {

    @Inject(method = "getMaxLevel", at = @At("RETURN"), cancellable = true)
    private void solyanka$getMaxLevel(CallbackInfoReturnable<Integer> cir) {
        int vanilla = cir.getReturnValueI();
        if (vanilla <= 1) {
            // Одноуровневые чары (Mending, Silk Touch, Infinity, Flame…) не меняем.
            return;
        }
        int configured = EnchantLimits.maxLevel();
        if (configured > vanilla) {
            cir.setReturnValue(configured);
        }
    }

    /**
     * A7: несовместимые чары (Защита + Огнеупорность, Острота + Небесная кара…).
     *
     * <p>Ванильная наковальня вызывает {@code canCombine} и при {@code false}
     * не переносит чару. Возвращаем {@code true}, если включён
     * {@code enchant.allowIncompatible} — тогда в наковальне можно собрать любую
     * комбинацию чар на одном предмете.
     */
    @Inject(method = "canCombine", at = @At("HEAD"), cancellable = true)
    private void solyanka$canCombine(Enchantment other, CallbackInfoReturnable<Boolean> cir) {
        if (other == null) {
            return;
        }
        if (EnchantLimits.allowIncompatible()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "getName", at = @At("HEAD"), cancellable = true)
    private void solyanka$getName(int level, CallbackInfoReturnable<Text> cir) {
        if (level > 10 && EnchantLimits.arabicNumerals()) {
            cir.setReturnValue(EnchantLimits.getName((Enchantment) (Object) this, level));
        }
    }
}
