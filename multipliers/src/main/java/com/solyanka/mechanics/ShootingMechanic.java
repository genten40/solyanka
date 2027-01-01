package com.solyanka.mechanics;

import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;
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
            // СВОЙ провал выстрела по ступеням — чтобы 0.5x и 0.001x не были
            // одним и тем же:
            //   мелочь   — стрела просто уходит слабее;
            //   ощутимо  — прицел сбит, стрела летит в сторону;
            //   тяжело   — стрела уходит в самого стрелка;
            //   катастрофа — в стрелка полным уроном кармы (без брони — смерть).
            com.solyanka.core.Mishap.Tier tier = Mishap.tier(m);
            net.minecraft.util.math.Vec3d dir = player.getRotationVec(1.0f);
            if (tier == Mishap.Tier.SOFT) {
                arrow.setDamage(arrow.getDamage() * m);
                return;
            }
            double base = Math.max(1.0, cfgDouble("mechanics.C18_selfDamageBase"));
            if (tier == Mishap.Tier.MEDIUM) {
                // Сбитый прицел: чем глубже провал, тем сильнее уводит вбок.
                double angle = 0.25 + 0.5 * Karma.severity(m);
                net.minecraft.util.math.Vec3d side = new net.minecraft.util.math.Vec3d(
                        -dir.z, dir.y * 0.3, dir.x).normalize().multiply(angle);
                net.minecraft.util.math.Vec3d messy = dir.multiply(1.6).add(side);
                arrow.setVelocity(messy);
                arrow.velocityModified = true;
                arrow.setDamage(arrow.getDamage() * m);
                Mishap.sound(player, net.minecraft.sound.SoundEvents.ITEM_CROSSBOW_SHOOT, 0.8f, 0.6f);
                return;
            }
            float selfDamage = Karma.damage(m, base);
            arrow.setDamage(selfDamage > 0.5f ? selfDamage : arrow.getDamage() * m);
            net.minecraft.util.math.Vec3d back = dir.multiply(-1.6);
            // Снимаем «свой» статус — иначе игра не даст стреле попасть в стрелка.
            arrow.setOwner(null);
            arrow.setVelocity(back);
            arrow.velocityModified = true;
            arrow.setPos(player.getX() - back.x * 0.5, player.getY() + player.getStandingEyeHeight() - 0.2,
                    player.getZ() - back.z * 0.5);
            Mishap.sound(player, net.minecraft.sound.SoundEvents.ENTITY_ARROW_SHOOT, 1.0f, 0.5f);
            if (tier == Mishap.Tier.CATASTROPHE) {
                // Катастрофа: тетива рвёт пальцы — рука ослабла.
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.WEAKNESS, m, 120, 1);
            }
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
