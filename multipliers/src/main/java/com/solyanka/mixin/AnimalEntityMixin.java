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

    /**
     * C-10, неудачная ветка: при m &lt; 1 животные могут «не суметь» — детёныш
     * не появляется, любовь сбрасывается, еда уже потрачена. Раньше при m &lt; 1
     * просто не было бонуса, то есть неудача никак не ощущалась.
     */
    @Inject(method = "breed(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/passive/AnimalEntity;)V",
            at = @At("HEAD"), cancellable = true)
    private void solyanka$breedRuin(ServerWorld world, AnimalEntity other, CallbackInfo ci) {
        if (!com.solyanka.config.ConfigManager.get().getBool("balance.penalties")) {
            return;
        }
        AnimalEntity self = (AnimalEntity) (Object) this;
        ServerPlayerEntity player = self.getLovingPlayer();
        if (player == null) {
            player = other.getLovingPlayer();
        }
        if (player == null || !MultiplierCore.isMechanicEnabled("C-10")) {
            return;
        }
        double m = MultiplierCore.roll(player, "C-10");
        if (m >= 1.0 || player.getRandom().nextDouble() >= 1.0 - m) {
            return;
        }
        self.resetLoveTicks();
        other.resetLoveTicks();
        ci.cancel();
    }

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
