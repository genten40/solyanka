package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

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
        if (source != Source.ANVIL || result.isEmpty() || m == 1.0) {
            return;
        }
        if (!result.isDamageable()) {
            return;
        }
        if (m < 1.0) {
            // Неудача: наковальня «перестаралась» — вещь треснула ещё сильнее.
            if (!penaltiesOn() || player.getRandom().nextDouble() >= 1.0 - m) {
                return;
            }
            int maxDamage = Math.max(1, result.getMaxDamage());
            int damage = result.getDamage();
            int extra = Math.max(1, Math.round((maxDamage - damage) * 0.15f));
            result.setDamage(Math.min(maxDamage - 1, damage + extra));
            // СВОЙ провал наковальни: работа пошла в брак — вещь треснула,
            // а опыт за удар сгорел.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.loseExperience(player, m, 2.0);
            }
            Mishap.sound(player, net.minecraft.sound.SoundEvents.BLOCK_ANVIL_LAND, 0.9f, 0.5f);
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                // Звон в ушах после неудачного удара по наковальне.
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.NAUSEA, m, 100, 0);
            }
            return;
        }
        if (result.getDamage() <= 0) {
            return;
        }
        int damage = result.getDamage();
        double factor = Math.min(m, MAX_FACTOR);
        result.setDamage((int) Math.max(0, Math.floor(damage / factor)));
    }
}
