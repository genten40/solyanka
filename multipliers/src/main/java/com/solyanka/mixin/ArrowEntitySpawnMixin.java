package com.solyanka.mixin;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.MultiplierCore;
import com.solyanka.core.RollContext;
import com.solyanka.core.TickQueue;
import com.solyanka.events.MechanicHooks;
import com.solyanka.multipliers.ArrowBundle;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * C-18 «Стрельба (лук/арбалет)» — мод «Иксы».
 *
 * <p>Меняется только поведение обычной ванильной стрельбы игрока: урон,
 * пучок стрел, автонаводка и взрывы по выпавшему множителю (см.
 * {@link ArrowBundle}).
 *
 * <p>Если установлен мод «Стрелы», иксы на стрелы не действуют вообще —
 * проверка в {@link ArrowBundle#iksOffForArrows()}.
 *
 * <p>И лук, и арбалет создают стрелу через {@code ArrowItem.createArrow} —
 * то есть через конструктор {@code new ArrowEntity(world, стрелок)}.
 * Множитель считается синхронно, до спавна стрелы: раньше бросок откладывался
 * на следующий тик и часть выстрелов проходила мимо.
 */
@Mixin(ArrowEntity.class)
public abstract class ArrowEntitySpawnMixin {

    @Inject(method = "<init>(Lnet/minecraft/world/World;Lnet/minecraft/entity/LivingEntity;)V", at = @At("TAIL"))
    private void solyanka$onArrowCreated(World world, LivingEntity owner, CallbackInfo ci) {
        if (world == null || world.isClient() || !(owner instanceof ServerPlayerEntity player)) {
            return;
        }
        if (RollContext.isProcessing()) {
            // Стрелы пучка, созданные самим модом, не запускают новый бросок.
            return;
        }
        if (!ConfigManager.get().getBool("mechanics.C18_shooting")) {
            return;
        }
        if (ArrowBundle.iksOffForArrows()) {
            // Стрельбой управляет мод «Стрелы» — иксы не вмешиваются.
            return;
        }
        ArrowEntity self = (ArrowEntity) (Object) this;

        double multiplier = MultiplierCore.roll(player, "C-18");
        MechanicHooks.onArrowShot(player, self, 0, multiplier);
        if (multiplier <= 1.0) {
            return;
        }
        ArrowBundle.configure(self, multiplier);

        double volleyFrom = ConfigManager.get().getDouble("mechanics.C18_volleyFrom");
        if (volleyFrom <= 0.0) {
            volleyFrom = 1.1;
        }
        if (multiplier < volleyFrom) {
            return;
        }
        int size = ArrowBundle.bundleSize(multiplier);
        if (size <= 1) {
            return;
        }
        // Основная стрела ещё не в мире — остальные добавляем следующим тиком.
        TickQueue.submit(() -> RollContext.runInternal(
                () -> ArrowBundle.spawnBundle(player, self, size - 1, multiplier)));
    }
}
