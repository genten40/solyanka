package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-02 «Дроп с блока»: количество предметов умножается на m (кап 1024,
 * агрегация в стаки выполняется в {@code LootScale}).
 */
public final class BlockDropMechanic extends AbstractMechanic implements DropListener {

    public BlockDropMechanic() {
        super("C-02", "C02_block_drop");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.BLOCK;
    }

    @Override
    public double scaleDrop(ServerPlayerEntity player, Source source, double m) {
        if (source != Source.BLOCK || m == 1.0) {
            return 1.0;
        }
        int cap = Math.max(1, cfgInt("mechanics.C02_dropCap"));
        if (m < 1.0) {
            // СВОЙ провал добычи: всё рассыпалось в пыль — и пыль летит в лицо.
            Mishap.dust(player);
            // Слепота — только тяжёлая ступень: мелочь не должна ослеплять.
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.BLINDNESS, m, 30, 0);
            }
        }
        return Math.min(m, cap);
    }
}
