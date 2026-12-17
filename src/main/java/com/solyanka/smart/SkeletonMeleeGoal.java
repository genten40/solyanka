package com.solyanka.smart;

import com.solyanka.config.ConfigManager;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;

/**
 * Условия перехода скелета в ближний бой (E2).
 *
 * Сам goal добавляется в {@code AbstractSkeletonEntityMixin} и наследует
 * ванильный {@code MeleeAttackGoal} — переиспользуется вся ванильная логика
 * пути и атаки, меняются только условия запуска.
 */
public final class SkeletonMeleeGoal {

    /** Максимальная дистанция перехода в ближний бой (блоков). */
    public static final double MELEE_RANGE = 4.0;

    private SkeletonMeleeGoal() {
    }

    /** Может ли моб драться в ближнем бою прямо сейчас. */
    public static boolean canUseMelee(MobEntity mob) {
        if (!ConfigManager.get().getBool("smartMobs.skeletonMelee")) {
            return false;
        }
        if ("off".equalsIgnoreCase(ConfigManager.get().getStr("smartMobs.mode"))) {
            return false;
        }
        if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
            return false;
        }
        ItemStack mainHand = mob.getMainHandStack();
        boolean hasWeapon = mainHand.getItem() instanceof SwordItem || mainHand.getItem() instanceof AxeItem;
        if (!hasWeapon) {
            return false;
        }
        return mob.squaredDistanceTo(mob.getTarget()) <= MELEE_RANGE * MELEE_RANGE;
    }
}
