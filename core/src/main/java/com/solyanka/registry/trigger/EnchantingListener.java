package com.solyanka.registry.trigger;

import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.List;

/**
 * Триггер «стол зачарований сформировал предложение» (C-24).
 */
public interface EnchantingListener {

    /** @return изменённый список уровней чар */
    List<EnchantmentLevelEntry> modifyOffers(ServerPlayerEntity player, List<EnchantmentLevelEntry> entries, double m);
}
