package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-14 «Крафт».
 *
 * Результат крафта умножается на m (кап {@code mechanics.C14_cap}):
 * ингредиенты тратятся один раз — это осознанный «дюп» из ТЗ.
 * По умолчанию механика выключена ({@code mechanics.C14_crafting = false}).
 */
public final class CraftingMechanic extends AbstractMechanic implements TransferListener {

    public CraftingMechanic() {
        super("C-14", "C14_crafting");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.CRAFTING;
    }

    @Override
    public void onTakeResult(ServerPlayerEntity player, Source source, ItemStack result, double m) {
        if (source != Source.CRAFTING || result.isEmpty() || m == 1.0) {
            return;
        }
        if (m < 1.0) {
            // Неудача: результат крафта испорчен (как и в торговле, C-22).
            if (penaltiesOn() && player.getRandom().nextDouble() < 1.0 - m) {
                result.setCount(0);
                // СВОЙ провал крафта: работа испорчена, при глубоком провале
                // в брак уходит ещё один ингредиент.
                Mishap.particles(player, net.minecraft.particle.ParticleTypes.CRIT, 10);
                if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                    Mishap.spoilOne(player,
                            player.getInventory().getStack(player.getRandom().nextInt(36)));
                }
            }
            return;
        }
        int cap = Math.max(1, cfgInt("mechanics.C14_cap"));
        long count = Math.round(result.getCount() * m);
        // Один стак не больше getMaxCount(): излишки уходят в инвентарь стаками,
        // иначе «10 000×» превращалось в «сколько влезло в один стак».
        com.solyanka.core.Overflow.apply(player, result, count, cap);
    }
}
