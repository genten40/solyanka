package com.solyanka.mechanics;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.BlockOps;
import com.solyanka.core.DropSuppression;
import com.solyanka.core.LootScale;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.MiningListener;
import net.minecraft.block.BlockState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.List;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-01 «Копание блока».
 *
 *  m &gt; 1: ломается тоннель 3×3 по направлению взгляда длиной
 *         N = clamp(round(m), 1, 4096) блоков; при m ≥ 500 — сфера
 *         радиусом до 10 блоков.
 *  m &lt; 1: блок ломается, но шанс дропа равен m; при m ≤ 0.05 блок не ломается.
 *  Кап: не более 4096 блоков за событие и не более blocksPerTick блоков за тик
 *  (массовые операции идут через TickQueue, ТЗ раздел 8).
 */
public final class MiningMechanic extends AbstractMechanic implements MiningListener {

    public MiningMechanic() {
        super("C-01", "C01_mining");
    }

    @Override
    public boolean onBlockBreak(ServerPlayerEntity player, ServerWorld world, BlockPos pos, BlockState state, double m) {
        if (m == 1.0) {
            return true;
        }
        double minToBreak = cfgDouble("mechanics.C01_minMultiplierToBreak");
        if (m <= minToBreak) {
            // СВОЙ провал копания: блок устоял, а кирка высекла искру и
            // затупилась. Инструмент — главный ресурс шахтёра, его и теряем.
            Mishap.wearMainHand(player, m, 2.0);
            Mishap.sound(player, net.minecraft.sound.SoundEvents.BLOCK_ANVIL_LAND, 0.35f, 0.6f);
            if (Mishap.atLeast(m, Mishap.Tier.CATASTROPHE)) {
                // Катастрофа: кирка разлетается в хлам.
                Mishap.breakMainHand(player);
            }
            return false;
        }
        if (m < 1.0) {
            if (!LootScale.rollDropChance(world.random, m)) {
                DropSuppression.suppress();
                // Крошка съедает кромку, а пыль летит в глаза.
                Mishap.wearMainHand(player, m, 1.0);
                Mishap.dust(player);
                if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                    Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.BLINDNESS, m, 40, 0);
                }
            }
            return true;
        }

        int maxBlocks = Math.max(1, cfgInt("mechanics.C01_maxBlocks"));
        int queueCap = Math.max(1, ConfigManager.get().getInt("performance.maxQueueBlocks"));
        int limit = Math.min(Math.min(maxBlocks, queueCap), 4096);

        Direction direction = facing(player);
        List<BlockPos> targets;
        int sphereThreshold = Math.max(2, cfgInt("mechanics.C01_sphereThreshold"));
        if (m >= sphereThreshold) {
            targets = BlockOps.sphere(pos, sphereRadius(m));
        } else {
            int steps = (int) Math.min(Math.max(1, Math.round(m) / 9 + 1), limit / 9 + 1);
            targets = BlockOps.tunnel3x3(pos.offset(direction), direction, steps);
        }

        int queued = 0;
        for (BlockPos target : targets) {
            if (queued >= limit) {
                break;
            }
            if (target.equals(pos)) {
                continue;
            }
            queued++;
            final BlockPos blockPos = target.toImmutable();
            TickQueue.submit(() -> RollContext.runInternal(() -> BlockOps.breakBlock(world, player, blockPos, true)));
        }
        return true;
    }

    /**
     * Радиус сферы копки по общей кривой: 10× → 5, 100× → 10, 1000× → 13,
     * 10000× → 16 (потолок {@code mechanics.C01_sphereRadius}). Объём растёт
     * как куб радиуса: 524 → 4189 → 9203 → 17157 блоков.
     *
     * <p>Прежний максимум был {@code 3·log10(m)} с потолком 10, то есть
     * 10000× давал радиус 10 — теперь столько же даёт 100×, как и просил
     * игрок, а выше радиус ещё растёт (12 и 14).
     */
    public static int sphereRadius(double m) {
        int maxRadius = Math.max(1, com.solyanka.config.ConfigManager.get()
                .getInt("mechanics.C01_sphereRadius"));
        return Math.min(maxRadius, com.solyanka.core.Power.curveInt(m, 5, 10, 13, 16, 1));
    }

    /** Направление взгляда игрока, приведённое к оси. */
    private static Direction facing(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0f);
        Direction direction = Direction.getFacing(look.x, look.y, look.z);
        return direction == null ? Direction.NORTH : direction;
    }
}
