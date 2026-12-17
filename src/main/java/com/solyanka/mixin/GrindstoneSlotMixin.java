package com.solyanka.mixin;

import com.solyanka.core.GrindstoneContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-33: точило — возвращаемый опыт умножается на m.
 *
 * Целевой класс — ванильный слот результата точила
 * ({@code GrindstoneScreenHandler$4}). Сам опыт выдаётся из лямбды
 * {@code ScreenHandlerContext.run} (синтетический метод), поэтому множитель
 * применяется не здесь, а в {@link ExperienceOrbSpawnMixin} — по контексту,
 * выставленному этим миксином (поток тот же: лямбда выполняется внутри
 * {@code onTakeItem}).
 */
@Mixin(targets = "net.minecraft.screen.GrindstoneScreenHandler$4")
public abstract class GrindstoneSlotMixin {

    @Inject(method = "onTakeItem", at = @At("HEAD"))
    private void solyanka$beginTake(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            GrindstoneContext.set(serverPlayer);
        }
    }

    @Inject(method = "onTakeItem", at = @At("RETURN"))
    private void solyanka$endTake(PlayerEntity player, ItemStack stack, CallbackInfo ci) {
        GrindstoneContext.clear();
    }
}
