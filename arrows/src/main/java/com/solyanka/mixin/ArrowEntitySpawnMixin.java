package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.RollContext;
import com.solyanka.core.SolyankaEntityData;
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
 * C-18 «Стрельба (Лук/Арбакет)»: залп веером.
 *
 * Стрела игрока создаётся ванильным кодом через
 * {@code new ArrowEntity(world, player)}. Здесь, после создания, в следующем
 * тике выполняется бросок множителя и спавнятся дополнительные стрелы
 * (clamp(round(m), 1, {@code mechanics.C18_maxArrows})) с разбросом по
 * горизонтали — «веер».
 *
 * Стрелы мобов (скелеты) множителей не получают: броски применяются только
 * к действиям игрока (ТЗ B2).
 */
@Mixin(ArrowEntity.class)
public abstract class ArrowEntitySpawnMixin {

    @Inject(method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void solyanka$scheduleVolley(World world, LivingEntity owner, CallbackInfo ci) {
        if (world == null || world.isClient() || !(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (RollContext.isProcessing()) {
            // Стрелы, созданные самим модом (веер), не запускают новый залп.
            return;
        }
        ArrowEntity self = (ArrowEntity) (Object) this;
        // ВАЖНО: без runInternal — иначе бросок множителя считается «внутренним»
        // и подавляется (именно из-за этого иксы на стрелы не работали).
        com.solyanka.core.TickQueue.submit(() -> solyanka$volley(player, self));
    }

    /** Создать веер стрел и применить множитель к урону. */
    private void solyanka$volley(ServerPlayerEntity player, ArrowEntity self) {
        if (self.isRemoved() || !(self.getWorld() instanceof ServerWorld world)) {
            return;
        }
        if (!ConfigManager.get().getBool("mechanics.C18_shooting")) {
            return;
        }
        int maxArrows = Math.max(1, ConfigManager.get().getInt("mechanics.C18_maxArrows"));
        double multiplier = com.solyanka.core.MultiplierCore.roll(player, "C-18");
        if (multiplier == 1.0) {
            return;
        }
        MechanicHooks.onArrowShot(player, self, 0, multiplier);
        int arrows = (int) Math.min(Math.max(1, Math.round(multiplier)), maxArrows);
        if (arrows <= 1) {
            return;
        }
        double spreadDegrees = 6.0;
        double half = (arrows - 1) / 2.0;
        ((SolyankaEntityData) self).solyanka$setBool("volley", true);
        RollContext.runInternal(() -> solyanka$spawnExtras(player, self, arrows - 1, spreadDegrees, half, multiplier));
    }

    /** Дополнительные стрелы веера (внутри internal-контекста: без новых бросков). */
    private void solyanka$spawnExtras(ServerPlayerEntity player, ArrowEntity self, int count,
                                      double spreadDegrees, double half, double multiplier) {
        ServerWorld world = (ServerWorld) self.getWorld();
        for (int i = 0; i < count; i++) {
            double offset = (i + 1 - half) * spreadDegrees;
            ArrowEntity extra = new ArrowEntity(world, player);
            extra.setPos(self.getX(), self.getY(), self.getZ());
            double angle = Math.toRadians(offset);
            double vx = self.getVelocity().x;
            double vz = self.getVelocity().z;
            double rotatedX = vx * Math.cos(angle) - vz * Math.sin(angle);
            double rotatedZ = vx * Math.sin(angle) + vz * Math.cos(angle);
            extra.setVelocity(rotatedX, self.getVelocity().y + 0.05, rotatedZ,
                    (float) self.getVelocity().length(), 1.0f);
            extra.setDamage(self.getDamage() * 0.35);
            // Дополнительные стрелы используют тот же множитель (index > 0 → слабее).
            final int volleyIndex = i + 1;
            RollContext.runInternal(() -> MechanicHooks.onArrowShot(player, extra, volleyIndex, multiplier));
            world.spawnEntity(extra);
        }
    }
}
