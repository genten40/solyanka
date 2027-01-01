package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;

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
        return Math.min(m, cap);
    }
}
