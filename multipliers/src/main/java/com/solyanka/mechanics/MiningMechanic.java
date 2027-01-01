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
            // Блок не ломается вообще (ТЗ: «При m ≤ 0.05 блок не ломается»),
            // а кирка отскакивает в игрока — неудача не «нейтральна».
            Karma.hurt(player, m, 1.2);
            return false;
        }
        if (m < 1.0) {
            if (!LootScale.rollDropChance(world.random, m)) {
                DropSuppression.suppress();
                // Осколки бьют по незащищённым рукам.
                Karma.hurt(player, m, 0.8);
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
            int maxRadius = Math.max(1, cfgInt("mechanics.C01_sphereRadius"));
            int radius = (int) Math.min(maxRadius, Math.max(1, Math.round(Math.log10(m) * 3.0)));
            targets = BlockOps.sphere(pos, radius);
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

    /** Направление взгляда игрока, приведённое к оси. */
    private static Direction facing(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0f);
        Direction direction = Direction.getFacing(look.x, look.y, look.z);
        return direction == null ? Direction.NORTH : direction;
    }
}
