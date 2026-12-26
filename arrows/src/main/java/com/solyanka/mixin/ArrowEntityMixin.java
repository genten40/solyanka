package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Модуль F: особые стрелы (без новых предметов — только флаги в данных сущности).
 *
 *  - Самонаводящиеся: плавно доворачивают к цели не более 4° за тик,
 *    отключаются при потере прямой видимости и если цель присела.
 *  - Взрывные: детонируют при попадании; по умолчанию блоки не разрушают.
 */
@Mixin(ArrowEntity.class)
public abstract class ArrowEntityMixin {

    /** Максимальный доворот по умолчанию (градусы за тик). */
    private static final double DEFAULT_TURN_DEG = 4.0;

    @Inject(method = "tick", at = @At("HEAD"))
    private void solyanka$homingTick(CallbackInfo ci) {
        ArrowEntity self = (ArrowEntity) (Object) this;
        if (!(self.getWorld() instanceof ServerWorld world)) {
            return;
        }
        SolyankaEntityData data = (SolyankaEntityData) self;
        if (!data.solyanka$getBool("homing")) {
            return;
        }
        if (!ConfigManager.get().getBool("arrows.enabled")) {
            return;
        }
        LivingEntity target = solyanka$findTarget(world, self);
        if (target == null) {
            data.solyanka$setBool("homing", false);
            return;
        }
        if (target.isSneaking()) {
            // Присевший игрок «сбрасывает» наведение (ТЗ, модуль F).
            data.solyanka$setBool("homing", false);
            return;
        }
        Vec3d start = self.getPos();
        Vec3d end = target.getPos().add(0.0, target.getHeight() * 0.5, 0.0);
        HitResult hit = world.raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, self));
        if (hit.getType() != HitResult.Type.MISS) {
            data.solyanka$setBool("homing", false);
            return;
        }
        Vec3d velocity = self.getVelocity();
        double speed = velocity.length();
        if (speed < 1.0E-4) {
            return;
        }
        Vec3d desired = end.subtract(start).normalize();
        double turnDeg = ConfigManager.get().getInt("arrows.homingTurnDegPerTick");
        if (turnDeg <= 0) {
            turnDeg = DEFAULT_TURN_DEG;
        }
        Vec3d corrected = solyanka$rotateTowards(velocity.normalize(), desired, Math.toRadians(turnDeg));
        self.setVelocity(corrected.multiply(speed));
        self.velocityModified = true;
    }

    @Inject(method = "onHit", at = @At("TAIL"))
    private void solyanka$explosiveHit(LivingEntity target, CallbackInfo ci) {
        ArrowEntity self = (ArrowEntity) (Object) this;
        SolyankaEntityData data = (SolyankaEntityData) self;
        if (!data.solyanka$getBool("explosive")) {
            return;
        }
        if (!(self.getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!ConfigManager.get().getBool("arrows.enabled")) {
            return;
        }
        data.solyanka$setBool("explosive", false);
        float radius = (float) ConfigManager.get().getDouble("arrows.explosiveRadius");
        if (radius <= 0.0f) {
            radius = 3.0f;
        }
        boolean breakBlocks = ConfigManager.get().getBool("arrows.explosiveBreakBlocks");
        world.createExplosion(self, self.getX(), self.getBodyY(0.5), self.getZ(), radius,
                breakBlocks ? net.minecraft.world.World.ExplosionSourceType.TNT
                        : net.minecraft.world.World.ExplosionSourceType.NONE);
        self.discard();
    }

    /** Поиск ближайшей цели в радиусе наведения. */
    private LivingEntity solyanka$findTarget(ServerWorld world, ArrowEntity self) {
        double range = ConfigManager.get().getDouble("arrows.homingRange");
        if (range <= 0.0) {
            range = 32.0;
        }
        Entity owner = self.getOwner();
        LivingEntity best = null;
        double bestDistance = range * range;
        for (Entity entity : world.getOtherEntities(self, self.getBoundingBox().expand(range))) {
            if (!(entity instanceof LivingEntity living) || living == owner || !living.isAlive()) {
                continue;
            }
            if (owner != null && (living == owner || living.isTeammate(owner))) {
                continue;
            }
            double distance = self.squaredDistanceTo(living);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = living;
            }
        }
        return best;
    }

    /** Поворот вектора к цели не более чем на maxAngle радиан. */
    private static Vec3d solyanka$rotateTowards(Vec3d from, Vec3d to, double maxAngle) {
        double dot = Math.max(-1.0, Math.min(1.0, from.dotProduct(to)));
        double angle = Math.acos(dot);
        if (angle <= maxAngle || angle < 1.0E-6) {
            return to;
        }
        double t = maxAngle / angle;
        Vec3d result = from.multiply(1.0 - t).add(to.multiply(t));
        double length = result.length();
        return length < 1.0E-6 ? to : result.multiply(1.0 / length);
    }
}
