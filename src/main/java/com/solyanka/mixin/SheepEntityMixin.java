package com.solyanka.mixin;

import com.solyanka.core.LootScale;
import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-29: стрижка овец — количество шерсти умножается на m.
 *
 * Множитель выставляется на время ванильного {@code sheared}, дроп идёт
 * через {@code Entity#dropItem} и масштабируется в {@code EntityMixin}.
 */
@Mixin(SheepEntity.class)
public abstract class SheepEntityMixin {

    @Inject(method = "sheared", at = @At("HEAD"))
    private void solyanka$shearBegin(SoundCategory soundCategory, CallbackInfo ci) {
        SheepEntity self = (SheepEntity) (Object) this;
        if (self.getWorld() instanceof ServerWorld world) {
            net.minecraft.entity.player.PlayerEntity closest = world.getClosestPlayer(self, 8.0);
            if (closest instanceof ServerPlayerEntity player) {
                LootScale.push(MechanicHooks.computeDropScale(player, DropListener.Source.SHEARING));
                return;
            }
        }
        LootScale.push(1.0);
    }

    @Inject(method = "sheared", at = @At("RETURN"))
    private void solyanka$shearEnd(SoundCategory soundCategory, CallbackInfo ci) {
        LootScale.pop();
    }
}
