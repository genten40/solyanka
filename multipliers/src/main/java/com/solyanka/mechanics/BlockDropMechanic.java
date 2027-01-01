package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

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
            // Добыча пропала — и расплата: неудача не бывает «пустой».
            Karma.hurt(player, m, 0.7);
        }
        return Math.min(m, cap);
    }
}
