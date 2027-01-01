package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.DropListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-08 «Лут с мобов»: количество выпадающих предметов умножается на m
 * (кап 1024, агрегация в стаки выполняется в {@code LootScale}).
 */
public final class MobLootMechanic extends AbstractMechanic implements DropListener {

    public MobLootMechanic() {
        super("C-08", "C08_mob_loot");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.MOB;
    }

    @Override
    public double scaleDrop(ServerPlayerEntity player, Source source, double m) {
        if (source != Source.MOB || m == 1.0) {
            return 1.0;
        }
        if (m < 1.0) {
            // СВОЙ провал лута: моб умер с проклятием — лута нет, а слабость
            // осталась на игроке (души уходят вверх).
            Mishap.particles(player, net.minecraft.particle.ParticleTypes.SOUL, 10);
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.WEAKNESS, m, 100, 0);
            }
        }
        return Math.min(m, com.solyanka.core.LootScale.MAX_ITEMS);
    }
}
