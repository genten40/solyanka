package com.solyanka.registry.trigger;

import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Триггер «игрок поел» (C-17).
 */
public interface FoodListener {

    /**
     * Изменить параметры приёма пищи.
     *
     * @param hunger     единицы голода
     * @param saturation множитель насыщения
     * @return массив из двух элементов: {новый голод, новое насыщение}
     */
    float[] modifyFood(ServerPlayerEntity player, int hunger, float saturation, double m);
}
