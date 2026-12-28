package com.solyanka.registry.trigger;

import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

/**
 * Триггер «игрок взаимодействует с сущностью» (C-32 приручение).
 * Вызывается из события Fabric {@code UseEntityCallback}.
 */
public interface EntityUseListener {

    ActionResult onUseEntity(ServerPlayerEntity player, Entity target, Hand hand, double m);

    /** Касается ли механики предмет в руке (иначе бросок не делается). */
    default boolean acceptsItem(net.minecraft.item.ItemStack stack) {
        return true;
    }
}
