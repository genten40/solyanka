package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ExplosionListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

/**
 * C-19 «Взрывы (TNT/крипер)».
 *
 * Сила взрыва, вызванного игроком, умножается на m; итоговый радиус
 * ограничивается {@code mechanics.C19_maxRadius} (32 блока) в
 * {@code ExplosionMixin}. Взрывы мобов множитель не получают.
 */
public final class ExplosionMechanic extends AbstractMechanic implements ExplosionListener {

    public ExplosionMechanic() {
        super("C-19", "C19_explosions");
    }

    @Override
    public float modifyExplosionPower(ServerPlayerEntity player, double m) {
        int cap = Math.min(32, Math.max(1, cfgInt("mechanics.C19_maxRadius")));
        if (m > 1.0) {
            return (float) Math.min(m, cap);
        }
        if (!penaltiesOn()) {
            return 1.0f;
        }
        // Неудача: взрыв «пшикает» в лицо — сила падает, но не ниже C19_minPower.
        // Самого игрока накрывает кармическим уроном: 0.01x — это не «слабо
        // бахнуло», это «бахнуло по тебе».
        Karma.hurt(player, m, 4.0);
        double minPower = Math.max(0.01, cfgDouble("mechanics.C19_minPower"));
        return (float) Math.max(minPower, m);
    }
}
