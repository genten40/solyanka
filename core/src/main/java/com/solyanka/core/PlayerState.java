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

    /** Выданный запас «жёлтых сердец» (поглощение) с истечением. */
    private static final class YellowHearts {
        float granted;
        long expiresAtTick;

        YellowHearts(float granted, long expiresAtTick) {
            this.granted = granted;
            this.expiresAtTick = expiresAtTick;
        }
    }

    /** Данные одного игрока. */
    private static final class Data {
        final Map<String, Long> cooldowns = new HashMap<>();
        final Map<String, Timed> values = new HashMap<>();
        final Map<UUID, TrackedModifier> attributeModifiers = new HashMap<>();
        YellowHearts hearts;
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

    /**
     * Выдать «жёлтые сердца» (поглощение удара, C-34).
     *
     * <p>Почему не прибавка к максимуму здоровья: игрок попросил именно жёлтые
     * сердца. В 1.20.1 {@code LivingEntity.setAbsorptionAmount(float)} только
     * отсекает отрицательные значения и не зависит от эффекта Absorption
     * (проверено по байткоду {@code minecraft-merged-1.20.1}), поэтому запас
     * можно задать любым, а не «4 HP за уровень эффекта».
     *
     * <p>Запас не вечен: через {@code ticks} тиков мы снимаем ровно столько,
     * сколько выдали, не трогая чужое поглощение (золотые яблоки и т.п.).
     * Новый удачный удар заменяет запас, а не складывается с ним, — иначе
     * за серию ударов набегали бы миллионы.
     */
    public static void grantYellowHearts(ServerPlayerEntity player, float amount, int ticks) {
        if (amount <= 0.0f) {
            return;
        }
        Data data = data(player);
        if (data.hearts != null) {
            // Снимаем прошлый запас, чтобы не складывать.
            player.setAbsorptionAmount(Math.max(0.0f, player.getAbsorptionAmount() - data.hearts.granted));
        }
        player.setAbsorptionAmount(player.getAbsorptionAmount() + amount);
        data.hearts = new YellowHearts(amount, now(player) + Math.max(20, ticks));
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
        if (data.hearts != null && data.hearts.expiresAtTick <= current) {
            player.setAbsorptionAmount(Math.max(0.0f, player.getAbsorptionAmount() - data.hearts.granted));
            data.hearts = null;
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
