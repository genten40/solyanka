package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ExplosionListener;
import net.minecraft.server.network.ServerPlayerEntity;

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
        return (float) Math.min(m, cap);
    }
}
