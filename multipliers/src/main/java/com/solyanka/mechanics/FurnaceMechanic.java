package com.solyanka.mechanics;

import com.solyanka.core.FurnaceAccelerator;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.FurnaceListener;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-15 «Печка и варочная стойка».
 *
 * При заборе результата процесс ускоряется: {@link FurnaceAccelerator}
 * «подкручивает» прогресс плавки/варки в этом блоке на несколько секунд.
 * Ускорение — ровно множитель (закон 1.7.x): 100× плавит в 100 раз быстрее,
 * 10000× — в 10 000 раз, но не дольше {@code mechanics.C15_maxAccelerationTicks}
 * и не больше {@code mechanics.C15_maxFactor} за раз.
 */
public final class FurnaceMechanic extends AbstractMechanic implements FurnaceListener {

    public FurnaceMechanic() {
        super("C-15", "C15_furnace");
    }

    @Override
    public void onFurnaceTake(ServerPlayerEntity player, Inventory furnace, double m) {
        accelerate(player, furnace, m);
    }

    @Override
    public void onBrewingTake(ServerPlayerEntity player, Inventory stand, double m) {
        accelerate(player, stand, m);
    }

    /**
     * Во сколько раз быстрее плавит печь: ровно round(m), не больше
     * {@code mechanics.C15_maxFactor}. Раньше потолок 4096 съедал 10 000×.
     */
    public static int factorFor(double m) {
        int cap = Math.max(1, com.solyanka.config.ConfigManager.get()
                .getInt("mechanics.C15_maxFactor"));
        return (int) Math.min(Math.max(1, Math.round(m)), cap);
    }

    private void accelerate(ServerPlayerEntity player, Inventory inventory, double m) {
        if (m == 1.0) {
            return;
        }
        if (!(inventory instanceof BlockEntity blockEntity)) {
            return;
        }
        if (!(blockEntity.getWorld() instanceof ServerWorld world)) {
            return;
        }
        BlockPos pos = blockEntity.getPos();
        int ticks = Math.max(20, Math.min(1200, cfgInt("mechanics.C15_maxAccelerationTicks")));
        if (m < 1.0) {
            // Неудача: печь «остывает» — прогресс откатывается.
            if (penaltiesOn()) {
                FurnaceAccelerator.slow(world, pos, 1, ticks);
                // СВОЙ провал печи: перекалил — предмет в топке сгорел (средняя
                // ступень), а на тяжёлой ещё и обжёг руки о дверцу.
                if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                    for (int slot = 0; slot <= 2; slot++) {
                        net.minecraft.item.ItemStack stack = inventory.getStack(slot);
                        if (!stack.isEmpty()) {
                            stack.decrement(1);
                            inventory.markDirty();
                            break;
                        }
                    }
                }
                if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                    Mishap.damage(player, m, 1.2, world.getDamageSources().hotFloor());
                }
            }
            return;
        }
        FurnaceAccelerator.boost(world, pos, factorFor(m), ticks);
    }
}
