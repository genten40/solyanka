package com.solyanka.mixin;

import com.solyanka.enchant.EnchantLimits;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Модуль A: работа с уровнями зачарований в NBT и генерация вариантов для стола.
 *
 * A1 — ванильный {@code getLevelFromNbt} клампит уровень диапазоном 0..255.
 *      Здесь кламп заменяется на потолок из конфига (safe 255 / experimental).
 *      Для уровней выше 32767 (вне диапазона short) дополнительно пишется
 *      целочисленный тег {@code solyanka:level}.
 *
 * A2 — при подборе вариантов для стола учитывается расширенный максимум
 *      (ванильный цикл начинается с max_level чары).
 */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {

    /** Дополнительный тег для уровней, не влезающих в short. */
    private static final String SOLYANKA_LEVEL_KEY = "solyanka:level";

    @Inject(method = "getLevelFromNbt", at = @At("HEAD"), cancellable = true)
    private static void solyanka$getLevelFromNbt(NbtCompound nbt, CallbackInfoReturnable<Integer> cir) {
        if (nbt == null) {
            cir.setReturnValue(0);
            return;
        }
        int level = nbt.contains(SOLYANKA_LEVEL_KEY)
                ? nbt.getInt(SOLYANKA_LEVEL_KEY)
                : nbt.getInt("lvl");
        if (level < 0) {
            level = 0;
        }
        int max = EnchantLimits.maxLevel();
        if (level > max) {
            level = max;
        }
        cir.setReturnValue(level);
    }

    @Inject(method = "writeLevelToNbt", at = @At("TAIL"))
    private static void solyanka$writeLevelToNbt(NbtCompound nbt, int level, CallbackInfo ci) {
        if (nbt == null) {
            return;
        }
        if (level > Short.MAX_VALUE) {
            nbt.putInt(SOLYANKA_LEVEL_KEY, level);
        } else {
            nbt.remove(SOLYANKA_LEVEL_KEY);
        }
    }

    @Inject(method = "createNbt", at = @At("TAIL"))
    private static void solyanka$createNbt(Identifier id, int level, CallbackInfoReturnable<NbtCompound> cir) {
        NbtCompound nbt = cir.getReturnValue();
        if (nbt != null && level > Short.MAX_VALUE) {
            nbt.putInt(SOLYANKA_LEVEL_KEY, level);
        }
    }

    @Redirect(method = "getPossibleEntries",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/enchantment/Enchantment;getMaxLevel()I"))
    private static int solyanka$extendedMaxLevel(Enchantment enchantment) {
        return Math.max(enchantment.getMaxLevel(), EnchantLimits.maxLevel());
    }
}
