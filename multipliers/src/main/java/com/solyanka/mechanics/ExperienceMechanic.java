package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.ExperienceListener;
import net.minecraft.server.network.ServerPlayerEntity;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-07 «Опыт».
 *
 * Значение орба умножается на m с капом {@code mechanics.C07_xpCap} (10000).
 * Опыт начисляется напрямую, поэтому «разбивка на несколько орбов» из ТЗ
 * не требуется — игрок получает всю сумму одним начислением.
 * Точило обрабатывается отдельно (C-33).
 */
public final class ExperienceMechanic extends AbstractMechanic implements ExperienceListener {

    public ExperienceMechanic() {
        super("C-07", "C07_experience");
    }

    @Override
    public boolean supports(Source source) {
        return source == Source.ORB;
    }

    @Override
    public int modifyExperience(ServerPlayerEntity player, Source source, int amount, double m) {
        if (source != Source.ORB || m == 1.0 || amount <= 0) {
            return amount;
        }
        if (m < 1.0) {
            // СВОЙ провал опыта: орб рассыпался, и часть накопленного опыта
            // утекает сквозь пальцы (теряются очки, а не здоровье).
            // Мелочь — просто меньше опыта (это и есть множитель).
            // Накопленный опыт сгорает только со средней ступени.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.loseExperience(player, m, 3.0);
            }
            if (Mishap.atLeast(m, Mishap.Tier.CATASTROPHE)) {
                // Катастрофа: вместе с опытом отшибло память — слабость и тьма.
                Mishap.effect(player, net.minecraft.entity.effect.StatusEffects.DARKNESS, m, 100, 0);
            }
        }
        int cap = Math.max(1, cfgInt("mechanics.C07_xpCap"));
        long scaled = Math.round(amount * m);
        return (int) Math.min(Math.max(0L, scaled), cap);
    }
}
