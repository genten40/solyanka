package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.MultiplierCore;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-10: размножение животных — рождается clamp(floor(m), 1, 8) детёнышей.
 */
@Mixin(AnimalEntity.class)
public abstract class AnimalEntityMixin {

    @Inject(method = "breed(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/passive/AnimalEntity;)V",
            at = @At("TAIL"))
    private void solyanka$extraBabies(ServerWorld world, AnimalEntity other, CallbackInfo ci) {
        AnimalEntity self = (AnimalEntity) (Object) this;
        ServerPlayerEntity player = self.getLovingPlayer();
        if (player == null) {
            player = other.getLovingPlayer();
        }
        if (player == null) {
            return;
        }
        double m = MultiplierCore.roll(player, "C-10");
        if (m <= 1.0) {
            return;
        }
        int max = Math.max(1, ConfigManager.get().getInt("mechanics.C10_maxBabies"));
        int count = (int) Math.min(Math.floor(m), max);
        for (int i = 1; i < count; i++) {
            PassiveEntity baby = self.createChild(world, other);
            if (baby == null) {
                break;
            }
            baby.setBaby(true);
            baby.refreshPositionAndAngles(self.getX(), self.getY(), self.getZ(), 0.0f, 0.0f);
            world.spawnEntityAndPassengers(baby);
        }
    }
}
