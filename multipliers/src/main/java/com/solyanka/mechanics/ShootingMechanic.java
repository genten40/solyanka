package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShootingListener;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-18 «Стрельба из лука/арбалета ванильными стрелами» — мод «Иксы».
 *
 *  - урон снаряда умножается на выпавший множитель (кап 1024);
 *  - количество стрел в залпе (веер) считается в {@code ArrowEntitySpawnMixin}:
 *    clamp(round(m), 1, {@code mechanics.C18_maxArrows}).
 *
 * Особые стрелы (взрыв, автонаводка, мультистрел) — это мод «Стрелы»,
 * отдельные предметы; здесь их нет.
 */
public final class ShootingMechanic extends AbstractMechanic implements ShootingListener {

    public ShootingMechanic() {
        super("C-18", "C18_shooting");
    }

    @Override
    public void onArrowShot(ServerPlayerEntity player, PersistentProjectileEntity arrow, int index, double m) {
        if (m == 1.0) {
            return;
        }
        double damage = arrow.getDamage();
        arrow.setDamage(Math.min(Math.max(damage * m, 0.0), 1024.0));
        if (index > 0) {
            // Дополнительные стрелы веера летят «размазанно», чтобы не бить в одну точку.
            arrow.setDamage(Math.max(arrow.getDamage() * 0.35, 1.0));
        }
    }
}
