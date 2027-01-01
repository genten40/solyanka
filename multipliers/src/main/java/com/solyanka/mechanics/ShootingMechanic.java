package com.solyanka.mechanics;

import com.solyanka.core.Karma;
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
 *  - при m &lt; 1 стрела разворачивается и летит в самого стрелка
 *    (урон — по закону кармы, см. {@link com.solyanka.core.Karma});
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
        if (m < 1.0) {
            // Неудача: тетива срывается — стрела уходит не вперёд, а в самого
            // стрелка. Урон — «кармический»: 0.01x убивает, 0.5x только ранит.
            double base = Math.max(1.0, cfgDouble("mechanics.C18_selfDamageBase"));
            float selfDamage = Karma.damage(m, base);
            arrow.setDamage(selfDamage > 0.5f ? selfDamage : arrow.getDamage() * m);
            net.minecraft.util.math.Vec3d back = player.getRotationVec(1.0f).multiply(-1.6);
            arrow.setVelocity(back);
            arrow.velocityModified = true;
            arrow.setPos(player.getX() - back.x * 0.5, player.getY() + player.getStandingEyeHeight() - 0.2,
                    player.getZ() - back.z * 0.5);
            // Тетива рассекла руку — немного урона гарантированно.
            Karma.hurtLater(player, m, 1.5);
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
