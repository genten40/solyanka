package com.solyanka.registry.trigger;

import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок бьёт сущность» (C-03 урон/отражение, C-13 крит).
 * Вызывается из миксина {@code PlayerEntity#attack}.
 */
public interface AttackListener {

    /** @return изменённый урон (не может быть отрицательным) */
    float modifyAttackDamage(ServerPlayerEntity player, LivingEntity target, float damage, double m);
}
