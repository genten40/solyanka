package com.solyanka.mixin;

import com.solyanka.core.SolyankaEntityData;
import com.solyanka.events.MechanicHooks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-19: при поджоге TNT игроком фиксируется множитель силы взрыва.
 * Он сохраняется в данных сущности и применяется в {@code ExplosionMixin}.
 */
@Mixin(TntEntity.class)
public abstract class TntEntityMixin {

    @Inject(method = "<init>(Lnet/minecraft/world/World;DDDLnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void solyanka$markPower(World world, double x, double y, double z, LivingEntity igniter, CallbackInfo ci) {
        if (world == null || world.isClient() || !(igniter instanceof ServerPlayerEntity player)) {
            return;
        }
        double multiplier = MechanicHooks.onExplosionPower(player);
        if (multiplier != 1.0) {
            ((SolyankaEntityData) this).solyanka$setDouble("explosionPower", multiplier);
        }
    }
}
