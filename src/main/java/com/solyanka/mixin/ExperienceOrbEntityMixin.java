package com.solyanka.mixin;

import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.ExperienceListener;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * C-07: опыт — значение орба умножается на m (кап 10000).
 *
 * Опыт добавляется напрямую (а не через разбиение на орбы), поэтому
 * количество не ограничено ванильным размером орба.
 */
@Mixin(ExperienceOrbEntity.class)
public abstract class ExperienceOrbEntityMixin {

    @Redirect(method = "onPlayerCollision",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerEntity;addExperience(I)V"))
    private void solyanka$experience(PlayerEntity player, int amount) {
        int value = amount;
        if (player instanceof ServerPlayerEntity serverPlayer) {
            value = MechanicHooks.onExperience(serverPlayer, ExperienceListener.Source.ORB, amount);
        }
        player.addExperience(value);
    }
}
