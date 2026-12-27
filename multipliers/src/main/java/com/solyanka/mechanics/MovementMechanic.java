package com.solyanka.mechanics;

import com.solyanka.core.PlayerState;
import com.solyanka.registry.AbstractMechanic;
import com.solyanka.registry.trigger.PlayerTickListener;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.UUID;

/**
 * C-28 «Передвижение»: скорость бега/ходьбы умножается на
 * clamp(m, 0.01, C28_maxSpeedMultiplier).
 *
 * Бросок выполняется раз в {@code mechanics.C28_cooldownTicks} тиков,
 * эффект действует столько же — так «иксы» не дёргают скорость каждый тик.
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
        int cooldown = Math.max(100, cfgInt("mechanics.C28_cooldownTicks"));
        if (!PlayerState.tryCooldown(player, "C28", cooldown)) {
            return;
        }
        double m = roll(player);
        if (m == 1.0) {
            return;
        }
        double cap = Math.max(1.0, cfgDouble("mechanics.C28_maxSpeedMultiplier"));
        // Нижняя граница 0.5: замедление в 20 раз выглядело как «залипание».
        double factor = Math.max(0.5, Math.min(m, cap));
        PlayerState.applyTemporaryAttributeModifier(player,
                net.minecraft.entity.attribute.EntityAttributes.GENERIC_MOVEMENT_SPEED,
                SPEED_MODIFIER, "solyanka_movement", factor - 1.0,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL, cooldown);
        PlayerState.set(player, "C28_boost", factor, cooldown);
    }
}
