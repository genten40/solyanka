package com.solyanka.core;

import net.minecraft.nbt.NbtCompound;

/**
 * Дополнительные данные сущности (ТЗ: «Хранение данных сущностей»).
 *
 * Реализуется миксином в {@code net.minecraft.entity.Entity}: каждому объекту
 * добавляется компаунд {@code SolyankaData}, который сохраняется вместе с
 * сущностью (в NBT) и не конфликтует с другими модами.
 *
 * Используется для:
 *  - флагов особых стрел (самонаводящаяся/взрывная);
 *  - вариантов зомби (шахтёр, бегун, прыгун);
 *  - зарядов паутины у пауков;
 *  - множителя силы взрыва у TNT;
 *  - памяти умных мобов (последняя известная позиция цели).
 */
public interface SolyankaEntityData {

    /** Ключ, под которым данные пишутся в NBT сущности. */
    String SOLYANKA_DATA_KEY = "SolyankaData";

    /** Внутренний компаунд данных (никогда не null). */
    NbtCompound solyanka$data();

    default boolean solyanka$has(String key) {
        return solyanka$data().contains(key);
    }

    default boolean solyanka$getBool(String key) {
        return solyanka$data().getBoolean(key);
    }

    default void solyanka$setBool(String key, boolean value) {
        solyanka$data().putBoolean(key, value);
    }

    default int solyanka$getInt(String key) {
        return solyanka$data().getInt(key);
    }

    default void solyanka$setInt(String key, int value) {
        solyanka$data().putInt(key, value);
    }

    default double solyanka$getDouble(String key) {
        return solyanka$data().getDouble(key);
    }

    default void solyanka$setDouble(String key, double value) {
        solyanka$data().putDouble(key, value);
    }

    default long solyanka$getLong(String key) {
        return solyanka$data().getLong(key);
    }

    default void solyanka$setLong(String key, long value) {
        solyanka$data().putLong(key, value);
    }

    default String solyanka$getString(String key) {
        return solyanka$data().getString(key);
    }

    default void solyanka$setString(String key, String value) {
        solyanka$data().putString(key, value);
    }

    default void solyanka$remove(String key) {
        solyanka$data().remove(key);
    }
}
