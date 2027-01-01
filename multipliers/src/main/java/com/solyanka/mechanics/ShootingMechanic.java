package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShootingListener;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-18 «Стрельба из лука/арбалета ванильными стрелами» — мод «Иксы».
 *
 *  - урон снаряда умножается на выпавший множитель
 *    (кап {@code mechanics.C18_maxDamage}, по умолчанию 1 000 000 —
 *    чтобы 1000× и 10000× давали заметно разный урон);
 *  - количество стрел в пучке и его свойства (автонаводка, взрывы) —
 *    в {@code ArrowEntitySpawnMixin} и {@link com.solyanka.multipliers.ArrowBundle}:
 *    clamp(round(8·log10(m)), 2, {@code mechanics.C18_maxArrows}).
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
        double cap = cfgDouble("mechanics.C18_maxDamage");
        if (cap <= 0.0) {
            cap = 4096.0;
        }
        double damage = arrow.getDamage();
        arrow.setDamage(Math.min(Math.max(damage * m, 0.0), cap));
        // Пучок: все стрелы равноправны, «размазывания» урона нет.
    }
}
