package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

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
            // СВОЙ провал стрижки: ножницы затупились о шерсть, а овца боднула.
            Mishap.wearMainHand(player, m, 3.0);
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                net.minecraft.entity.passive.SheepEntity sheep =
                        Mishap.nearest(player, net.minecraft.entity.passive.SheepEntity.class, 4.0);
                if (sheep != null) {
                    Mishap.bite(player, sheep, m, 1.0);
                }
            }
        }
        return Math.min(m, com.solyanka.core.LootScale.MAX_ITEMS);
    }
}
