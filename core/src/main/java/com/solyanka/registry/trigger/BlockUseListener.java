package com.solyanka.registry.trigger;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;

/**
 * Триггер «игрок использует предмет по блоку» (C-05, C-30, C-31).
 * Вызывается из события Fabric {@code UseBlockCallback}.
 */
public interface BlockUseListener {

    /**
     * @return результат взаимодействия: PASS — продолжить ванильную логику,
     *         SUCCESS/FAIL — перехватить
     */
    ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                            BlockHitResult hit, double m);

    /** Касается ли механики предмет в руке (иначе бросок не делается). */
    default boolean acceptsItem(ItemStack stack) {
        return true;
    }
}
