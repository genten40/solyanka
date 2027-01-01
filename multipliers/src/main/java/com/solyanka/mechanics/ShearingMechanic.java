package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

/**
 * C-29 «Стрижка овец»: количество шерсти умножается на m (кап 1024).
 * Применение выполняется в {@code SheepEntityMixin}.
 */
public final class ShearingMechanic extends AbstractMechanic implements DropListener {

    public ShearingMechanic() {
        super("C-29", "C29_shearing");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.SHEARING;
    }

    @Override
    public double scaleDrop(ServerPlayerEntity player, Source source, double m) {
        if (source != Source.SHEARING || m == 1.0) {
            return 1.0;
        }
        if (m < 1.0) {
            // Добыча пропала — и расплата: неудача не бывает «пустой».
            Karma.hurt(player, m, 2.5);
        }
        return Math.min(m, 1024.0);
    }
}
