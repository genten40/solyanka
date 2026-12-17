package com.solyanka.mixin;

import com.solyanka.core.FoodContext;
import com.solyanka.core.PlayerState;
import com.solyanka.events.MechanicHooks;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Механики игрока:
 *  C-03 — урон по мобу и отражение урона при m < 1;
 *  C-13 — критические удары;
 *  C-12 — временный баф скорости добычи;
 *  C-17 — умножение насыщения от еды.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {

    /**
     * C-03/C-13: перехват итогового урона в {@code attack}.
     * Redirect ставится только на первую (основную) цель — урон по области
     * от «размашистого» удара остаётся ванильным.
     */
    @Redirect(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/Entity;damage(Lnet/minecraft/entity/damage/DamageSource;F)Z", ordinal = 0))
    private boolean solyanka$attackDamage(Entity target, DamageSource source, float amount) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!(self instanceof ServerPlayerEntity player) || !(target instanceof LivingEntity living)) {
            return target.damage(source, amount);
        }
        float modified = MechanicHooks.onAttack(player, living, amount);
        return target.damage(source, modified);
    }

    /** C-12: временный множитель скорости добычи из PlayerState. */
    @Inject(method = "getBlockBreakingSpeed", at = @At("RETURN"), cancellable = true)
    private void solyanka$miningSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (!(self instanceof ServerPlayerEntity player)) {
            return;
        }
        double boost = PlayerState.get(player, "C12_speed");
        if (boost <= 0.0) {
            return;
        }
        cir.setReturnValue((float) (cir.getReturnValueF() * Math.min(boost, 5.0)));
    }

    /** C-17: подготовка контекста приёма пищи (значения считаются механикой). */
    @Inject(method = "eatFood", at = @At("HEAD"))
    private void solyanka$foodBegin(World world, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (world.isClient() || !(self instanceof ServerPlayerEntity player)) {
            return;
        }
        if (stack == null || !stack.isFood()) {
            return;
        }
        net.minecraft.item.FoodComponent component = stack.getItem().getFoodComponent();
        if (component == null) {
            return;
        }
        float[] values = MechanicHooks.onFood(player, component.getHunger(), component.getSaturationModifier());
        FoodContext.set((int) Math.max(0, values[0]), Math.max(0.0f, values[1]));
    }

    @Inject(method = "eatFood", at = @At("RETURN"))
    private void solyanka$foodEnd(World world, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
        FoodContext.clear();
    }
}
