package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ExperienceListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;

/**
 * C-33 «Точило»: возвращаемый опыт умножается на m (кап 10000).
 *
 * Значение формируется в {@code GrindstoneSlotMixin} через
 * {@link com.solyanka.core.GrindstoneContext}, чтобы опыт попадал игроку
 * как орбы, а не «из воздуха».
 */
public final class GrindstoneMechanic extends AbstractMechanic implements ExperienceListener {

    public GrindstoneMechanic() {
        super("C-33", "C33_grindstone");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.GRINDSTONE;
    }

    @Override
    public int modifyExperience(ServerPlayerEntity player, Source source, int amount, double m) {
        if (source != Source.GRINDSTONE || m == 1.0 || amount <= 0) {
            return amount;
        }
        if (m < 1.0) {
            // Камень точила сорвался с крепления.
            Karma.hurt(player, m, 0.5);
        }
        int cap = Math.max(1, cfgInt("mechanics.C07_xpCap"));
        long scaled = Math.round(amount * m);
        return (int) Math.min(Math.max(0L, scaled), cap);
    }
}
