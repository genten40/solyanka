package com.solyanka.core;

import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Кратковременные состояния игрока: кулдауны бросков и временные усиления.
 *
 * Мод не хранит ничего в NBT игрока — все состояния живут только в памяти
 * сервера и сбрасываются при выходе игрока/остановке сервера. Это гарантирует
 * отсутствие «залипших» эффектов после перезапуска и полную безопасность
 * для сохранений (ТЗ: изоляция от других модов).
 */
public final class PlayerState {

    /** Временное числовое значение. */
    private static final class Timed {
        double value;
        long expiresAtTick;

        Timed(double value, long expiresAtTick) {
            this.value = value;
            this.expiresAtTick = expiresAtTick;
        }
    }

    /** Временный модификатор атрибута с истечением. */
    private static final class TrackedModifier {
        final EntityAttribute attribute;
        final long expiresAtTick;

        TrackedModifier(EntityAttribute attribute, long expiresAtTick) {
            this.attribute = attribute;
            this.expiresAtTick = expiresAtTick;
        }
    }

    /** Данные одного игрока. */
    private static final class Data {
        final Map<String, Long> cooldowns = new HashMap<>();
        final Map<String, Timed> values = new HashMap<>();
        final Map<UUID, TrackedModifier> attributeModifiers = new HashMap<>();
    }

    private static final Map<UUID, Data> DATA = new HashMap<>();

    private PlayerState() {
    }

    private static Data data(ServerPlayerEntity player) {
        return DATA.computeIfAbsent(player.getUuid(), k -> new Data());
    }

    private static long now(ServerPlayerEntity player) {
        return player.getWorld().getTime();
    }

    // ------------------------------------------------------------------
    // Кулдауны
    // ------------------------------------------------------------------

    /**
     * Проверить и установить кулдаун.
     *
     * @return true, если кулдаун истёк (действие разрешено)
     */
    public static boolean tryCooldown(ServerPlayerEntity player, String key, int cooldownTicks) {
        Data data = data(player);
        long current = now(player);
        Long until = data.cooldowns.get(key);
        if (until != null && current < until) {
            return false;
        }
        data.cooldowns.put(key, current + Math.max(0, cooldownTicks));
        return true;
    }

    /** Оставшееся время кулдауна (0 — свободно). */
    public static int remainingCooldown(ServerPlayerEntity player, String key) {
        Long until = data(player).cooldowns.get(key);
        if (until == null) {
            return 0;
        }
        long remaining = until - now(player);
        return remaining > 0 ? (int) remaining : 0;
    }

    // ------------------------------------------------------------------
    // Временные значения
    // ------------------------------------------------------------------

    /** Записать значение на durationTicks тиков. */
    public static void set(ServerPlayerEntity player, String key, double value, int durationTicks) {
        data(player).values.put(key, new Timed(value, now(player) + Math.max(0, durationTicks)));
    }

    /** Получить значение (0.0, если истекло). */
    public static double get(ServerPlayerEntity player, String key) {
        Timed timed = data(player).values.get(key);
        if (timed == null) {
            return 0.0;
        }
        if (timed.expiresAtTick <= now(player)) {
            return 0.0;
        }
        return timed.value;
    }

    /** Есть ли активное значение. */
    public static boolean has(ServerPlayerEntity player, String key) {
        return get(player, key) != 0.0;
    }

    /** Удалить значение. */
    public static void remove(ServerPlayerEntity player, String key) {
        data(player).values.remove(key);
    }

    // ------------------------------------------------------------------
    // Модификаторы атрибутов
    // ------------------------------------------------------------------

    /**
     * Добавить временный модификатор атрибута с уникальным UUID.
     * Повторный вызов с тем же UUID заменяет модификатор.
     */
    public static void applyAttributeModifier(ServerPlayerEntity player, EntityAttribute attribute, UUID modifierId,
                                              String name, double amount, EntityAttributeModifier.Operation operation) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(modifierId);
        instance.addTemporaryModifier(new EntityAttributeModifier(modifierId, name, amount, operation));
        data(player).attributeModifiers.put(modifierId, new TrackedModifier(attribute, Long.MAX_VALUE));
    }

    /**
     * Добавить временный модификатор атрибута, который снимается через
     * durationTicks тиков (используется C-06 и C-28).
     */
    public static void applyTemporaryAttributeModifier(ServerPlayerEntity player, EntityAttribute attribute,
                                                       UUID modifierId, String name, double amount,
                                                       EntityAttributeModifier.Operation operation,
                                                       int durationTicks) {
        applyAttributeModifier(player, attribute, modifierId, name, amount, operation);
        data(player).attributeModifiers.put(modifierId,
                new TrackedModifier(attribute, now(player) + Math.max(1, durationTicks)));
    }

    /** Снять модификатор атрибута (если он был установлен). */
    public static void removeAttributeModifier(ServerPlayerEntity player, EntityAttribute attribute, UUID modifierId) {
        EntityAttributeInstance instance = player.getAttributeInstance(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(modifierId);
        data(player).attributeModifiers.remove(modifierId);
    }

    // ------------------------------------------------------------------
    // Обслуживание
    // ------------------------------------------------------------------

    /** Очистка истёкших записей — вызывается раз в тик для каждого игрока. */
    public static void tick(ServerPlayerEntity player) {
        Data data = DATA.get(player.getUuid());
        if (data == null) {
            return;
        }
        long current = now(player);
        data.cooldowns.entrySet().removeIf(entry -> entry.getValue() <= current);
        Iterator<Map.Entry<UUID, TrackedModifier>> modifiers = data.attributeModifiers.entrySet().iterator();
        while (modifiers.hasNext()) {
            Map.Entry<UUID, TrackedModifier> entry = modifiers.next();
            if (entry.getValue().expiresAtTick <= current) {
                EntityAttributeInstance instance = player.getAttributeInstance(entry.getValue().attribute);
                if (instance != null) {
                    instance.removeModifier(entry.getKey());
                }
                modifiers.remove();
            }
        }
        // Сердца (C-34) — это прибавка к МАКСИМУМУ здоровья. Когда она истекает,
        // текущее здоровье может оказаться выше нового максимума — подрезаем,
        // иначе игрок останется «сверхживым» без причины.
        float maxHealth = player.getMaxHealth();
        if (player.getHealth() > maxHealth) {
            player.setHealth(maxHealth);
        }
        Iterator<Map.Entry<String, Timed>> iterator = data.values.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().expiresAtTick <= current) {
                iterator.remove();
            }
        }
    }

    /** Полный сброс состояния игрока (выход из игры). */
    public static void clear(UUID uuid) {
        DATA.remove(uuid);
    }

    /** Полный сброс (остановка сервера). */
    public static void clearAll() {
        DATA.clear();
    }
}
