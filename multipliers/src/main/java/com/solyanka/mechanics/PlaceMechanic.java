package com.solyanka.mechanics;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.BlockOps;
import com.solyanka.core.ItemHelper;
import com.solyanka.core.MultiplierRoll;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.BlockUseListener;
import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * C-05 «Постановка блока».
 *
 * <p>Правило простое и буквальное: <b>сколько множитель — столько блоков</b>.
 *
 * <ul>
 *   <li>{@code m > 1} — ставится ровно {@code round(m)} блоков: 12× — дюжина,
 *       100× — сотня (стена 10×10), 10000× — десять тысяч. Блоки берутся из
 *       инвентаря (в креативе — нет); если их меньше, встанет сколько есть.</li>
 *   <li>{@code m < 1} — блок не ставится вообще, а из инвентаря уходит
 *       {@code round(1/m)} блоков того же типа: 0.5× — два блока, 0.05× —
 *       двадцать, 0.001× — тысяча (сколько есть). Это обратная сторона того
 *       же правила: множитель — это количество, просто отрицательное.</li>
 * </ul>
 *
 * <p>Постройка выполняется порциями по {@code performance.blocksPerTick}
 * блоков за тик, чтобы десять тысяч блоков не подвесили сервер.
 */
public final class PlaceMechanic extends AbstractMechanic implements BlockUseListener {

    /** Предел «отбора» на один провал: защита от деления на очень малое m. */
    private static final int MAX_STEAL = 4096;

    /** Предел куба постройки (32³ = 32768 позиций) — защита от бесконечного перебора. */
    private static final int MAX_EXTENT = 40;

    public PlaceMechanic() {
        super("C-05", "C05_block_place");
    }

    /** Сколько блоков поставить: ровно round(m), но не больше потолка. */
    public static int placeCount(double m, int maxBlocks) {
        if (!(m > 1.0)) {
            return 0;
        }
        int cap = Math.max(1, maxBlocks);
        return (int) Math.max(1, Math.min(Math.round(m), cap));
    }

    /** Сколько блоков уйдёт из инвентаря при провале: round(1/m). */
    public static int stealCount(double m) {
        if (!(m < 1.0)) {
            return 0;
        }
        double raw = 1.0 / Math.max(m, 1e-6);
        return (int) Math.max(1, Math.min(MAX_STEAL, Math.round(raw)));
    }

    @Override
    public boolean acceptsItem(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof BlockItem;
    }

    @Override
    public ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                                   BlockHitResult hit, double m) {
        if (m == 1.0 || !(stack.getItem() instanceof BlockItem blockItem)) {
            return ActionResult.PASS;
        }
        if (m < 1.0) {
            return failedPlacement(player, blockItem, m);
        }
        int maxBlocks = Math.max(1, cfgInt("mechanics.C05_maxBlocks"));
        int available = player.getAbilities().creativeMode
                ? maxBlocks
                : ItemHelper.count(player, blockItem) - 1;
        int total = Math.min(placeCount(m, maxBlocks), available);
        if (total < 1) {
            return ActionResult.PASS;
        }
        BlockPos origin = hit.getBlockPos().offset(hit.getSide());
        Direction side = hit.getSide();
        int limit = total;
        TickQueue.submit(() -> RollContext.runInternal(
                () -> build(world, player, origin, side, blockItem, limit)));
        return ActionResult.PASS;
    }

    /**
     * Провал постройки: блок не встаёт, а блоки того же типа уходят из
     * инвентаря. Количество — обратное множителю.
     */
    private ActionResult failedPlacement(ServerPlayerEntity player, BlockItem blockItem, double m) {
        // СВОЙ провал постройки: блок не встаёт, и блоки того же типа уходят
        // из инвентаря — обратное тому, что делает удача.
        int want = stealCount(m);
        boolean creative = player.getAbilities().creativeMode;
        int taken = creative ? 0 : ItemHelper.consume(player, blockItem, want);
        // Ступень решает, вернут ли блоки: до «тяжело» они просто выпадают под
        // ноги, с «тяжело» и глубже — пропадают.
        boolean lost = com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD);
        if (taken > 0 && !lost) {
            player.dropItem(new ItemStack(blockItem, taken), false);
        }
        com.solyanka.core.Mishap.sound(player,
                net.minecraft.sound.SoundEvents.BLOCK_STONE_PLACE, 0.5f, 0.6f);
        if (taken > 0) {
            com.solyanka.core.Mishap.sound(player,
                    net.minecraft.sound.SoundEvents.ENTITY_ITEM_PICKUP, 0.4f, 0.7f);
        }
        String key = taken == 0 ? "solyanka.place.no_block"
                : lost ? "solyanka.place.steal" : "solyanka.place.dropped";
        player.sendMessage(Text.translatable(key,
                        MultiplierRoll.format(m), String.valueOf(taken))
                .formatted(Formatting.RED), true);
        // Ванильная постановка отменяется: при m < 1 блок не встаёт.
        return ActionResult.SUCCESS;
    }

    /**
     * Достраивает куб/стену от только что установленного блока.
     * Сторона роста зависит от грани, по которой кликнули: по вертикали
     * получается «столб», по горизонтали — стена.
     */
    private void build(ServerWorld world, ServerPlayerEntity player, BlockPos origin, Direction side,
                       BlockItem blockItem, int total) {
        BlockState existing = world.getBlockState(origin);
        if (existing.getBlock() != blockItem.getBlock()) {
            // Ванильная установка не состоялась (приват, чужой регион, отмена) — ничего не строим.
            return;
        }
        int extent = (int) Math.max(1, Math.min(MAX_EXTENT, Math.ceil(Math.cbrt(Math.max(1, total)))));
        List<BlockPos> targets = new ArrayList<>(total);
        Direction.Axis normal = side.getAxis();
        Direction.Axis axisA;
        Direction.Axis axisB;
        if (normal == Direction.Axis.Y) {
            axisA = Direction.Axis.X;
            axisB = Direction.Axis.Z;
        } else if (normal == Direction.Axis.X) {
            axisA = Direction.Axis.Y;
            axisB = Direction.Axis.Z;
        } else {
            axisA = Direction.Axis.X;
            axisB = Direction.Axis.Y;
        }
        outer:
        for (int d = 0; d < extent; d++) {
            for (int i = 0; i < extent; i++) {
                for (int j = 0; j < extent; j++) {
                    targets.add(offset(origin, normal, axisA, axisB, d, i, j));
                    if (targets.size() >= total) {
                        break outer;
                    }
                }
            }
        }
        placeBatch(world, player, blockItem, new ArrayDeque<>(targets));
    }

    /**
     * Кладёт порцию блоков и, если осталось, ставит себя в очередь снова:
     * так десять тысяч блоков растягиваются на несколько секунд, а не на один тик.
     */
    private void placeBatch(ServerWorld world, ServerPlayerEntity player, BlockItem blockItem,
                            Deque<BlockPos> pending) {
        int perTick = Math.max(16, ConfigManager.get().getInt("performance.blocksPerTick"));
        BlockState state = blockItem.getBlock().getDefaultState();
        boolean creative = player.getAbilities().creativeMode;
        int placed = 0;
        while (placed < perTick && !pending.isEmpty()) {
            BlockPos pos = pending.pollFirst();
            if (pos == null) {
                break;
            }
            if (!BlockOps.canModify(world, player, pos) || !world.getBlockState(pos).isAir()) {
                continue;
            }
            if (!creative && ItemHelper.consume(player, blockItem, 1) <= 0) {
                break;
            }
            if (BlockOps.placeBlock(world, player, pos, state)) {
                placed++;
            }
        }
        if (!pending.isEmpty() && (creative || ItemHelper.count(player, blockItem) > 0)) {
            TickQueue.submit(() -> RollContext.runInternal(
                    () -> placeBatch(world, player, blockItem, pending)));
        }
    }

    /** Смещение по трём осям: d — вдоль нормали, i/j — в плоскости грани. */
    private static BlockPos offset(BlockPos origin, Direction.Axis normal, Direction.Axis axisA,
                                   Direction.Axis axisB, int d, int i, int j) {
        return origin.add(component(normal, d)).add(component(axisA, i)).add(component(axisB, j));
    }

    private static BlockPos component(Direction.Axis axis, int value) {
        return switch (axis) {
            case X -> new BlockPos(value, 0, 0);
            case Y -> new BlockPos(0, value, 0);
            case Z -> new BlockPos(0, 0, value);
        };
    }
}
