package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-16 «Рыбалка»: улов умножается на m (кап 1024).
 * Применение выполняется в {@code FishingBobberEntityMixin}.
 */
public final class FishingMechanic extends AbstractMechanic implements DropListener {

    public FishingMechanic() {
        super("C-16", "C16_fishing");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.FISHING;
    }

    @Override
    public double scaleDrop(ServerPlayerEntity player, Source source, double m) {
        if (source != Source.FISHING || m == 1.0) {
            return 1.0;
        }
        if (m < 1.0) {
            // СВОЙ провал рыбалки: крючок вцепился в берег — удочка трещит,
            // а игрока тянет вперёд.
            Mishap.wearMainHand(player, m, 2.0);
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.stumble(player, 0.2 + 0.06 * Karma.severity(m));
            }
        }
        return Math.min(m, com.solyanka.core.LootScale.MAX_ITEMS);
    }
}
