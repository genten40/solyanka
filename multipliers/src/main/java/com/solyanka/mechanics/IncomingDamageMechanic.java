package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.IncomingDamageListener;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;


/**
 * C-34 «Входящий урон (обратная полярность)».
 *
 * m &gt; 1 — удача: урон уменьшается ровно в m раз (без нижнего пола 0.05 —
 * на 10000× удар практически не проходит) и вдобавок даёт
 * <b>жёлтые сердца</b>: +m сердец (2·m HP поглощения), как обычное поглощение
 * удара. 1.7.1: игрок попросил именно жёлтые — видно по полоске, и они не
 * ломают максимум здоровья.
 * m &lt; 1 — неудача: урон по игроку увеличивается по ступеням.
 *
 * Урон не может стать отрицательным; отражение и броня считаются ванильно.
 */
public final class IncomingDamageMechanic extends AbstractMechanic implements IncomingDamageListener {

    public IncomingDamageMechanic() {
        super("C-34", "C34_incoming_damage");
    }

    /**
     * Сколько даёт удачный удар: ровно m сердец, то есть 2·m HP поглощения.
     *
     * <p>Потолка нет по замыслу (0 в конфиге = без предела): на 10000× это
     * 20 000 HP жёлтых сердец. Ограничить можно ключом {@code mechanics.C34_heartsCap}.
     */
    static double heartsBonus(double m) {
        if (!(m > 1.0)) {
            return 0.0;
        }
        double cap = com.solyanka.config.ConfigManager.get().getDouble("mechanics.C34_heartsCap");
        double bonus = 2.0 * m;
        return cap > 0.0 ? Math.min(bonus, cap) : bonus;
    }

    /** Выдать жёлтые сердца (поглощение) на {@code mechanics.C34_heartsSeconds} секунд. */
    private void grantHearts(ServerPlayerEntity player, double m) {
        double bonus = heartsBonus(m);
        if (bonus <= 0.0) {
            return;
        }
        int ticks = Math.max(200, cfgInt("mechanics.C34_heartsSeconds") * 20);
        // Технический предел float: больше 1e7 единиц поглощения в HUD бессмысленно.
        float amount = (float) Math.min(bonus, 1.0e7);
        PlayerState.grantYellowHearts(player, amount, ticks);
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
            // Буквально: удар слабее ровно в m раз.
            factor = 1.0 / m;
            grantHearts(player, m);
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
