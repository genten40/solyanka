package com.solyanka.mechanics;

import com.solyanka.core.GrowthHelper;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.BlockUseListener;
import net.minecraft.item.BoneMealItem;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-30 «Костная мука»: радиус действия увеличивается с множителем
 * (до {@code mechanics.C30_maxRadius} блоков, кап 32 по ТЗ).
 *
 * C-09 отвечает за число стадий роста, C-30 — за площадь; обе механики
 * срабатывают на использование костной муки и не конфликтуют.
 */
public final class BoneMealMechanic extends AbstractMechanic implements BlockUseListener {

    public BoneMealMechanic() {
        super("C-30", "C30_bonemeal");
    }

    @Override
    public boolean acceptsItem(net.minecraft.item.ItemStack stack) {
        return stack != null && stack.isOf(net.minecraft.item.Items.BONE_MEAL);
    }

    @Override
    public ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack,
                                   BlockHitResult hit, double m) {
        if (!(stack.getItem() instanceof BoneMealItem)) {
            return ActionResult.PASS;
        }
        if (m < 1.0) {
            if (penaltiesOn()) {
                // СВОЙ провал костной муки: пыль улетела впустую, роста нет.
                Mishap.dust(player);
                Mishap.particles(player, net.minecraft.particle.ParticleTypes.LARGE_SMOKE, 5);
                if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                    // Мука попала в глаза — на тяжёлой ступени не видно ничего.
                    Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.BLINDNESS, m, 60, 0);
                }
            }
            return ActionResult.PASS;
        }
        if (m == 1.0) {
            return ActionResult.PASS;
        }
        int maxRadius = Math.min(64, Math.max(1, cfgInt("mechanics.C30_maxRadius")));
        // 10× → 6, 100× → 14, 1000× → 26, 10000× → 40 (потолок из конфига).
        int radius = Math.min(maxRadius,
                com.solyanka.core.Power.curveInt(m, 6, 14, 26, 40, 1));
        int maxBlocks = Math.max(1, cfgInt("mechanics.C09_maxBlocks"));
        if (radius <= 1) {
            return ActionResult.PASS;
        }
        BlockPos center = hit.getBlockPos();
        TickQueue.submit(() -> RollContext.runInternal(
                () -> GrowthHelper.growArea(world, center, radius, 1, world.random, maxBlocks)));
        return ActionResult.PASS;
    }
}
