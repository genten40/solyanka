package com.solyanka.core;

import net.minecraft.block.Fertilizable;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import net.minecraft.util.math.random.Random;

/**
 * Общая логика «ускоренного роста» для C-09 (стадии роста) и C-30 (радиус
 * костной муки): применяет {@link Fertilizable#grow} к растениям в области.
 *
 * Всегда работает только в загруженных чанках и с жёстким лимитом блоков,
 * чтобы «иксы» не превращались в лаг.
 */
public final class GrowthHelper {

    private GrowthHelper() {
    }

    /**
     * Вырастить растения вокруг центра.
     *
     * @param radius     радиус поиска (блоков)
     * @param stages     сколько стадий добавить каждому растению
     * @param maxBlocks  максимум обработанных растений за вызов
     * @return количество растений, которые действительно выросли
     */
    public static int growArea(ServerWorld world, BlockPos center, int radius, int stages,
                               Random random, int maxBlocks) {
        if (radius <= 0 || stages <= 0) {
            return 0;
        }
        int grown = 0;
        int processed = 0;
        int r = Math.min(radius, BlockOps.maxShapeRadius());
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    if (processed >= maxBlocks) {
                        return grown;
                    }
                    if (dx * dx + dz * dz > r * r) {
                        continue;
                    }
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!BlockOps.isPosLoaded(world, cursor)) {
                        continue;
                    }
                    BlockState state = world.getBlockState(cursor);
                    if (!(state.getBlock() instanceof Fertilizable fertilizable)) {
                        continue;
                    }
                    if (!fertilizable.canGrow(world, world.random, cursor, state)) {
                        continue;
                    }
                    processed++;
                    BlockPos pos = cursor.toImmutable();
                    for (int stage = 0; stage < stages; stage++) {
                        BlockState current = world.getBlockState(pos);
                        if (!(current.getBlock() instanceof Fertilizable f)
                                || !f.canGrow(world, world.random, pos, current)) {
                            break;
                        }
                        f.grow(world, world.random, pos, current);
                        grown++;
                    }
                    // Партиклы роста — как у костной муки.
                    world.syncWorldEvent(1505, pos, 0);
                }
            }
        }
        return grown;
    }
}
