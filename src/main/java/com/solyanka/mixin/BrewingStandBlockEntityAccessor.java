package com.solyanka.mixin;

import net.minecraft.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Доступ к прогрессу варки для механики C-15 (ускорение процесса).
 */
@Mixin(BrewingStandBlockEntity.class)
public interface BrewingStandBlockEntityAccessor {

    @Accessor("brewTime")
    int solyanka$getBrewTime();

    @Accessor("brewTime")
    void solyanka$setBrewTime(int value);
}
