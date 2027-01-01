package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-25 «Ремонт в наковальне»: восстанавливаемая прочность умножается на m.
 *
 * Реализовано как уменьшение остаточного износа результата: при m = 4
 * остаточный износ делится на 4, то есть восстанавливается вчетверо больше
 * прочности, чем в ванили. Кап — 100×, чтобы предмет не становился
 * «вечным» от одного ремонта при экстремальных множителях.
 */
public final class AnvilRepairMechanic extends AbstractMechanic implements TransferListener {

    private static final double MAX_FACTOR = 100.0;

    public AnvilRepairMechanic() {
        super("C-25", "C25_anvil_repair");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.ANVIL;
    }

    @Override
    public void onTakeResult(ServerPlayerEntity player, Source source, ItemStack result, double m) {
        if (source != Source.ANVIL || m <= 1.0 || result.isEmpty()) {
            return;
        }
        if (!result.isDamageable() || result.getDamage() <= 0) {
            return;
        }
        int damage = result.getDamage();
        double factor = Math.min(m, MAX_FACTOR);
        result.setDamage((int) Math.max(0, Math.floor(damage / factor)));
    }
}
