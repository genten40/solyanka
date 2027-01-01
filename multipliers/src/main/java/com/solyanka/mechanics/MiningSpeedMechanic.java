package com.solyanka.mechanics;

import com.solyanka.config.ConfigManager;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.MiningListener;
import net.minecraft.block.BlockState;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-12 «Скорость добычи»: при m &gt; 1 игрок получает временный баф Haste,
 * при m &lt; 1 — короткий Mining Fatigue (неудача).
 *
 * Уровень бафа растёт логарифмически (до 5), длительность —
 * {@code mechanics.C12_boostTicks}.
 */
public final class MiningSpeedMechanic extends AbstractMechanic implements MiningListener {

    public MiningSpeedMechanic() {
        super("C-12", "C12_mining_speed");
    }

    @Override
    public boolean onBlockBreak(ServerPlayerEntity player, ServerWorld world, BlockPos pos, BlockState state, double m) {
        if (m == 1.0) {
            return true;
        }
        int ticks = Math.max(20, cfgInt("mechanics.C12_boostTicks"));
        if (m > 1.0) {
            int amplifier = (int) Math.min(Math.max(0, Math.floor(Math.log10(m) * 2.0)), 5);
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, ticks, amplifier,
                    false, false, true));
        } else if (ConfigManager.get().getBool("mechanics.C12_mining_speed")) {
            // Ступень усталости растёт вместе со ступенью провала, а не по
            // случайному порогу 0.5.
            int amplifier = switch (com.solyanka.core.Mishap.tier(m)) {
                case CATASTROPHE -> 2;
                case HARD -> 1;
                default -> 0;
            };
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, ticks / 2, amplifier,
                    false, false, true));
            // СВОЙ провал скорости: от усталости сбивается замах —
            // инструмент бьёт мимо и быстро тупится.
            Mishap.wearMainHand(player, m, 1.5);
        }
        return true;
    }
}
