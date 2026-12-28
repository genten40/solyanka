package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.MultiplierCore;
import com.solyanka.core.RollContext;
import com.solyanka.core.SolyankaEntityData;
import com.solyanka.core.TickQueue;
import com.solyanka.events.MechanicHooks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-18 «Стрельба (лук/арбалет)».
 *
 * <p>И лук, и арбалет создают стрелу через {@code ArrowItem.createArrow} —
 * то есть через конструктор {@code new ArrowEntity(world, стрелок)}. Здесь,
 * сразу после создания, делается ОДИН бросок множителя на выстрел:
 *
 * <ul>
 *   <li>урон стрелы умножается на m (в {@code ShootingMechanic});</li>
 *   <li>при m ≥ {@code arrows.homingThreshold} стрела самонаводящаяся;</li>
 *   <li>при m ≥ {@code arrows.explosiveThreshold} — взрывная;</li>
 *   <li>при m ≥ {@code arrows.volleyFrom} вылетает не одна стрела, а веер
 *       (см. {@link #solyanka$volley}).</li>
 * </ul>
 *
 * <p>Бросок раньше делался в следующем тике через {@code TickQueue}, из-за чего
 * стрела успевала улететь, а часть выстрелов (арбалет) вообще не перехватывалась.
 * Теперь множитель считается синхронно, до спавна стрелы.
 */
@Mixin(ArrowEntity.class)
public abstract class ArrowEntitySpawnMixin {

    @Inject(method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void solyanka$onArrowCreated(World world, LivingEntity owner, CallbackInfo ci) {
        if (world == null || world.isClient() || !(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (RollContext.isProcessing()) {
            // Стрелы, созданные самим модом (веер), не запускают новый бросок.
            return;
        }
        if (!ConfigManager.get().getBool("mechanics.C18_shooting")) {
            return;
        }
        ArrowEntity self = (ArrowEntity) (Object) this;

        // Один бросок на выстрел: урон и количество стрел считаются по одному числу.
        double multiplier = MultiplierCore.roll(player, "C-18");
        MechanicHooks.onArrowShot(player, self, 0, multiplier);
        if (multiplier <= 1.0) {
            return;
        }

        double volleyFrom = ConfigManager.get().getDouble("arrows.volleyFrom");
        if (volleyFrom <= 0.0) {
            volleyFrom = 1.1;
        }
        if (multiplier < volleyFrom) {
            return;
        }
        int maxArrows = Math.max(1, ConfigManager.get().getInt("mechanics.C18_maxArrows"));
        int arrows = (int) Math.min(Math.max(2, Math.round(multiplier)), maxArrows);
        ((SolyankaEntityData) self).solyanka$setBool("volley", true);
        // Дополнительные стрелы создаём в следующем тике: основная ещё не в мире.
        TickQueue.submit(() -> RollContext.runInternal(
                () -> solyanka$volley(player, self, arrows - 1, multiplier)));
    }

    /** Веер: дополнительные стрелы вокруг основной. */
    private void solyanka$volley(ServerPlayerEntity player, ArrowEntity self, int count, double multiplier) {
        if (self.isRemoved() || !(self.getWorld() instanceof ServerWorld world)) {
            return;
        }
        double spreadDegrees = 5.0;
        double half = (count + 1) / 2.0;
        for (int i = 0; i < count; i++) {
            double offset = (i + 1 - half) * spreadDegrees;
            ArrowEntity extra = new ArrowEntity(world, player);
            extra.setPos(self.getX(), self.getY(), self.getZ());
            double angle = Math.toRadians(offset);
            double vx = self.getVelocity().x;
            double vz = self.getVelocity().z;
            double rotatedX = vx * Math.cos(angle) - vz * Math.sin(angle);
            double rotatedZ = vx * Math.sin(angle) + vz * Math.cos(angle);
            extra.setVelocity(rotatedX, self.getVelocity().y,
                    rotatedZ, (float) self.getVelocity().length(), 1.0f);
            extra.setDamage(Math.max(self.getDamage() * 0.5, 1.0));
            // Дополнительные стрелы получают тот же множитель (уже посчитанный).
            final int index = i + 1;
            MechanicHooks.onArrowShot(player, extra, index, multiplier);
            world.spawnEntity(extra);
        }
    }
}
