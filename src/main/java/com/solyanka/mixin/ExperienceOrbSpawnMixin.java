package com.solyanka.mixin;

import com.solyanka.core.GrindstoneContext;
import com.solyanka.events.MechanicHooks;
import com.solyanka.registry.trigger.ExperienceListener;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * C-33: масштабирование опыта, выдаваемого точилом.
 *
 * {@code ExperienceOrbEntity.spawn(world, pos, amount)} — единственная точка,
 * через которую точило выдаёт опыт. Изменяем аргумент {@code amount} на
 * результат механики; ванильное разбиение на орбы сохраняется.
 */
@Mixin(ExperienceOrbEntity.class)
public abstract class ExperienceOrbSpawnMixin {

    @ModifyVariable(method = "spawn(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/util/math/Vec3d;I)V",
            at = @At("HEAD"), argsOnly = true, index = 2)
    private static int solyanka$modifySpawnAmount(int amount, ServerWorld world, Vec3d pos) {
        ServerPlayerEntity player = GrindstoneContext.get();
        if (player == null || amount <= 0) {
            return amount;
        }
        return MechanicHooks.onExperience(player, ExperienceListener.Source.GRINDSTONE, amount);
    }
}
