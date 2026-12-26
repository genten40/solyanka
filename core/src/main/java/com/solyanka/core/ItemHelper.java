package com.solyanka.core;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Вспомогательные операции с инвентарём игрока (расход предметов при
 * постройке линий/стен в C-05, доп. источники в C-31).
 */
public final class ItemHelper {

    private ItemHelper() {
    }

    /** Сколько предметов данного типа есть у игрока. */
    public static int count(ServerPlayerEntity player, Item item) {
        PlayerInventory inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && stack.isOf(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Списать до amount предметов данного типа.
     *
     * @return сколько реально удалось списать
     */
    public static int consume(ServerPlayerEntity player, Item item, int amount) {
        if (player.getAbilities().creativeMode) {
            return amount;
        }
        PlayerInventory inventory = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inventory.size() && remaining > 0; i++) {
            ItemStack stack = inventory.getStack(i);
            if (stack.isEmpty() || !stack.isOf(item)) {
                continue;
            }
            int taken = Math.min(stack.getCount(), remaining);
            stack.decrement(taken);
            remaining -= taken;
            if (stack.isEmpty()) {
                inventory.setStack(i, ItemStack.EMPTY);
            }
        }
        return amount - remaining;
    }
}
