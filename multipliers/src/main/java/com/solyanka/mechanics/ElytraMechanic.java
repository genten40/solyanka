package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-26 «Элитры»: ускорение полёта на планере.
 *
 * Раз в секунду выполняется бросок; при m &gt; 1 к текущей скорости
 * добавляется импульс по направлению взгляда. Скорость ограничена
 * {@code mechanics.C26_maxFlightSpeed} (в блоках за тик).
 */
public final class ElytraMechanic extends AbstractMechanic implements PlayerTickListener {

    public ElytraMechanic() {
        super("C-26", "C26_elytra");
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        if (!player.isFallFlying()) {
            return;
        }
        if (!PlayerState.tryCooldown(player, "C26", 60)) {
            return;
        }
        double m = roll(player);
        if (m == 1.0) {
            return;
        }
        if (m < 1.0) {
            // Неудача: крыло «подводит» — скорость полёта падает.
            if (!penaltiesOn()) {
                return;
            }
            // Крыло подвело: скорость падает, а при глубоком провале полёт
            // вообще срывается — дальше только падение и урон.
            if (Mishap.atLeast(m, Mishap.Tier.HARD)) {
                // СВОЙ провал полёта: крыло рвётся — полёт срывается.
                player.stopFallFlying();
                Mishap.wear(player, net.minecraft.entity.EquipmentSlot.CHEST, m, 8.0);
                if (Mishap.atLeast(m, Mishap.Tier.CATASTROPHE)) {
                    // Катастрофа: крыло лопнуло на скорости — падение больное.
                    Mishap.damage(player, m, 2.5, player.getDamageSources().fall());
                }
                return;
            }
            double drag = Math.max(0.5, Math.min(1.0, cfgDouble("mechanics.C26_dragFactor")));
            double keep = Math.max(drag, m);
            Vec3d slowed = player.getVelocity().multiply(keep);
            player.setVelocity(slowed);
            player.velocityModified = true;
            Mishap.wear(player, net.minecraft.entity.EquipmentSlot.CHEST, m, 2.0);
            return;
        }
        double cap = Math.max(0.5, cfgDouble("mechanics.C26_maxFlightSpeed"));
        double impulse = Math.min(0.05 + Math.log10(m) * 0.15, 0.6);
        Vec3d velocity = player.getVelocity().add(player.getRotationVec(1.0f).multiply(impulse));
        double speed = velocity.length();
        if (speed > cap) {
            velocity = velocity.multiply(cap / speed);
        }
        player.setVelocity(velocity);
        player.velocityModified = true;
    }
}
