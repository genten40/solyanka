package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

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
                // СВОЙ провал торговли: житель обиделся и захлопнул окно.
                Mishap.particles(player, net.minecraft.particle.ParticleTypes.ANGRY_VILLAGER, 6);
                Mishap.sound(player, net.minecraft.sound.SoundEvents.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                    // Житель не просто отказал — он ещё и вытолкал.
                    Mishap.stumble(player, 0.15 + 0.05 * Karma.severity(m));
                }
            }
            return;
        }
        int cap = Math.max(1, cfgInt("mechanics.C22_cap"));
        long count = Math.round(result.getCount() * m);
        // Один стак не больше getMaxCount(): излишки уходят в инвентарь стаками,
        // иначе «10 000×» превращалось в «сколько влезло в один стак».
        com.solyanka.core.Overflow.apply(player, result, count, cap);
    }
}
