package com.solyanka.mixin;

import com.solyanka.core.LootScale;
import com.solyanka.core.SolyankaEntityData;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Данные сущностей + масштабирование дропа с мобов.
 *
 * 1) В каждую сущность добавляется компаунд {@code SolyankaData}, который
 *    пишется в NBT и читается обратно (ТЗ: «Данные сохраняются вместе с
 *    сущностью, что позволяет мобам сохранять свои особенности после
 *    перезагрузки мира»).
 * 2) {@code dropStack} масштабирует выдаваемые предметы согласно
 *    {@link LootScale} (механики C-08 «лут с мобов», C-29 «стрижка»).
 */
@Mixin(Entity.class)
public abstract class EntityMixin implements SolyankaEntityData {

    @Unique
    private NbtCompound solyanka$dataCompound = new NbtCompound();

    @Override
    public NbtCompound solyanka$data() {
        if (this.solyanka$dataCompound == null) {
            this.solyanka$dataCompound = new NbtCompound();
        }
        return this.solyanka$dataCompound;
    }

    @Inject(method = "writeNbt", at = @At("RETURN"))
    private void solyanka$writeData(NbtCompound nbt, CallbackInfoReturnable<NbtCompound> cir) {
        if (!this.solyanka$data().isEmpty()) {
            nbt.put(SolyankaEntityData.SOLYANKA_DATA_KEY, this.solyanka$data().copy());
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void solyanka$readData(NbtCompound nbt, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (nbt.contains(SolyankaEntityData.SOLYANKA_DATA_KEY, 10)) {
            this.solyanka$dataCompound = nbt.getCompound(SolyankaEntityData.SOLYANKA_DATA_KEY).copy();
        }
    }

    /**
     * Масштабирование дропа: вместо ванильного стака выдаём нужное количество
     * предметов, агрегированное в стаки.
     */
    @Inject(method = "dropStack(Lnet/minecraft/item/ItemStack;F)Lnet/minecraft/entity/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void solyanka$dropScaled(ItemStack stack, float yOffset, CallbackInfoReturnable<ItemEntity> cir) {
        double scale = LootScale.current();
        if (scale == 1.0 || stack == null || stack.isEmpty()) {
            return;
        }
        if (scale <= 0.0) {
            cir.setReturnValue(null);
            return;
        }
        Entity self = (Entity) (Object) this;
        if (!(self.getWorld() instanceof ServerWorld world)) {
            return;
        }
        int total = LootScale.scaledCount(stack.getCount(), scale, world.random);
        if (total <= 0) {
            cir.setReturnValue(null);
            return;
        }
        Vec3d pos = new Vec3d(self.getX(), self.getY() + yOffset, self.getZ());
        LootScale.spawnAggregated(world, pos, stack, total, 0.35);
        cir.setReturnValue(null);
    }
}
