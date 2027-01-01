package com.solyanka.core;

import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Безопасные операции с блоками (ТЗ, раздел «Производительность и безопасность»):
 *  - только загруженные чанки, никакой принудительной загрузки;
 *  - уважение spawn protection / приватов через {@link ServerWorld#canPlayerModifyAt};
 *  - запрет ломания неразрушимых блоков (твёрдость &lt; 0);
 *  - уважение gamerule {@code mobGriefing} для действий мобов.
 */
public final class BlockOps {

    /** Дополнительный чёрный список блоков (заполняется из конфига при перезагрузке). */
    private static final Set<Identifier> EXTRA_PROTECTED = ConcurrentHashMap.newKeySet();

    private BlockOps() {
    }

    /** Перечитать чёрный список из конфига (performance.extraProtectedBlocks). */
    public static void reloadProtectedBlocks(String csv) {
        EXTRA_PROTECTED.clear();
        if (csv == null || csv.isBlank()) {
            return;
        }
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Identifier id = Identifier.tryParse(trimmed);
            if (id != null) {
                EXTRA_PROTECTED.add(id);
            }
        }
    }

    // ------------------------------------------------------------------
    // Проверки
    // ------------------------------------------------------------------

    /** Загружен ли чанк, в котором находится позиция. */
    public static boolean isPosLoaded(ServerWorld world, BlockPos pos) {
        return world != null && world.isChunkLoaded(pos);
    }

    /** Разрешено ли игроку менять блок в этой точке (spawn protection, приваты). */
    public static boolean canModify(ServerWorld world, PlayerEntity player, BlockPos pos) {
        if (world == null || pos == null) {
            return false;
        }
        if (!isPosLoaded(world, pos)) {
            return false;
        }
        if (player == null) {
            // Изменения без игрока (взрывы мобов) отдельно проверяют mobGriefing.
            return true;
        }
        return world.canPlayerModifyAt(player, pos);
    }

    /** Можно ли сломать блок: не воздух, не неразрушимый, не в чёрном списке. */
    public static boolean isBreakable(ServerWorld world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        if (state.getHardness(world, pos) < 0.0f) {
            return false;
        }
        return !EXTRA_PROTECTED.contains(Registries.BLOCK.getId(state.getBlock()));
    }

    // ------------------------------------------------------------------
    // Изменение мира
    // ------------------------------------------------------------------

    /**
     * Сломать блок с полным набором проверок.
     *
     * @param drop выдать ли дроп (дроп проходит через {@link LootScale})
     * @return true, если блок был сломан
     */
    public static boolean breakBlock(ServerWorld world, PlayerEntity player, BlockPos pos, boolean drop) {
        if (!canModify(world, player, pos) || !isBreakable(world, pos)) {
            return false;
        }
        return world.breakBlock(pos, drop, player, 512);
    }

    /**
     * Поставить блок, если это возможно. Не расходует предметы — вызывающий код
     * сам решает, как списывать предметы из инвентаря.
     */
    public static boolean placeBlock(ServerWorld world, PlayerEntity player, BlockPos pos, BlockState state) {
        if (world == null || pos == null || state == null) {
            return false;
        }
        if (!canModify(world, player, pos)) {
            return false;
        }
        BlockState current = world.getBlockState(pos);
        if (!current.isAir() && !current.isReplaceable()) {
            return false;
        }
        if (!state.canPlaceAt(world, pos)) {
            return false;
        }
        return world.setBlockState(pos, state, 3);
    }

    /**
     * Поставить блок из предмета (используется C-05 «Постановка блока»).
     * Предмет уже должен быть списан вызывающим кодом.
     */
    public static boolean placeFromItem(ServerWorld world, PlayerEntity player, BlockPos pos, ItemStack stack) {
        ItemPlacementContext ctx = new ItemPlacementContext(player, player.getActiveHand(), stack,
                net.minecraft.util.hit.BlockHitResult.createMissed(
                        net.minecraft.util.math.Vec3d.ofCenter(pos),
                        net.minecraft.util.math.Direction.UP, pos));
        if (!(stack.getItem() instanceof net.minecraft.item.BlockItem blockItem)) {
            return false;
        }
        BlockState state = blockItem.getBlock().getPlacementState(ctx);
        if (state == null) {
            return false;
        }
        return placeBlock(world, player, pos, state);
    }

    /**
     * Уважается ли gamerule mobGriefing (для действий мобов).
     */
    public static boolean mobGriefingAllowed(ServerWorld world) {
        if (world == null) {
            return false;
        }
        if (!com.solyanka.config.ConfigManager.get().getBool("performance.respectMobGriefing")) {
            return true;
        }
        return world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_MOB_GRIEFING);
    }

    /**
     * Сколько позиций разрешено строить за одно действие.
     *
     * <p>Раньше здесь стояло жёсткое 4096: из-за этого «ровно 10 000 блоков»
     * на 10000× молча превращалось в 4096 — потолок съедал закон силы.
     * Теперь предел берётся из {@code performance.maxShapeBlocks} (по умолчанию
     * 32 768) и совпадает с очередью тиков.
     */
    public static int shapeLimit() {
        int configured = com.solyanka.config.ConfigManager.get().getInt("performance.maxShapeBlocks");
        if (configured <= 0) {
            configured = 32768;
        }
        return Math.max(64, Math.min(configured, 65536));
    }

    /** Максимальный радиус сферы (объём 65 536 блоков ≈ радиус 25). */
    public static int maxShapeRadius() {
        int configured = com.solyanka.config.ConfigManager.get().getInt("performance.maxShapeRadius");
        return Math.max(8, Math.min(configured > 0 ? configured : 64, 64));
    }

    /**
     * Построить список позиций линии/плоскости/куба относительно исходной точки.
     * Используется C-01 (тоннель/сфера) и C-05 (линия/стена/куб).
     */
    public static List<BlockPos> line(BlockPos origin, net.minecraft.util.math.Direction direction, int length) {
        List<BlockPos> out = new ArrayList<>(Math.max(0, Math.min(length, shapeLimit())));
        BlockPos.Mutable mutable = origin.mutableCopy();
        for (int i = 0; i < length; i++) {
            out.add(mutable.toImmutable());
            mutable.move(direction);
        }
        return out;
    }

    /** Позиции тоннеля 3×3 по направлению взгляда. */
    public static List<BlockPos> tunnel3x3(BlockPos origin, net.minecraft.util.math.Direction direction, int length) {
        List<BlockPos> out = new ArrayList<>();
        net.minecraft.util.math.Direction.Axis axis = direction.getAxis();
        net.minecraft.util.math.Direction up = net.minecraft.util.math.Direction.UP;
        if (axis == net.minecraft.util.math.Direction.Axis.Y) {
            up = net.minecraft.util.math.Direction.NORTH;
        }
        net.minecraft.util.math.Direction side = direction.getAxis() == net.minecraft.util.math.Direction.Axis.X
                ? net.minecraft.util.math.Direction.NORTH
                : net.minecraft.util.math.Direction.EAST;
        if (axis == net.minecraft.util.math.Direction.Axis.Y) {
            side = net.minecraft.util.math.Direction.EAST;
        }
        BlockPos.Mutable cursor = origin.mutableCopy();
        for (int step = 0; step < length; step++) {
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    out.add(cursor.toImmutable().offset(up, a).offset(side, b));
                    if (out.size() >= shapeLimit()) {
                        return out;
                    }
                }
            }
            cursor.move(direction);
        }
        return out;
    }

    /** Позиции сферы радиусом radius (C-01 при m >= 500). */
    public static List<BlockPos> sphere(BlockPos center, int radius) {
        List<BlockPos> out = new ArrayList<>();
        int r = Math.max(1, Math.min(radius, maxShapeRadius()));
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > r * r) {
                        continue;
                    }
                    out.add(center.add(dx, dy, dz));
                    if (out.size() >= shapeLimit()) {
                        return out;
                    }
                }
            }
        }
        return out;
    }
}
