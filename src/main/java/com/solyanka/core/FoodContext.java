package com.solyanka.core;

/**
 * Контекст приёма пищи (C-17).
 *
 * {@code PlayerEntity#eatFood} знает игрока, а {@code HungerManager#eat} — нет,
 * поэтому изменённые значения голода/насыщения передаются через этот контекст.
 */
public final class FoodContext {

    private static final ThreadLocal<int[]> HUNGER = new ThreadLocal<>();
    private static final ThreadLocal<float[]> SATURATION = new ThreadLocal<>();

    private FoodContext() {
    }

    /** Активировать контекст с новыми значениями. */
    public static void set(int hunger, float saturation) {
        HUNGER.set(new int[]{hunger});
        SATURATION.set(new float[]{saturation});
    }

    /** Активен ли контекст. */
    public static boolean active() {
        return HUNGER.get() != null;
    }

    /** Изменённое значение голода. */
    public static int hunger() {
        int[] value = HUNGER.get();
        return value == null ? 0 : value[0];
    }

    /** Изменённое значение насыщения. */
    public static float saturation() {
        float[] value = SATURATION.get();
        return value == null ? 0.0f : value[0];
    }

    /** Сбросить контекст. */
    public static void clear() {
        HUNGER.remove();
        SATURATION.remove();
    }
}
