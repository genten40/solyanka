package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.SolyankaEntityData;
import com.solyanka.smart.SkeletonMeleeGoal;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Модуль E2: скелеты.
 *
 *  - Ближний бой: при дистанции ≤ 4 блоков и наличии меча/топора скелет
 *    переключается на {@link SkeletonMeleeGoal} (приоритет выше лука).
 *  - Меткость: стрельба с упреждением по движению цели и меньшим разбросом.
 *  - Залп: после выстрела координируется группа до 4 скелетов.
 *  - Особые стрелы (модуль F) выдаются с шансом из конфига.
 */
@Mixin(AbstractSkeletonEntity.class)
public abstract class AbstractSkeletonEntityMixin {

    /** Признак, что механики скелета уже инициализированы. */
    @Unique
    private boolean solyanka$goalAdded;

    @Inject(method = "updateAttackType", at = @At("TAIL"))
    private void solyanka$addMeleeGoal(CallbackInfo ci) {
        if (this.solyanka$goalAdded) {
            return;
        }
        AbstractSkeletonEntity self = (AbstractSkeletonEntity) (Object) this;
        ((MobEntityAccessor) (Object) this).solyanka$goalSelector().add(3, new MeleeAttackGoal((net.minecraft.entity.mob.PathAwareEntity) self, 1.2, false) {
            @Override
            public boolean canStart() {
                return com.solyanka.smart.SkeletonMeleeGoal.canUseMelee((net.minecraft.entity.mob.MobEntity) self)
                        && super.canStart();
            }

            @Override
            public boolean shouldContinue() {
                return com.solyanka.smart.SkeletonMeleeGoal.canUseMelee((net.minecraft.entity.mob.MobEntity) self)
                        && super.shouldContinue();
            }
        });
        this.solyanka$goalAdded = true;
    }

    /**
     * E2: упреждение и снижение разброса.
     * Заодно на стрелу ставятся флаги особых стрел (модуль F).
     */
    @Redirect(method = "attack",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/entity/projectile/PersistentProjectileEntity;setVelocity(DDDFF)V"))
    private void solyanka$aimedShot(PersistentProjectileEntity arrow, double x, double y, double z,
                                    float speed, float divergence) {
        AbstractSkeletonEntity self = (AbstractSkeletonEntity) (Object) this;
        LivingEntity target = self.getTarget();
        boolean precision = ConfigManager.get().getBool("smartMobs.skeletonPrecision")
                && !"off".equalsIgnoreCase(ConfigManager.get().getStr("smartMobs.mode"));
        if (target == null || self.getWorld().isClient()) {
            arrow.setVelocity(x, y, z, speed, divergence);
        } else if (!precision) {
            arrow.setVelocity(x, y, z, speed, divergence);
        } else {
            // Упреждение: цель сместится на velocity * время полёта.
            Vec3d predicted = target.getPos().add(target.getVelocity().multiply(3.0));
            double dx = predicted.x - self.getX();
            double dy = predicted.y + target.getHeight() * 0.4 - arrow.getY();
            double dz = predicted.z - self.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            arrow.setVelocity(dx, dy + horizontal * 0.2, dz, speed, Math.max(0.5f, divergence * 0.4f));
        }
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        if (((SolyankaEntityData) self).solyanka$getBool("arrowHoming")) {
            data.solyanka$setBool("homing", true);
        }
        if (((SolyankaEntityData) self).solyanka$getBool("arrowExplosive")) {
            data.solyanka$setBool("explosive", true);
        }
    }

    /** E2: координация залпа до 4 скелетов. */
    @Inject(method = "attack", at = @At("TAIL"))
    private void solyanka$volley(LivingEntity target, float pullProgress, CallbackInfo ci) {
        AbstractSkeletonEntity self = (AbstractSkeletonEntity) (Object) this;
        com.solyanka.smart.SmartBrain.onSkeletonShot(self, target);
    }
}
