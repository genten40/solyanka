package com.solyanka.mechanics;

import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.AttackListener;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import com.solyanka.core.Karma;

/**
 * C-03 «Удар по мобу».
 *
 *  m &gt; 1: урон умножается на m (кап 1024).
 *  m &lt; 1: моб получает m×урона, а (1−m)×урон возвращается игроку
 *         (отражение, тип урона остаётся ванильным — {@code generic}).
 *
 * Отражение выполняется в следующем тике, чтобы не вызывать вложенную
 * обработку урона внутри ванильного {@code PlayerEntity#attack}.
 */
public final class CombatMechanic extends AbstractMechanic implements AttackListener {

    public CombatMechanic() {
        super("C-03", "C03_melee_damage");
    }

    @Override
    public float modifyAttackDamage(ServerPlayerEntity player, LivingEntity target, float damage, double m) {
        if (m == 1.0 || damage <= 0.0f) {
            return damage;
        }
        int cap = Math.max(1, cfgInt("mechanics.C03_damageCap"));
        if (m > 1.0) {
            return (float) Math.min(damage * m, cap);
        }
        // Отражение — только со средней ступени: мелкий провал это просто
        // «удар слабее» (damage * m ниже), без ответки. Иначе 0.5x наказывал
        // дважды за одно действие.
        if (!com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.MEDIUM)) {
            return Math.max(0.0f, (float) (damage * m));
        }
        if (com.solyanka.core.Mishap.atLeast(m, com.solyanka.core.Mishap.Tier.HARD)) {
            // Тяжёлый провал: моб ещё и толкает — с ног сбивает.
            com.solyanka.core.Mishap.stumble(player, 0.2 + 0.05 * Karma.severity(m));
        }
        double reflectFactor = cfgDouble("mechanics.C03_reflectMultiplier");
        // Отражение растёт с глубиной провала: 0.2 — ощутимо,
        // 0.01 — двойной урон от собственного удара, 0.0001 — верная смерть.
        double reflectedFactor = Math.max(1.0 - m, Karma.severity(m));
        float reflected = (float) Math.min(40.0, damage * reflectedFactor * reflectFactor);
        if (reflected > 0.0f && !player.isCreative() && !player.isSpectator()) {
            ServerWorld world = (ServerWorld) player.getWorld();
            TickQueue.submit(() -> RollContext.runInternal(() -> {
                if (player.isAlive()) {
                    // СВОЙ провал удара: моб успевает достать в ответ —
                    // урон засчитывается как его атака (работает броня и щит).
                    player.damage(world.getDamageSources().mobAttack(target), reflected);
                }
            }));
        }
        return Math.max(0.0f, (float) (damage * m));
    }
}
