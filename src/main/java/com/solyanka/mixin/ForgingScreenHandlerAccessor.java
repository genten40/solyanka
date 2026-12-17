package com.solyanka.mixin;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.screen.ForgingScreenHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Доступ к полям {@code ForgingScreenHandler} (родитель {@code AnvilScreenHandler}).
 *
 * Поля объявлены в родителе, поэтому {@code @Shadow} в миксине наковальни их
 * не находит — используем аксессоры.
 */
@Mixin(ForgingScreenHandler.class)
public interface ForgingScreenHandlerAccessor {

    @Accessor("input")
    Inventory solyanka$input();

    @Accessor("output")
    CraftingResultInventory solyanka$output();

    @Accessor("player")
    PlayerEntity solyanka$player();
}
