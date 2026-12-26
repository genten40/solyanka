package com.solyanka.mixin;

import net.minecraft.entity.ai.goal.GoalSelector;
import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Доступ к {@code goalSelector}: поле protected, из миксина на наследнике
 * (скелет) напрямую недоступно, поэтому берём его через аксессор.
 */
@Mixin(MobEntity.class)
public interface MobEntityAccessor {

    @Accessor("goalSelector")
    GoalSelector solyanka$goalSelector();
}
