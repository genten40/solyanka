package com.solyanka.mixin;

import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.Entity;
import net.minecraft.world.explosion.Explosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-19: сила взрыва умножается на m с капом радиуса 32 блока.
 *
 * Множитель записывается в данные сущности TNT в момент поджога игроком
 * (см. {@code TntEntityMixin}) и читается здесь. Взрывы мобов (криперы)
 * множитель не получают — множители применяются только к действиям игрока.
 */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {

    @Shadow
    @Final
    @Mutable
    private float power;

    @Shadow
    @Final
    private Entity entity;

    @Unique
    private boolean solyanka$powerScaled;

    @Inject(method = "collectBlocksAndDamageEntities", at = @At("HEAD"))
    private void solyanka$scaleBlocks(CallbackInfo ci) {
        solyanka$applyPowerScale();
    }

    @Inject(method = "affectWorld", at = @At("HEAD"))
    private void solyanka$scaleWorld(boolean particles, CallbackInfo ci) {
        solyanka$applyPowerScale();
    }

    @Unique
    private void solyanka$applyPowerScale() {
        if (this.solyanka$powerScaled || this.entity == null) {
            return;
        }
        this.solyanka$powerScaled = true;
        if (!(this.entity instanceof SolyankaEntityData data) || !data.solyanka$has("explosionPower")) {
            return;
        }
        double multiplier = data.solyanka$getDouble("explosionPower");
        if (multiplier == 1.0 || multiplier <= 0.0) {
            return;
        }
        int configuredMax = com.solyanka.config.ConfigManager.get().getInt("mechanics.C19_maxRadius");
        float maxPower = configuredMax > 0 ? configuredMax : 1024.0f;
        // Закон 1.7.0: объём взрыва растёт ровно в m раз, а сила взрыва — это
        // линейный размер, то есть ∛m. multiplier < 1 — провал: взрыв слабее.
        this.power = (float) Math.max(0.05, Math.min(this.power * Math.cbrt(multiplier), maxPower));
    }
}
