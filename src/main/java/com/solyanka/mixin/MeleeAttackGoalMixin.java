package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * E4: «Дальняя рука» эндермена — дальность ближнего боя до 4.5 блоков
 * (при наличии прямой видимости, что проверяет сам MeleeAttackGoal).
 *
 * Ванильный {@code getSquaredMaxAttackDistance} возвращает квадрат дистанции,
 * это учтено в расчёте.
 */
@Mixin(MeleeAttackGoal.class)
public abstract class MeleeAttackGoalMixin {

    @Shadow
    @Final
    protected PathAwareEntity mob;

    @Inject(method = "getSquaredMaxAttackDistance", at = @At("RETURN"), cancellable = true)
    private void solyanka$endermanReach(LivingEntity entity, CallbackInfoReturnable<Double> cir) {
        if (!(this.mob instanceof EndermanEntity)) {
            return;
        }
        if (!ConfigManager.get().getBool("smartMobs.endermanReach")) {
            return;
        }
        if ("off".equalsIgnoreCase(ConfigManager.get().getStr("smartMobs.mode"))) {
            return;
        }
        double reach = 4.5 + entity.getWidth() * 0.5;
        cir.setReturnValue(reach * reach);
    }
}
