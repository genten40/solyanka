package com.solyanka.mechanics;

import com.solyanka.core.SolyankaEntityData;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ShootingListener;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-18 «Стрельба из лука/арбалета» + модуль F.
 *
 *  - урон снаряда умножается на m (кап 1024);
 *  - количество стрел в залпе (веер) считается в {@code ArrowEntitySpawnMixin}:
 *    clamp(round(m), 1, {@code mechanics.C18_maxArrows});
 *  - при m ≥ {@code arrows.homingThreshold} стрела самонаводящаяся,
 *    при m ≥ {@code arrows.explosiveThreshold} — взрывная (флаги в данных сущности).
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
        SolyankaEntityData data = (SolyankaEntityData) arrow;
        if (m >= cfgInt("arrows.homingThreshold")) {
            data.solyanka$setBool("homing", true);
        }
        if (m >= cfgInt("arrows.explosiveThreshold")) {
            data.solyanka$setBool("explosive", true);
        }
        if (data.solyanka$getBool("homing") || data.solyanka$getBool("explosive")) {
            data.solyanka$setInt("specialTicks", Math.max(20, cfgInt("arrows.specialLifetimeTicks")));
        }
    }
}
