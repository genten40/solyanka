package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.enchant.EnchantLimits;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A5: «Quick Charge выше 5 уровня — исправить формулы, чтобы арбалет заряжался».
 *
 * Ванильная формула {@code 25 - 5 * level} при уровне > 5 даёт ноль или
 * отрицательное время заряжания. Ограничиваем минимум одним тиком.
 *
 * A8: мульти-выстрел выше 1 уровня. Ванилла жёстко стреляет 3 снарядами
 * ({@code i == 0 ? 1 : 3}). Здесь после ванильного залпа добавляются стрелы:
 * уровень 2 → 5, уровень 3 → 7 и т.д. (кап — {@code enchant.multishotMaxArrows}).
 * Новые стрелы создаются внутри {@code RollContext.runInternal}, чтобы не
 * порождать новых бросков множителей.
 */
@Mixin(CrossbowItem.class)
public abstract class CrossbowItemMixin {

    @Inject(method = "shootAll", at = @At("TAIL"))
    private static void solyanka$extraMultishot(World world, LivingEntity shooter, Hand hand,
                                                ItemStack stack, float speed, float divergence,
                                                CallbackInfo ci) {
        if (!(world instanceof ServerWorld serverWorld) || !(shooter instanceof ServerPlayerEntity player)) {
            return;
        }
        int level = EnchantmentHelper.getLevel(Enchantments.MULTISHOT, stack);
        if (level <= 1) {
            return;
        }
        int vanilla = 3;
        int cap = EnchantLimits.multishotMaxArrows();
        int total = Math.min(1 + 2 * level, cap);
        int extra = total - vanilla;
        if (extra <= 0) {
            return;
        }
        com.solyanka.core.RollContext.runInternal(() -> {
            for (int i = 0; i < extra; i++) {
                ArrowEntity arrow = new ArrowEntity(serverWorld, player);
                arrow.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                double spread = 6.0 * (i - extra / 2.0);
                arrow.setVelocity(player, player.getPitch(), player.getYaw() + (float) spread, 0.0f,
                        speed * 3.0f, divergence);
                arrow.setCritical(true);
                arrow.setDamage(2.0);
                serverWorld.spawnEntity(arrow);
            }
        });
    }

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
