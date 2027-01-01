package com.solyanka.mechanics;

import com.solyanka.core.BlockOps;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.BlockUseListener;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-31 «Вёдра»: при m &gt; 1 рядом с точкой использования создаётся несколько
 * источников воды/лавы (до {@code mechanics.C31_maxSources}), в пределах
 * одного блока от места клика.
 *
 * Работает только в загруженных чанках, уважает приват/spawn protection
 * (через {@link BlockOps#canModify}).
 */
public final class BucketMechanic extends AbstractMechanic implements BlockUseListener {

    public BucketMechanic() {
        super("C-31", "C31_buckets");
    }

    @Override
    public boolean acceptsItem(net.minecraft.item.ItemStack stack) {
        return stack != null && stack.getItem() instanceof net.minecraft.item.BucketItem;
    }

    @Override
    public ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                                   BlockHitResult hit, double m) {
        boolean water = stack.isOf(Items.WATER_BUCKET);
        boolean lava = stack.isOf(Items.LAVA_BUCKET);
        if (!water && !lava) {
            return ActionResult.PASS;
        }
        if (m < 1.0) {
            // Неудача: ведро опрокинулось впустую — жидкость пропала.
            if (!penaltiesOn() || player.getRandom().nextDouble() >= 1.0 - m) {
                return ActionResult.PASS;
            }
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
                player.getInventory().offerOrDrop(new ItemStack(Items.BUCKET));
            }
            world.playSound(null, hit.getBlockPos(),
                    net.minecraft.sound.SoundEvents.ITEM_BUCKET_EMPTY,
                    net.minecraft.sound.SoundCategory.PLAYERS, 0.6f, 0.7f);
            // СВОЙ провал ведра: содержимое вылилось на самого игрока.
            if (lava) {
                Mishap.damage(player, m, 4.0, world.getDamageSources().lava());
                if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                    Mishap.setOnFire(player, m);
                }
            } else {
                Mishap.damage(player, m, 1.0, world.getDamageSources().drown());
            }
            return ActionResult.FAIL;
        }
        if (m == 1.0) {
            return ActionResult.PASS;
        }
        int max = Math.max(1, cfgInt("mechanics.C31_maxSources"));
        int count = (int) Math.min(Math.max(1, Math.round(Math.log10(Math.max(m, 1.0)) * 6.0)) + 1, max);
        if (count <= 1) {
            return ActionResult.PASS;
        }
        BlockPos center = hit.getBlockPos().offset(hit.getSide());
        TickQueue.submit(() -> RollContext.runInternal(() -> spread(world, player, center, water, count)));
        return ActionResult.PASS;
    }

    private static void spread(ServerWorld world, ServerPlayerEntity player, BlockPos center,
                               boolean water, int count) {
        List<BlockPos> candidates = BlockOps.sphere(center, 1);
        int placed = 0;
        for (BlockPos pos : candidates) {
            if (placed >= count) {
                break;
            }
            if (!world.getBlockState(pos).isAir() || !BlockOps.canModify(world, player, pos)) {
                continue;
            }
            world.setBlockState(pos, (water ? Blocks.WATER : Blocks.LAVA).getDefaultState(), 3);
            placed++;
        }
    }
}
