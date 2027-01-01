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
 * C-31 «Вёдра»: при m &gt; 1 вместо одного источника воды/лавы появляется
 * ровно round(m) источников ({@code mechanics.C31_maxSources}) — закон «ровно
 * множитель», как у копки и постройки.
 *
 * <p>До 1.7.1 механизм был сломан дважды: потолок 16 не давал выйти за 16
 * источников, а область поиска — сфера радиусом 1 — это всего 7 свободных
 * позиций. То есть на 10 000× игрок получал 7 блоков. Теперь область — сфера
 * объёма m (радиус ∛(3m/4π), как у копки), а сами установки идут через
 * {@link TickQueue} по одной за тик-бюджет, чтобы 10 000 источников не
 * превращались в фриз сервера.
 *
 * <p>Работает только в загруженных чанках, уважает приват/spawn protection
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
        int count = sourceCount(m);
        if (count <= 1) {
            return ActionResult.PASS;
        }
        BlockPos center = hit.getBlockPos().offset(hit.getSide());
        spread(world, player, center, water, count);
        return ActionResult.PASS;
    }

    /**
     * Сколько источников даёт множитель {@code m}: ровно round(m), но не больше
     * {@code mechanics.C31_maxSources} и потолка формы. Обычное ведро — 1 источник,
     * значит 100× → 100, 10000× → 10 000.
     */
    public static int sourceCount(double m) {
        int max = Math.max(1, com.solyanka.config.ConfigManager.get()
                .getInt("mechanics.C31_maxSources"));
        int limit = Math.min(max, BlockOps.shapeLimit());
        return (int) Math.min(Math.max(1, Math.round(m)), limit);
    }

    /**
     * Разбросать {@code count} источников в сфере, в которую они влезают.
     *
     * <p>Каждый источник ставится отдельной задачей очереди: 256 блоков за тик
     * по умолчанию, поэтому 10 000 источников — это ~39 тиков, а не фриз.
     * Позиция перепроверяется в момент установки: пока очередь идёт, игрок или
     * вода могли занять место.
     */
    static int spread(ServerWorld world, ServerPlayerEntity player, BlockPos center,
                      boolean water, int count) {
        int radius = (int) Math.ceil(Math.cbrt(3.0 * count / (4.0 * Math.PI)));
        List<BlockPos> candidates = BlockOps.sphere(center, Math.max(1, radius));
        int queued = 0;
        for (BlockPos pos : candidates) {
            if (queued >= count) {
                break;
            }
            if (!world.getBlockState(pos).isAir() || !BlockOps.canModify(world, player, pos)) {
                continue;
            }
            queued++;
            final BlockPos target = pos.toImmutable();
            TickQueue.submit(() -> RollContext.runInternal(() -> {
                if (!world.getBlockState(target).isAir() || !BlockOps.canModify(world, player, target)) {
                    return;
                }
                world.setBlockState(target, (water ? Blocks.WATER : Blocks.LAVA).getDefaultState(), 3);
            }));
        }
        return queued;
    }
}
