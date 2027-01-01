package com.solyanka.mixin;

import com.solyanka.core.ActionContext;
import com.solyanka.core.LootScale;
import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Механики, привязанные к LivingEntity:
 *  C-04 — урон от падения (подброс или повышенный урон);
 *  C-08 — множитель лута с мобов;
 *  C-11 — длительность эффектов зелий;
 *  C-20 — блокирование щитом;
 *  C-21 — лечение;
 *  C-34 — входящий урон.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /**
     * C-04: вместо ванильного расчёта урона от падения используется расчёт
     * с множителем механики. При m > 1 урон обнуляется (механика подбрасывает
     * игрока и выдаёт Slow Falling), при m < 1 — увеличивается.
     */
    @org.spongepowered.asm.mixin.Shadow
    protected abstract int computeFallDamage(float fallDistance, float damageMultiplier);

    @Redirect(method = "handleFallDamage",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;computeFallDamage(FF)I"))
    private int solyanka$fallDamage(LivingEntity self, float fallDistance, float damageMultiplier) {
        int vanilla = self == (Object) this
                ? this.computeFallDamage(fallDistance, damageMultiplier)
                : ((LivingEntityMixin) (Object) self).computeFallDamage(fallDistance, damageMultiplier);
        if (!(self instanceof ServerPlayerEntity player)) {
            return vanilla;
        }
        float[] multiplier = {damageMultiplier};
        MechanicHooks.onFallDamage(player, fallDistance, multiplier);
        if (multiplier[0] <= 0.0f) {
            return 0;
        }
        if (multiplier[0] == damageMultiplier) {
            return vanilla;
        }
        float ratio = multiplier[0] / Math.max(damageMultiplier, 1.0E-4f);
        int scaled = Math.max(0, MathHelper.ceil(vanilla * ratio));
        if (ratio > 1.5f && fallDistance >= 1.5f) {
            // Неудача бьёт и при коротком падении: ванильные «безопасные»
            // 2 блока при глубоком провале становятся смертельными.
            int floor = MathHelper.ceil((fallDistance - 1.0f) * (ratio - 1.0f));
            scaled = Math.max(scaled, Math.min(40, floor));
        }
        return scaled;
    }

    /** C-08: множитель дропа с мобов (учитывается миксином Entity#dropStack). */
    @Inject(method = "dropLoot", at = @At("HEAD"))
    private void solyanka$lootBegin(DamageSource source, boolean causedByPlayer, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self.getWorld() instanceof net.minecraft.server.world.ServerWorld)) {
            return;
        }
        if (source != null && source.getAttacker() instanceof ServerPlayerEntity player) {
            LootScale.push(MechanicHooks.computeDropScale(player, DropListener.Source.MOB));
        } else {
            LootScale.push(1.0);
        }
    }

    @Inject(method = "dropLoot", at = @At("RETURN"))
    private void solyanka$lootEnd(DamageSource source, boolean causedByPlayer, CallbackInfo ci) {
        LootScale.pop();
    }

    /** C-11: длительность эффектов, полученных из зелья игрока. */
    @ModifyVariable(method = "addStatusEffect(Lnet/minecraft/entity/effect/StatusEffectInstance;Lnet/minecraft/entity/Entity;)Z",
            at = @At("HEAD"), argsOnly = true, index = 1)
    private StatusEffectInstance solyanka$modifyEffect(StatusEffectInstance effect) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayerEntity player && effect != null && ActionContext.has(ActionContext.POTION)) {
            return MechanicHooks.onEffectApplied(player, effect);
        }
        return effect;
    }

    /** C-21: лечение игрока от зелий и золотых яблок. */
    @ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true, index = 1)
    private float solyanka$heal(float amount) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self instanceof ServerPlayerEntity player && ActionContext.has(ActionContext.HEAL)) {
            return MechanicHooks.onHeal(player, amount);
        }
        return amount;
    }

    /** C-34: входящий урон по игроку (обратная полярность). */
    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void solyanka$incomingDamage(DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!(self instanceof ServerPlayerEntity player)) {
            return;
        }
        float value = cir.getReturnValueF();
        if (value <= 0.0f) {
            return;
        }
        float modified = MechanicHooks.onIncomingDamage(player, source, value);
        if (modified != value) {
            cir.setReturnValue(modified);
        }
    }

    /** C-20: блокирование щитом — износ щита зависит от выпавшего множителя. */
    @Redirect(method = "damage",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;damageShield(F)V"))
    private void solyanka$shieldBlock(LivingEntity self, float amount) {
        if (self instanceof ServerPlayerEntity player) {
            self.damageShield(MechanicHooks.onShieldBlock(player, amount));
            return;
        }
        self.damageShield(amount);
    }
}
