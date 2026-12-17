package com.solyanka.mixin;

import com.solyanka.smart.ZombieVariants;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Модуль E3: варианты зомби (шахтёр, бегун, прыгун, собиратель экипировки).
 *
 * Вариант назначается при инициализации сущности (спавне), сохраняется в
 * {@code SolyankaData} и работает только для естественно появившихся зомби —
 * спавн-яйца, призывы и зомби из спавнеров остаются ванильными.
 */
@Mixin(ZombieEntity.class)
public abstract class ZombieEntityMixin {

    @Inject(method = "initialize", at = @At("TAIL"))
    private void solyanka$assignVariant(ServerWorldAccess world, LocalDifficulty difficulty,
                                        net.minecraft.entity.SpawnReason spawnReason,
                                        net.minecraft.entity.EntityData entityData,
                                        net.minecraft.nbt.NbtCompound entityNbt,
                                        CallbackInfoReturnable<net.minecraft.entity.EntityData> cir) {
        ZombieEntity self = (ZombieEntity) (Object) this;
        if (spawnReason == net.minecraft.entity.SpawnReason.NATURAL
                || spawnReason == net.minecraft.entity.SpawnReason.STRUCTURE
                || spawnReason == net.minecraft.entity.SpawnReason.REINFORCEMENT
                || spawnReason == net.minecraft.entity.SpawnReason.PATROL
                || spawnReason == net.minecraft.entity.SpawnReason.MOB_SUMMONED) {
            ZombieVariants.assign(self);
        }
    }
}
