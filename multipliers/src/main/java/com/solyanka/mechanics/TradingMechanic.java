package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

/**
 * C-22 «Торговля».
 *
 * При m &gt; 1 игрок получает дополнительные товары (результат сделки
 * умножается, кап {@code mechanics.C22_cap}).
 * При m &lt; 1 сделка не приносит товар (та же логика, что у дропа:
 * шанс получить предмет равен m) — «скидка» реализуется на стороне
 * механики C-22 не как изменение цен, чтобы не ломать NBT сделок жителей.
 */
public final class TradingMechanic extends AbstractMechanic implements TransferListener {

    public TradingMechanic() {
        super("C-22", "C22_trading");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.TRADE;
    }

    @Override
    public void onTakeResult(ServerPlayerEntity player, Source source, ItemStack result, double m) {
        if (source != Source.TRADE || m == 1.0 || result.isEmpty()) {
            return;
        }
        if (m < 1.0) {
            if (player.getRandom().nextDouble() >= m) {
                result.setCount(0);
                // Житель не отдал товар — и двинул локтем.
                Karma.hurt(player, m, 0.8);
            }
            return;
        }
        int cap = Math.max(1, cfgInt("mechanics.C22_cap"));
        long count = Math.round(result.getCount() * m);
        result.setCount((int) Math.min(Math.max(count, 1L), Math.min(cap, result.getMaxCount() * 64L)));
    }
}
