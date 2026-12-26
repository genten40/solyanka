package com.solyanka.registry.trigger;

import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок выпустил стрелу» (C-18, а также модуль F: особые стрелы).
 */
public interface ShootingListener {

    /**
     * Вызывается сразу после создания стрелы, до её появления в мире.
     *
     * @param arrow выпущенная стрела (уже с заданной скоростью)
     * @param index порядковый номер стрелы в залпе (0 — основная)
     */
    void onArrowShot(ServerPlayerEntity player, PersistentProjectileEntity arrow, int index, double m);
}
