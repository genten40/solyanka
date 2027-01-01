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
 *  Кап: только технический — mechanics.C01_maxBlocks, performance.maxQueueBlocks
 *  и performance.maxShapeBlocks (по закону «ровно множитель»), не более
 *  blocksPerTick блоков за тик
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
        // Предел — только технический: потолок механики, очередь и форма.
        int limit = Math.min(Math.min(maxBlocks, queueCap), BlockOps.shapeLimit());

        Direction direction = facing(player);
        int want = mineCount(m, limit);
        List<BlockPos> targets = shapeFor(pos, direction, want);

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
     * Сколько блоков выкопать за одно действие (1.7.0, закон «ровно множитель»).
     *
     * <p>Обычное действие — 1 блок, значит 100× копает 100 блоков,
     * 10000× — 10 000. Ограничение только техническое
     * ({@code mechanics.C01_maxBlocks} и {@code performance.maxQueueBlocks}),
     * потому что 10 000 блоков — это уже почти 200 чанков правок.
     */
    public static int mineCount(double m, int limit) {
        int cap = Math.max(1, limit);
        return (int) Math.max(1, Math.min(Math.round(m), cap));
    }

    /**
     * Радиус сферы, в которой помещается ровно {@code volume} блоков:
     * объём сферы 4/3πr³, значит r = ∛(3V/4π). Потолок — {@code mechanics.C01_sphereRadius}.
     */
    public static int volumeRadius(int volume) {
        int maxRadius = Math.max(1, com.solyanka.config.ConfigManager.get()
                .getInt("mechanics.C01_sphereRadius"));
        int r = (int) Math.ceil(Math.cbrt(3.0 * Math.max(1, volume) / (4.0 * Math.PI)));
        return Math.min(maxRadius, Math.max(1, r));
    }

    /** Радиус сферы для множителя (для selftest и документов). */
    public static int sphereRadius(double m) {
        int maxBlocks = Math.max(1, com.solyanka.config.ConfigManager.get()
                .getInt("mechanics.C01_maxBlocks"));
        return volumeRadius(mineCount(m, maxBlocks));
    }

    /**
     * Форма копки: до 27 блоков — тоннель 3×3 по взгляду (это читается как
     * «копнул глубже»), дальше — сфера нужного объёма, обрезанная до точного
     * количества, чтобы «сколько X — столько блоков» выполнялось буквально.
     */
    private static List<BlockPos> shapeFor(BlockPos pos, Direction direction, int want) {
        if (want <= 27) {
            int steps = Math.max(1, (want + 8) / 9);
            return BlockOps.tunnel3x3(pos.offset(direction), direction, steps);
        }
        List<BlockPos> sphere = BlockOps.sphere(pos, volumeRadius(want));
        if (sphere.size() <= want) {
            return sphere;
        }
        return new java.util.ArrayList<>(sphere.subList(0, want));
    }

    /** Направление взгляда игрока, приведённое к оси. */
    private static Direction facing(ServerPlayerEntity player) {
        Vec3d look = player.getRotationVec(1.0f);
        Direction direction = Direction.getFacing(look.x, look.y, look.z);
        return direction == null ? Direction.NORTH : direction;
    }
}
