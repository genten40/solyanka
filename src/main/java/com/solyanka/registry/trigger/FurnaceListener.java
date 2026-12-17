package com.solyanka.registry.trigger;

import net.minecraft.inventory.Inventory;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок забрал предмет из печи или варочной стойки» (C-15).
 */
public interface FurnaceListener {

    /** Игрок забрал результат плавки; {@code furnace} — инвентарь блока. */
    void onFurnaceTake(ServerPlayerEntity player, Inventory furnace, double m);

    /** Игрок забрал зелье из варочной стойки; {@code stand} — инвентарь блока. */
    void onBrewingTake(ServerPlayerEntity player, Inventory stand, double m);
}
