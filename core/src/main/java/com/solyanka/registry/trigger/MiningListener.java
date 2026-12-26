package com.solyanka.registry.trigger;

import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/**
 * Триггер «игрок ломает блок» (C-01, C-12).
 * Вызывается из события Fabric {@code PlayerBlockBreakEvents.BEFORE}.
 */
public interface MiningListener {

    /**
     * @return false — ломание блока нужно отменить (C-01 при m ≤ 0.05)
     */
    boolean onBlockBreak(ServerPlayerEntity player, ServerWorld world, BlockPos pos, BlockState state, double m);
}
