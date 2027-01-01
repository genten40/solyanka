package com.solyanka.events;

import com.solyanka.core.ActionContext;
import com.solyanka.core.DropSuppression;
import com.solyanka.core.FoodContext;
import com.solyanka.core.LootScale;
import com.solyanka.core.MultiplierCore;
import com.solyanka.core.RollContext;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import com.solyanka.registry.trigger.AttackListener;
import com.solyanka.registry.trigger.BlockUseListener;
import com.solyanka.registry.trigger.DropListener;
import com.solyanka.registry.trigger.EffectListener;
import com.solyanka.registry.trigger.EnchantingListener;
import com.solyanka.registry.trigger.EntityUseListener;
import com.solyanka.registry.trigger.ExperienceListener;
import com.solyanka.registry.trigger.ExplosionListener;
import com.solyanka.registry.trigger.FallDamageListener;
import com.solyanka.registry.trigger.FoodListener;
import com.solyanka.registry.trigger.FurnaceListener;
import com.solyanka.registry.trigger.HealListener;
import com.solyanka.registry.trigger.IncomingDamageListener;
import com.solyanka.registry.trigger.ItemUseListener;
import com.solyanka.registry.trigger.MiningListener;
import com.solyanka.registry.trigger.PlayerTickListener;
import com.solyanka.registry.trigger.ShieldListener;
import com.solyanka.registry.trigger.ShootingListener;
import com.solyanka.registry.trigger.TransferListener;
import net.minecraft.block.BlockState;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Единая точка входа для всех «внешних» событий: сюда обращаются миксины и
 * обработчики Fabric API, а дальше вызов распределяется по зарегистрированным
 * механикам через реестр (см. {@link MechanicRegistry}).
 *
 * Такая схема позволяет добавлять новую механику одним классом: достаточно
 * реализовать нужный триггер-интерфейс и зарегистрировать класс в
 * {@code MechanicBootstrap}.
 */
public final class MechanicHooks {

    private MechanicHooks() {
    }

    // ------------------------------------------------------------------
    // Блоки
    // ------------------------------------------------------------------

    /**
     * Игрок начал ломать блок.
     *
     * @return false — ломание нужно отменить
     */
    public static boolean onBlockBreak(ServerPlayerEntity player, ServerWorld world, BlockPos pos, BlockState state) {
        boolean allowed = true;
        for (MiningListener listener : MechanicRegistry.activeOf(MiningListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            if (!listener.onBlockBreak(player, world, pos, state, m)) {
                allowed = false;
            }
        }
        if (allowed) {
            // Множитель дропа фиксируется здесь и снимается в AFTER-событии,
            // чтобы ванильные таблицы лута выдали нужное количество предметов.
            LootScale.push(computeDropScale(player, DropListener.Source.BLOCK));
        }
        return allowed;
    }

    /** Игрок закончил ломать блок (Fabric PlayerBlockBreakEvents.AFTER). */
    public static void onBlockBreakFinished() {
        LootScale.pop();
    }

    /**
     * Суммарный коэффициент дропа от всех активных механик
     * (C-02 для блоков, C-08 для мобов, C-16 рыбалка, C-29 стрижка).
     */
    public static double computeDropScale(ServerPlayerEntity player, DropListener.Source source) {
        if (DropSuppression.consume()) {
            // C-01: шанс дропа при m < 1 не сработал — блок ломается без предметов.
            return 0.0;
        }
        double scale = 1.0;
        for (DropListener listener : MechanicRegistry.activeOf(DropListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.supports(source)) {
                // Чужой источник (например, рыбалка при ломании блока) — без броска.
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id());
            double factor = listener.scaleDrop(player, source, m);
            if (factor > 0.0 && factor != 1.0) {
                scale *= factor;
            }
        }
        return Math.min(scale, LootScale.MAX_ITEMS);
    }

    /** Использование предмета по блоку. */
    public static ActionResult onUseBlock(ServerPlayerEntity player, ServerWorld world, Hand hand,
                                          ItemStack stack, BlockHitResult hit) {
        if (stack == null || stack.isEmpty()) {
            // Пустая рука: никаких бросков — иначе «иксы» сыпались на каждый клик.
            return ActionResult.PASS;
        }
        for (BlockUseListener listener : MechanicRegistry.activeOf(BlockUseListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.acceptsItem(stack)) {
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id());
            ActionResult result = listener.onUseBlock(player, world, hand, stack, hit, m);
            if (result != ActionResult.PASS) {
                return result;
            }
        }
        return ActionResult.PASS;
    }

    /** Использование предмета на сущности (приручение). */
    public static ActionResult onUseEntity(ServerPlayerEntity player, Entity target, Hand hand) {
        ItemStack heldStack = player.getStackInHand(hand);
        if (heldStack == null || heldStack.isEmpty()) {
            // Пустая рука по мобу (погладить/открыть) — не действие множителя.
            return ActionResult.PASS;
        }
        for (EntityUseListener listener : MechanicRegistry.activeOf(EntityUseListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.acceptsItem(heldStack)) {
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id());
            ActionResult result = listener.onUseEntity(player, target, hand, m);
            if (result != ActionResult.PASS) {
                return result;
            }
        }
        return ActionResult.PASS;
    }

    /** Использование предмета без цели-блока (C-23: эндер-перл, хорус). */
    public static ActionResult onUseItem(ServerPlayerEntity player, ServerWorld world, Hand hand, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            // Пустая рука: не бросаем кубик вообще.
            return ActionResult.PASS;
        }
        for (ItemUseListener listener : MechanicRegistry.activeOf(ItemUseListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.acceptsItem(stack)) {
                // Предмет механике не интересен (например, не эндер-перл) —
                // броска нет, сообщения тоже.
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id());
            ActionResult result = listener.onUseItem(player, world, hand, stack, m);
            if (result != ActionResult.PASS) {
                return result;
            }
        }
        return ActionResult.PASS;
    }

    // ------------------------------------------------------------------
    // Бой
    // ------------------------------------------------------------------

    /** Игрок бьёт сущность: урон может быть изменён механиками C-03 и C-13. */
    public static float onAttack(ServerPlayerEntity player, LivingEntity target, float damage) {
        float result = damage;
        for (AttackListener listener : MechanicRegistry.activeOf(AttackListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            result = Math.max(0.0f, listener.modifyAttackDamage(player, target, result, m));
        }
        return result;
    }

    /** Игрок получает урон (C-34). */
    public static float onIncomingDamage(ServerPlayerEntity player, DamageSource source, float amount) {
        float result = amount;
        for (IncomingDamageListener listener : MechanicRegistry.activeOf(IncomingDamageListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            if (m != 1.0) {
                result = Math.max(0.0f, listener.modifyIncomingDamage(player, source, result, m));
            }
        }
        return result;
    }

    /** Урон от падения (C-04). */
    public static float onFallDamage(ServerPlayerEntity player, float fallDistance, float[] multiplierOut) {
        for (FallDamageListener listener : MechanicRegistry.activeOf(FallDamageListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            multiplierOut[0] = listener.modifyFallDamageMultiplier(player, multiplierOut[0], m);
            if (listener.cancelsFallDamage(player, fallDistance, m)) {
                multiplierOut[0] = 0.0f;
            }
        }
        return multiplierOut[0];
    }

    /** Блокирование щитом (C-20). */
    public static float onShieldBlock(ServerPlayerEntity player, float blocked) {
        float result = blocked;
        for (ShieldListener listener : MechanicRegistry.activeOf(ShieldListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            result = Math.max(0.0f, listener.modifyShieldBlock(player, result, m));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Эффекты, еда, лечение
    // ------------------------------------------------------------------

    /** Длительность/усиление накладываемого эффекта (C-11). */
    public static StatusEffectInstance onEffectApplied(ServerPlayerEntity player, StatusEffectInstance effect) {
        StatusEffectInstance result = effect;
        for (EffectListener listener : MechanicRegistry.activeOf(EffectListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id(), false);
            result = listener.modifyEffect(player, result, m);
        }
        return result;
    }

    /** Приём пищи (C-17). */
    public static float[] onFood(ServerPlayerEntity player, int hunger, float saturation) {
        float[] values = new float[]{(float) hunger, saturation};
        for (FoodListener listener : MechanicRegistry.activeOf(FoodListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            values = listener.modifyFood(player, (int) values[0], values[1], m);
        }
        return values;
    }

    /** Лечение игрока (C-21). */
    public static float onHeal(ServerPlayerEntity player, float amount) {
        float result = amount;
        for (HealListener listener : MechanicRegistry.activeOf(HealListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            result = Math.max(0.0f, listener.modifyHeal(player, result, m));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Опыт, передача предметов, зачарования
    // ------------------------------------------------------------------

    /** Игрок получает опыт (C-07, C-33). */
    public static int onExperience(ServerPlayerEntity player, ExperienceListener.Source source, int amount) {
        int result = amount;
        for (ExperienceListener listener : MechanicRegistry.activeOf(ExperienceListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.supports(source)) {
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id());
            result = Math.max(0, listener.modifyExperience(player, source, result, m));
        }
        return Math.min(result, 10000);
    }

    /** Игрок забрал результат плавки из печи (C-15). */
    public static void onFurnaceTake(ServerPlayerEntity player, Inventory furnace) {
        for (FurnaceListener listener : MechanicRegistry.activeOf(FurnaceListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id(), false);
            RollContext.runInternal(() -> listener.onFurnaceTake(player, furnace, m));
        }
    }

    /** Игрок забрал зелье из варочной стойки (C-15). */
    public static void onBrewingTake(ServerPlayerEntity player, Inventory stand) {
        for (FurnaceListener listener : MechanicRegistry.activeOf(FurnaceListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id(), false);
            RollContext.runInternal(() -> listener.onBrewingTake(player, stand, m));
        }
    }

    /** Игрок забрал предмет из слота (C-14, C-15, C-22, C-25, C-33). */
    public static void onTakeResult(ServerPlayerEntity player, TransferListener.Source source, ItemStack result) {
        for (TransferListener listener : MechanicRegistry.activeOf(TransferListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            if (!listener.supports(source)) {
                // Например, «крафт» при заборе из печки или из торговли — без броска.
                continue;
            }
            double m = MultiplierCore.roll(player, mechanic.id(), false);
            RollContext.runInternal(() -> listener.onTakeResult(player, source, result, m));
        }
    }

    /** Стол зачарований сформировал предложение (C-24). */
    public static List<EnchantmentLevelEntry> onEnchantOffers(ServerPlayerEntity player, List<EnchantmentLevelEntry> entries) {
        List<EnchantmentLevelEntry> result = entries;
        for (EnchantingListener listener : MechanicRegistry.activeOf(EnchantingListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            result = listener.modifyOffers(player, result, m);
        }
        return result;
    }

    // ------------------------------------------------------------------
    // Стрелы и взрывы
    // ------------------------------------------------------------------

    /** Игрок выпустил стрелу (C-18 + модуль F). */
    public static void onArrowShot(ServerPlayerEntity player, PersistentProjectileEntity arrow, int index) {
        for (ShootingListener listener : MechanicRegistry.activeOf(ShootingListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            listener.onArrowShot(player, arrow, index, m);
        }
    }

    /**
     * Тот же вызов, но с уже известным множителем: используется, когда бросок
     * сделан раньше (C-18: количество стрел залпа и урон должны считаться
     * по одному и тому же значению).
     */
    public static void onArrowShot(ServerPlayerEntity player, PersistentProjectileEntity arrow, int index, double m) {
        for (ShootingListener listener : MechanicRegistry.activeOf(ShootingListener.class)) {
            listener.onArrowShot(player, arrow, index, m);
        }
    }

    /** Игрок вызвал взрыв (C-19). */
    public static double onExplosionPower(ServerPlayerEntity player) {
        double multiplier = 1.0;
        for (ExplosionListener listener : MechanicRegistry.activeOf(ExplosionListener.class)) {
            Mechanic mechanic = (Mechanic) listener;
            double m = MultiplierCore.roll(player, mechanic.id());
            if (m != 1.0) {
                multiplier *= listener.modifyExplosionPower(player, m);
            }
        }
        return multiplier;
    }

    // ------------------------------------------------------------------
    // Потиковые механики
    // ------------------------------------------------------------------

    /** Тик игрока (C-06, C-26, C-27, C-28, C-35). */
    public static void onPlayerTick(ServerPlayerEntity player) {
        for (PlayerTickListener listener : MechanicRegistry.activeOf(PlayerTickListener.class)) {
            try {
                listener.onPlayerTick(player);
            } catch (RuntimeException ex) {
                com.solyanka.SolyankaMod.LOGGER.error("[Solyanka] Ошибка в потиковой механике {}: {}",
                        ((Mechanic) listener).id(), ex.toString());
            }
        }
    }

    /** Очистка контекстов в начале серверного тика. */
    public static void resetContexts() {
        ActionContext.clearAll();
        FoodContext.clear();
        LootScale.reset();
    }
}
