package com.solyanka.mixin;

import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Доступ к прогрессу плавки для механики C-15 (ускорение процесса).
 * Используется только для чтения/записи ванильных полей, без @Overwrite.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface AbstractFurnaceBlockEntityAccessor {

    @Accessor("cookTime")
    int solyanka$getCookTime();

    @Accessor("cookTime")
    void solyanka$setCookTime(int value);

    @Accessor("cookTimeTotal")
    int solyanka$getCookTimeTotal();
}
