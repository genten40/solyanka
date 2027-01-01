package com.solyanka.mixin;

import com.solyanka.multipliers.ArrowBundle;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Самонаведение и взрывы стрел мода «Иксы» (C-18).
 *
 * <p>Каждая стрела пучка живёт по своим данным сущности, поэтому
 * самонаводится и взрывается весь пучок, а не только первая стрела.
 */
@Mixin(ArrowEntity.class)
public abstract class ArrowBundleTickMixin {

    @Inject(method = "tick", at = @At("HEAD"))
    private void solyanka$bundleTick(CallbackInfo ci) {
        ArrowEntity self = (ArrowEntity) (Object) this;
        World world = self.getWorld();
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        ArrowBundle.tick(self, serverWorld);
    }

    @Inject(method = "onHit", at = @At("TAIL"))
    private void solyanka$bundleHit(LivingEntity target, CallbackInfo ci) {
        ArrowEntity self = (ArrowEntity) (Object) this;
        World world = self.getWorld();
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        ArrowBundle.onHit(self, serverWorld);
    }
}
