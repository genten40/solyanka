package com.solyanka.mechanics;

import com.solyanka.core.MultiplierCore;
import com.solyanka.registry.AbstractMechanic;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-10 «Размножение животных».
 *
 * Логика применения живёт в {@code AnimalEntityMixin} (после ванильного
 * {@code breed} спавнятся дополнительные детёныши), а этот класс даёт
 * механике ID, ключ конфигурации и runtime-переключатель.
 *
 * Родится clamp(floor(m), 1, {@code mechanics.C10_maxBabies}) детёнышей.
 */
public final class BreedingMechanic extends AbstractMechanic {

    public BreedingMechanic() {
        super("C-10", "C10_animal_breed");
    }

    /** Дополнительные детёныши для игрока (0 — если механика выключена или m ≤ 1). */
    public static int extraBabies(ServerPlayerEntity player, int maxBabies) {
        double m = MultiplierCore.roll(player, "C-10");
        if (m < 1.0) {
            // СВОЙ провал размножения: животные испугались и лягнули того,
            // кто их свёл.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                net.minecraft.entity.passive.AnimalEntity animal =
                        Mishap.nearest(player, net.minecraft.entity.passive.AnimalEntity.class, 5.0);
                if (animal != null) {
                    Mishap.bite(player, animal, m, 1.2);
                } else {
                    Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.SLOWNESS, m, 40, 0);
                }
            } else {
                Mishap.particles(player, net.minecraft.particle.ParticleTypes.SMOKE, 6);
            }
            return 0;
        }
        if (m == 1.0) {
            return 0;
        }
        return (int) Math.max(0, Math.min(Math.floor(m), Math.max(1, maxBabies)) - 1);
    }
}
