package com.solyanka.mechanics;

import com.solyanka.core.MultiplierCore;
import com.solyanka.registry.AbstractMechanic;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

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
            // Животные не только не размножились, но и лягнули.
            Karma.hurt(player, m, 1.5);
            return 0;
        }
        if (m == 1.0) {
            return 0;
        }
        return (int) Math.max(0, Math.min(Math.floor(m), Math.max(1, maxBabies)) - 1);
    }
}
