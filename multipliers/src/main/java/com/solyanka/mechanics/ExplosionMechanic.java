package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ExplosionListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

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
        // СВОЙ провал взрыва: заряд рванул в руках поджигателя — удар и огонь.
        if (player.getWorld() instanceof net.minecraft.server.world.ServerWorld world) {
            Mishap.damage(player, m, 5.0, world.getDamageSources().explosion(player, player));
        }
        if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
            Mishap.setOnFire(player, m);
        }
        double minPower = Math.max(0.01, cfgDouble("mechanics.C19_minPower"));
        return (float) Math.max(minPower, m);
    }
}
