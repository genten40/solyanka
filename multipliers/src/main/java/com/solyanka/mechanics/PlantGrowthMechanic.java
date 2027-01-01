package com.solyanka.mechanics;

import com.solyanka.core.GrowthHelper;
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
 * C-09 «Рост растений».
 *
 * При использовании костной муки с множителем m &gt; 1 добавляется
 * clamp(m, 1, C09_maxStages) стадий роста растениям в радиусе
 * clamp(m, 1, C09_maxRadius) блоков.
 *
 * Ванильное действие костной муки сохраняется (механика не отменяет
 * использование предмета), дополнительные стадии применяются в следующем тике.
 */
public final class PlantGrowthMechanic extends AbstractMechanic implements BlockUseListener {

    public PlantGrowthMechanic() {
        super("C-09", "C09_plant_growth");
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
            // Неудача: мука сгорает впустую — роста нет, предмет потрачен.
            if (!penaltiesOn() || player.getRandom().nextDouble() >= 1.0 - m) {
                return ActionResult.PASS;
            }
            if (!player.getAbilities().creativeMode) {
                stack.decrement(1);
            }
            world.playSound(null, hit.getBlockPos(),
                    net.minecraft.sound.SoundEvents.BLOCK_FIRE_EXTINGUISH,
                    net.minecraft.sound.SoundCategory.PLAYERS, 0.7f, 0.8f);
            // СВОЙ провал роста: мука сгорела в дыму — растение не выросло.
            Mishap.particles(player, net.minecraft.particle.ParticleTypes.LARGE_SMOKE, 8);
            Mishap.dust(player);
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                // Пыльца пошла в лицо — тошнит (у C-30 в глаза, здесь дышать нечем).
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.NAUSEA, m, 80, 0);
            }
            return ActionResult.SUCCESS;
        }
        if (m == 1.0) {
            return ActionResult.PASS;
        }
        int maxStages = Math.max(1, cfgInt("mechanics.C09_maxStages"));
        int maxRadius = Math.max(1, cfgInt("mechanics.C09_maxRadius"));
        int maxBlocks = Math.max(1, cfgInt("mechanics.C09_maxBlocks"));
        // Раньше было round(m) с потолком: на 100× и 10000× одинаково.
        int stages = Math.min(maxStages, com.solyanka.core.Power.curveInt(m, 4, 10, 14, 16, 1));
        int radius = Math.min(maxRadius, com.solyanka.core.Power.curveInt(m, 4, 9, 13, 16, 1));
        BlockPos center = hit.getBlockPos();
        com.solyanka.core.TickQueue.submit(() -> com.solyanka.core.RollContext.runInternal(
                () -> GrowthHelper.growArea(world, center, radius, stages, world.random, maxBlocks)));
        return ActionResult.PASS;
    }
}
