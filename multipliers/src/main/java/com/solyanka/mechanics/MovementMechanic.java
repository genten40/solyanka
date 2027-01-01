package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.UUID;
import com.solyanka.core.Karma;
import com.solyanka.core.Mishap;

/**
 * C-28 «Передвижение»: скорость бега/ходьбы умножается на выпавший множитель
 * целиком — без верхних и нижних ограничений.
 *
 * Бросок выполняется раз в {@code mechanics.C28_cooldownTicks} тиков
 * (по умолчанию 300 = 15 секунд), эффект действует столько же.
 */
public final class MovementMechanic extends AbstractMechanic implements PlayerTickListener {

    private static final UUID SPEED_MODIFIER = UUID.fromString("2b1d7f3a-3c58-4e59-9c4f-2f6d0f5a7d01");

    public MovementMechanic() {
        super("C-28", "C28_movement");
    }

    @Override
    public void onPlayerTick(ServerPlayerEntity player) {
        // Только когда игрок реально двигается: иначе скорость «дёргалась» на месте.
        double horizontal = player.getVelocity().x * player.getVelocity().x
                + player.getVelocity().z * player.getVelocity().z;
        if (horizontal < 0.0015 && !player.isSneaking()) {
            return;
        }
        int cooldown = Math.max(20, cfgInt("mechanics.C28_cooldownTicks"));
        if (!PlayerState.tryCooldown(player, "C28", cooldown)) {
            return;
        }
        double m = roll(player);
        if (m == 1.0) {
            return;
        }
        // Сверху — ровно выпавший множитель; снизу — не ниже C28_minFactor,
        // иначе провал (m = 0.0001) просто «замораживает» игрока на 15 секунд.
        double factor = m;
        if (m < 1.0) {
            if (!penaltiesOn()) {
                return;
            }
            factor = Math.max(Math.max(0.1, cfgDouble("mechanics.C28_minFactor")), m);
            // СВОЙ провал ходьбы: замедление всегда (это и есть множитель),
            // а рывок в сторону — со средней ступени.
            if (Mishap.atLeast(m, Mishap.Tier.MEDIUM)) {
                Mishap.stumble(player, 0.12 + 0.05 * Karma.severity(m));
                Mishap.dust(player);
            }
        }
        PlayerState.applyTemporaryAttributeModifier(player,
                net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED,
                SPEED_MODIFIER, "solyanka_movement", factor - 1.0,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL, cooldown);
        PlayerState.set(player, "C28_boost", factor, cooldown);
    }
}
