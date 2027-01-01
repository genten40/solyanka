package com.solyanka.mechanics;

import com.solyanka.enchant.EnchantLimits;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.EnchantingListener;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import com.solyanka.core.Karma;

/**
 * C-24 «Зачарование в столе»: уровень полученной чары умножается на m
 * (ограничен глобальным капом {@link EnchantLimits#maxLevel()} — 255 в safe-режиме).
 */
public final class EnchantingMechanic extends AbstractMechanic implements EnchantingListener {

    public EnchantingMechanic() {
        super("C-24", "C24_enchanting");
    }

    @Override
    public List<EnchantmentLevelEntry> modifyOffers(ServerPlayerEntity player, List<EnchantmentLevelEntry> entries,
                                                    double m) {
        if (entries == null || entries.isEmpty() || m == 1.0) {
            return entries;
        }
        if (m < 1.0 && !penaltiesOn()) {
            return entries;
        }
        if (m < 1.0) {
            // Искры из стола зачарований бьют по рукам.
            Karma.hurt(player, m, 0.8);
        }
        int cap = EnchantLimits.maxLevel();
        List<EnchantmentLevelEntry> result = new ArrayList<>(entries.size());
        for (EnchantmentLevelEntry entry : entries) {
            int level = (int) Math.min(Math.round(entry.level * m), cap);
            result.add(new EnchantmentLevelEntry(entry.enchantment, Math.max(1, level)));
        }
        return result;
    }
}
