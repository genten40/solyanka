package com.solyanka.core;

import com.solyanka.mixin.AbstractFurnaceBlockEntityAccessor;
import com.solyanka.mixin.BrewingStandBlockEntityAccessor;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BrewingStandBlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * C-15 «Печка и варочная стойка»: ускоритель прогресса.
 *
 * Регистрирует «буст» для конкретного блока: в течение заданного числа тиков
 * прогресс плавки/варки продвигается в {@code factor} раз быстрее ванильного.
 * Работает только для загруженных блоков (никакой принудительной загрузки
 * чанков), список чистится автоматически.
 */
public final class FurnaceAccelerator {

    /** Активный буст. */
    private static final class Boost {
        private final BlockPos pos;
        private int remaining;
        private final int factor;

        private Boost(BlockPos pos, int factor, int remaining) {
            this.pos = pos;
            this.factor = factor;
            this.remaining = remaining;
        }
    }

    private static final List<Boost> BOOSTS = new ArrayList<>();

    private FurnaceAccelerator() {
    }

    /** Включить ускорение блока. Повторный вызов складывает длительность. */
    public static void boost(ServerWorld world, BlockPos pos, int factor, int ticks) {
        BlockPos immutable = pos.toImmutable();
        if (!world.isChunkLoaded(immutable.getX() >> 4, immutable.getZ() >> 4)) {
            return;
        }
        BOOSTS.add(new Boost(immutable, Math.max(1, factor), Math.max(1, ticks)));
    }

    /**
     * Замедлить плавку/варку (неудача C-15): прогресс откатывается назад.
     * Раньше при m &lt; 1 печка просто работала как обычно.
     */
    public static void slow(ServerWorld world, BlockPos pos, int strength, int ticks) {
        BlockPos immutable = pos.toImmutable();
        if (!world.isChunkLoaded(immutable.getX() >> 4, immutable.getZ() >> 4)) {
            return;
        }
        // factor = 0 → delta = -1: прогресс уходит на тик назад.
        BOOSTS.add(new Boost(immutable, -Math.max(0, strength), Math.max(1, ticks)));
    }

    /** Вызывается раз в серверный тик для каждого мира. */
    public static void tick(ServerWorld world) {
        if (BOOSTS.isEmpty()) {
            return;
        }
        Iterator<Boost> iterator = BOOSTS.iterator();
        while (iterator.hasNext()) {
            Boost boost = iterator.next();
            if (!world.isChunkLoaded(boost.pos.getX() >> 4, boost.pos.getZ() >> 4)) {
                continue;
            }
            if (world.getBlockEntity(boost.pos) == null && !isBrewingStand(world, boost.pos)) {
                iterator.remove();
                continue;
            }
            apply(world, boost);
            if (--boost.remaining <= 0) {
                iterator.remove();
            }
        }
    }

    private static boolean isBrewingStand(ServerWorld world, BlockPos pos) {
        BlockEntity blockEntity = world.getBlockEntity(pos);
        return blockEntity instanceof BrewingStandBlockEntity;
    }

    private static void apply(ServerWorld world, Boost boost) {
        BlockEntity blockEntity = world.getBlockEntity(boost.pos);
        int delta = boost.factor - 1;
        if (blockEntity instanceof AbstractFurnaceBlockEntity furnace) {
            AbstractFurnaceBlockEntityAccessor accessor = (AbstractFurnaceBlockEntityAccessor) furnace;
            int cookTime = accessor.solyanka$getCookTime();
            if (cookTime > 0) {
                accessor.solyanka$setCookTime(Math.max(0, cookTime + delta));
                furnace.markDirty();
            }
            return;
        }
        if (blockEntity instanceof BrewingStandBlockEntity stand) {
            BrewingStandBlockEntityAccessor accessor = (BrewingStandBlockEntityAccessor) stand;
            int brewTime = accessor.solyanka$getBrewTime();
            if (brewTime > 0) {
                accessor.solyanka$setBrewTime(Math.max(1, brewTime - delta));
                stand.markDirty();
            }
        }
    }

    /** Очистка (остановка сервера). */
    public static void reset() {
        BOOSTS.clear();
    }

    /** Сколько блоков ускоряется прямо сейчас (для /solyanka stats). */
    public static int activeBoosts() {
        return BOOSTS.size();
    }
}
