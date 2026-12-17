package com.solyanka.registry.trigger;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Триггер «игрок использует предмет» без цели-блока (C-23 эндер-перл/хорус).
 * Вызывается из события Fabric {@code UseItemCallback}.
 */
public interface ItemUseListener {

    ActionResult onUseItem(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack, double m);
}
