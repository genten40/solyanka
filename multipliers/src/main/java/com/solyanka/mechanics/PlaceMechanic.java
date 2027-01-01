package com.solyanka.mechanics;

import com.solyanka.core.BlockOps;
import com.solyanka.core.ItemHelper;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.BlockUseListener;
import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-05 «Постановка блока».
 *
 *  m &gt; 1: из блоков в инвентаре достраивается линия/стена/куб до
 *         N = clamp(round(m), 1, C05_maxBlocks) блоков; предметы реально
 *         расходуются (в креативе — не расходуются).
 *  m &lt; 1: блок не ставится с шансом (1 − m).
 *
 * Постройка выполняется в следующем тике, чтобы не менять мир внутри
 * ванильного обработчика использования предмета.
 */
public final class PlaceMechanic extends AbstractMechanic implements BlockUseListener {

    public PlaceMechanic() {
        super("C-05", "C05_block_place");
    }

    @Override
    public boolean acceptsItem(net.minecraft.item.ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof net.minecraft.item.BlockItem;
    }

    @Override
    public ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                                   BlockHitResult hit, double m) {
        if (m == 1.0 || !(stack.getItem() instanceof BlockItem blockItem)) {
            return ActionResult.PASS;
        }
        if (m < 1.0) {
            if (world.random.nextDouble() < 1.0 - m) {
                // СВОЙ провал постройки: руки дрогнули, и блок встал не туда,
                // куда целились (соседняя клетка).
                BlockPos target = hit.getBlockPos().offset(hit.getSide());
                // Ступень задаёт, насколько «дрогнула» рука: мелочь ставит
                // блок вплотную, тяжёлый провал — куда попало рядом.
                int spread = com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD) ? 2 : 1;
                BlockPos crooked = target.add(world.random.nextInt(spread * 2 + 1) - spread, 0,
                        world.random.nextInt(spread * 2 + 1) - spread);
                if (!crooked.equals(target) && world.getBlockState(crooked).isAir()
                        && BlockOps.canModify(world, player, crooked)) {
                    world.setBlockState(crooked, blockItem.getBlock().getDefaultState(), 3);
                    if (!player.getAbilities().creativeMode) {
                        ItemHelper.consume(player, blockItem, 1);
                    }
                    Mishap.sound(player, net.minecraft.sound.SoundEvents.BLOCK_STONE_PLACE, 0.6f, 0.7f);
                    if (com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD)) {
                        // Блок в руке не имеет прочности — изнашивать нечего.
                        // Вместо «мёртвого» износа при тяжёлом провале из стака
                        // выпадает и разбивается ещё один блок.
                        if (!player.getAbilities().creativeMode) {
                            ItemHelper.consume(player, blockItem, 1);
                        }
                        Mishap.sound(player, net.minecraft.sound.SoundEvents.BLOCK_STONE_BREAK, 0.7f, 1.2f);
                    }
                }
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        }
        int maxBlocks = Math.max(1, cfgInt("mechanics.C05_maxBlocks"));
        int available = player.getAbilities().creativeMode
                ? maxBlocks
                : ItemHelper.count(player, blockItem) - 1;
        if (available < 1) {
            return ActionResult.PASS;
        }
        int total = (int) Math.min(Math.min(com.solyanka.core.Power.curveInt(m, 27, 216, 512, 1000, 1),
                maxBlocks), available);
        if (total < 1) {
            return ActionResult.PASS;
        }
        BlockPos origin = hit.getBlockPos().offset(hit.getSide());
        Direction side = hit.getSide();
        TickQueue.submit(() -> RollContext.runInternal(
                () -> build(world, player, origin, side, blockItem, total)));
        return ActionResult.PASS;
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
        BlockState state = blockItem.getBlock().getDefaultState();
        int extent = (int) Math.max(1, Math.min(16, Math.round(Math.cbrt(total))));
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
        for (BlockPos pos : targets) {
            if (!BlockOps.canModify(world, player, pos) || !world.getBlockState(pos).isAir()) {
                continue;
            }
            if (!player.getAbilities().creativeMode && ItemHelper.consume(player, blockItem, 1) <= 0) {
                break;
            }
            BlockOps.placeBlock(world, player, pos, state);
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
