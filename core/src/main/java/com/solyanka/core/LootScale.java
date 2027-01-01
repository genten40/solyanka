package com.solyanka.core;

import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;

import java.util.List;

/**
 * Масштабирование дропа (механики C-02, C-08, C-16, C-29).
 *
 * Идея: множитель записывается в ThreadLocal-контекст на время выполнения одного
 * синхронного действия игрока (ломание блока, смерть моба, стрижка овцы…), а
 * миксины {@code Block.dropStack} и {@code Entity.dropStack} читают его и выдают
 * увеличенное (или уменьшенное) количество предметов. Это позволяет не
 * переписывать ванильные таблицы лута и оставаться совместимым с другими модами.
 *
 * Кап количества — 1024 предмета на один исходный стак (ТЗ C-02 / C-08).
 * Предметы агрегируются в стаки по {@link ItemStack#getMaxCount()}.
 */
public final class LootScale {

    /** Максимальное количество предметов на один исходный стак. */
    public static final int MAX_ITEMS = 16384;

    private static final ThreadLocal<double[]> STACK = ThreadLocal.withInitial(() -> new double[]{1.0d});

    private LootScale() {
    }

    /** Текущий множитель дропа (1.0 — ванильное поведение). */
    public static double current() {
        double[] stack = STACK.get();
        return stack[stack.length - 1];
    }

    /** Установить множитель до конца текущего действия. */
    public static void push(double multiplier) {
        double[] old = STACK.get();
        double[] next = new double[old.length + 1];
        System.arraycopy(old, 0, next, 0, old.length);
        next[old.length] = sanitize(multiplier);
        STACK.set(next);
    }

    /** Снять последний множитель. */
    public static void pop() {
        double[] old = STACK.get();
        if (old.length <= 1) {
            return;
        }
        double[] next = new double[old.length - 1];
        System.arraycopy(old, 0, next, 0, next.length);
        STACK.set(next);
    }

    /** Выполнить действие с заданным множителем дропа. */
    public static void runWith(double multiplier, Runnable action) {
        push(multiplier);
        try {
            action.run();
        } finally {
            pop();
        }
    }

    /** Сброс контекста (старт тика/остановка сервера). */
    public static void reset() {
        STACK.set(new double[]{1.0d});
    }

    private static double sanitize(double m) {
        if (Double.isNaN(m) || m < 0.0) {
            return 1.0;
        }
        // 0.0 — особое значение: «дроп подавлен» (C-01 при m < 1).
        return Math.min(m, 10000.0);
    }

    // ------------------------------------------------------------------
    // Помощники выдачи предметов
    // ------------------------------------------------------------------

    /**
     * Выдать на позиции блока увеличенное количество предметов, агрегируя их
     * в стаки. Количество ограничено {@link #MAX_ITEMS}.
     */
    public static void dropScaled(ServerWorld world, BlockPos pos, ItemStack template, double multiplier) {
        if (world == null || template == null || template.isEmpty()) {
            return;
        }
        if (!world.getGameRules().getBoolean(GameRules.DO_TILE_DROPS)) {
            return;
        }
        int total = scaledCount(template.getCount(), multiplier, world.random);
        if (total <= 0) {
            return;
        }
        spawnAggregated(world, Vec3d.ofCenter(pos), template, total, 0.25);
    }

    /** То же, но для сущности (дроп с мобов, рыбалка, стрижка). */
    public static void dropScaled(ServerWorld world, Vec3d pos, ItemStack template, double multiplier, double spread) {
        if (world == null || template == null || template.isEmpty()) {
            return;
        }
        int total = scaledCount(template.getCount(), multiplier, world.random);
        if (total <= 0) {
            return;
        }
        spawnAggregated(world, pos, template, total, spread);
    }

    /**
     * Итоговое количество предметов с учётом множителя и капа.
     * Дробная часть разыгрывается вероятностно — так m = 0.5 даёт примерно
     * половину предметов даже при базовом количестве 1.
     */
    public static int scaledCount(int baseCount, double multiplier, Random random) {
        if (baseCount <= 0) {
            return 0;
        }
        if (multiplier == 1.0) {
            return baseCount;
        }
        double scaled = baseCount * multiplier;
        if (scaled <= 0.0) {
            return 0;
        }
        int whole = (int) Math.floor(scaled);
        double fraction = scaled - whole;
        if (fraction > 0.0 && random.nextDouble() < fraction) {
            whole++;
        }
        return Math.min(whole, MAX_ITEMS);
    }

    /** Детерминированный вариант (без розыгрыша дробной части) — для команд/тестов. */
    public static int scaledCountExact(int baseCount, double multiplier) {
        if (baseCount <= 0) {
            return 0;
        }
        double scaled = baseCount * multiplier;
        if (scaled <= 0.0) {
            return 0;
        }
        return (int) Math.min(Math.max(Math.round(scaled), 1), MAX_ITEMS);
    }

    /**
     * Дробный дроп: при m < 1 предмет выпадает с вероятностью m.
     * Используется в C-01/C-02 («шанс выпадения дропа равен m»).
     */
    public static boolean rollDropChance(Random random, double multiplier) {
        if (multiplier >= 1.0) {
            return true;
        }
        return random.nextDouble() < Math.max(0.0, multiplier);
    }

    /** Разложить total предметов на несколько стаков и выбросить их в мир. */
    public static void spawnAggregated(ServerWorld world, Vec3d pos, ItemStack template, int total, double spread) {
        int remaining = total;
        int guard = 0;
        while (remaining > 0 && guard++ < 4096) {
            ItemStack copy = template.copy();
            int chunk = Math.min(remaining, Math.max(1, copy.getMaxCount()));
            copy.setCount(chunk);
            remaining -= chunk;
            ItemEntity entity = new ItemEntity(world,
                    pos.x + (world.random.nextDouble() - 0.5) * spread,
                    pos.y + (world.random.nextDouble() - 0.5) * spread * 0.5 + 0.1,
                    pos.z + (world.random.nextDouble() - 0.5) * spread,
                    copy);
            entity.setToDefaultPickupDelay();
            world.spawnEntity(entity);
        }
    }

    /**
     * Безопасная выдача дропа: только загруженные чанки
     * (ТЗ, раздел «Производительность и безопасность»).
     */
    public static void dropIfLoaded(ServerWorld world, BlockPos pos, List<ItemStack> stacks, double multiplier) {
        if (!BlockOps.isPosLoaded(world, pos)) {
            return;
        }
        for (ItemStack stack : stacks) {
            dropScaled(world, pos, stack, multiplier);
        }
    }

    /** Источник дропа — используется фильтрами механик. */
    public enum Source {
        BLOCK,
        MOB,
        FISHING,
        SHEARING,
        OTHER
    }
}
