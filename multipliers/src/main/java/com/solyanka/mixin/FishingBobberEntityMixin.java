package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.LootScale;
import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * C-16: улов умножается на m.
 *
 * Ванильный {@code use} генерирует лут по таблице и создаёт по одному
 * {@code ItemEntity} на стак — здесь количество корректируется.
 *
 * Дополнительно (A5) исправляется формула Lure: при уровне выше 5
 * ванильный таймер ожидания уходил в минус и рыба не клевала вообще.
 */
@Mixin(FishingBobberEntity.class)
public abstract class FishingBobberEntityMixin {

    @Shadow
    private int waitCountdown;

    @Shadow
    private int lureLevel;

    @Shadow
    private int hookCountdown;

    @Shadow
    private int fishTravelCountdown;

    @Shadow
    public abstract PlayerEntity getPlayerOwner();

    @Inject(method = "use", at = @At("HEAD"))
    private void solyanka$beginUse(ItemStack usedItem, CallbackInfoReturnable<Integer> cir) {
        PlayerEntity owner = this.getPlayerOwner();
        if (owner instanceof ServerPlayerEntity player) {
            LootScale.push(MechanicHooks.computeDropScale(player, DropListener.Source.FISHING));
        } else {
            LootScale.push(1.0);
        }
    }

    @Inject(method = "use", at = @At("RETURN"))
    private void solyanka$endUse(ItemStack usedItem, CallbackInfoReturnable<Integer> cir) {
        LootScale.pop();
    }

    @Redirect(method = "use",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;spawnEntity(Lnet/minecraft/entity/Entity;)Z"))
    private boolean solyanka$spawnScaled(World world, Entity entity) {
        double scale = LootScale.current();
        if (scale != 1.0 && entity instanceof ItemEntity itemEntity && world instanceof ServerWorld serverWorld) {
            ItemStack stack = itemEntity.getStack();
            int total = LootScale.scaledCount(stack.getCount(), scale, serverWorld.random);
            if (total <= 0) {
                return true;
            }
            LootScale.spawnAggregated(serverWorld, itemEntity.getPos(), stack, total, 0.5);
            return true;
        }
        return world.spawnEntity(entity);
    }

    /** A5: не даём таймеру ожидания уйти в минус при Lure > 5. */
    @Inject(method = "tickFishingLogic", at = @At("TAIL"))
    private void solyanka$fixLure(net.minecraft.util.math.BlockPos pos, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!ConfigManager.get().getBool("enchant.uncapEffects")) {
            return;
        }
        if (this.lureLevel > 5 && this.waitCountdown <= 0 && this.hookCountdown <= 0 && this.fishTravelCountdown <= 0) {
            this.waitCountdown = 1;
        }
    }
}
