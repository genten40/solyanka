package com.solyanka.mixin;

import com.solyanka.core.LootScale;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Масштабирование дропа при разрушении блоков (C-02 «Дроп с блока»).
 *
 * Ванильный {@code Block.dropStacks} для каждого стака вызывает
 * {@code Block.dropStack(World, BlockPos, ItemStack)}. Мы перехватываем этот
 * метод и выдаём увеличенное (или уменьшенное) количество предметов,
 * агрегируя их в стаки. Это не меняет таблицы лута и совместимо с другими
 * модами, которые добавляют свои блоки.
 */
@Mixin(Block.class)
public abstract class BlockMixin {

    @Inject(method = "dropStack(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true)
    private static void solyanka$dropScaledBlock(World world, BlockPos pos, ItemStack stack, CallbackInfo ci) {
        double scale = LootScale.current();
        if (scale == 1.0 || stack == null || stack.isEmpty()) {
            return;
        }
        if (scale <= 0.0) {
            // C-01: шанс дропа не сработал — блок ломается без предметов.
            ci.cancel();
            return;
        }
        if (!(world instanceof ServerWorld serverWorld)) {
            return;
        }
        if (!world.getGameRules().getBoolean(net.minecraft.world.GameRules.DO_TILE_DROPS)) {
            return;
        }
        int total = LootScale.scaledCount(stack.getCount(), scale, serverWorld.random);
        if (total <= 0) {
            ci.cancel();
            return;
        }
        LootScale.spawnAggregated(serverWorld, net.minecraft.util.math.Vec3d.ofCenter(pos), stack, total, 0.25);
        ci.cancel();
    }
}
