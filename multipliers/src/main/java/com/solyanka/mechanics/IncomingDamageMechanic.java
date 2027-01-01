package com.solyanka.mechanics;

import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.IncomingDamageListener;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * C-34 «Входящий урон (обратная полярность)».
 *
 * m &gt; 1 — неудача: урон по игроку увеличивается (кап
 * {@code mechanics.C34_incomingCap}).
 * m &lt; 1 — повезло: урон уменьшается пропорционально m.
 *
 * Урон не может стать отрицательным; отражение и броня считаются ванильно.
 */
public final class IncomingDamageMechanic extends AbstractMechanic implements IncomingDamageListener {

    public IncomingDamageMechanic() {
        super("C-34", "C34_incoming_damage");
    }

    @Override
    public float modifyIncomingDamage(ServerPlayerEntity player, DamageSource source, float amount, double m) {
        if (m == 1.0 || amount <= 0.0f) {
            return amount;
        }
        int cap = Math.max(1, cfgInt("mechanics.C34_incomingCap"));
        // Обратная полярность: удача защищает, неудача бьёт больнее.
        // Раньше было наоборот (m > 1 увеличивал получаемый урон) — исправлено в 1.2.9.
        double factor;
        if (m > 1.0) {
            factor = Math.max(1.0 / m, 0.05);
        } else {
            if (!penaltiesOn()) {
                return amount;
            }
            // СВОЙ провал входящего урона: обратная полярность — удар по
            // игроку проходит глубже. Ступени, а не «сразу вдвое»:
            // 0.5x — почти незаметно, 0.001x — в разы больнее.
            double maxIncrease = Math.max(1.0, cfgDouble("mechanics.C34_maxIncrease"));
            com.solyanka.core.Mishap.Tier tier = com.solyanka.core.Mishap.tier(m);
            factor = switch (tier) {
                case SOFT -> 1.25;
                case MEDIUM -> 1.6;
                case HARD -> Math.min(maxIncrease, 2.5);
                default -> maxIncrease;
            };
            if (com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD)) {
                // Удар прошёл глубже — искры из глаз.
                com.solyanka.core.Mishap.particles(player,
                        net.minecraft.particle.ParticleTypes.CRIT, 6);
            }
        }
        return (float) Math.min(Math.max(amount * factor, 0.0), cap);
    }
}
