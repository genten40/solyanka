package com.solyanka.core;

import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * Выдача большого количества одного и того же предмета (C-14 крафт, C-22 торговля).
 *
 * <p>Зачем нужен отдельный класс. Один {@link ItemStack} не может быть больше
 * {@link ItemStack#getMaxCount()} (обычно 64). Пока множитель был маленьким, это
 * не мешало: потолок 4096 просто писался в конфиг, и закон «ровно множитель»
 * тихо съедался — на 10 000× игрок получал 4096 предметов вместо 10 000.
 *
 * <p>Теперь первый стак остаётся в слоте результата (удобно забрать), а остальное
 * выдаётся такими же стаками в инвентарь, а если инвентарь полон — под ноги.
 * Так «×10 000» — это правда 10 000 предметов, а не «сколько влезло в стак».
 */
public final class Overflow {

    private Overflow() {
    }

    /**
     * Положить в {@code result} ровно {@code total} предметов (не больше {@code cap}).
     *
     * @param player  кому выдаём излишки
     * @param result  стак-результат: его количество будет выставлено (1 … maxCount)
     * @param total   сколько предметов всего нужно выдать
     * @param cap     потолок из конфига (защита от абсурда)
     * @return сколько предметов выдано на самом деле
     */
    /**
     * Сколько предметов выдаст {@code total} при потолке {@code cap}
     * (не меньше одного: крафт с нулём предметов — это не крафт).
     */
    public static int amount(long total, int cap) {
        long want = Math.max(1L, Math.min(total, Math.max(1, cap)));
        return (int) Math.min(Integer.MAX_VALUE, want);
    }

    public static int apply(ServerPlayerEntity player, ItemStack result, long total, int cap) {
        if (result == null || result.isEmpty()) {
            return 0;
        }
        long want = Math.max(1L, Math.min(total, Math.max(1, cap)));
        int first = (int) Math.min(want, result.getMaxCount());
        result.setCount(first);
        long rest = want - first;
        if (rest <= 0 || player == null) {
            return first;
        }
        ItemStack template = result.copy();
        template.setCount(1);
        int perStack = Math.max(1, template.getMaxCount());
        while (rest > 0) {
            int n = (int) Math.min(rest, perStack);
            ItemStack extra = template.copy();
            extra.setCount(n);
            player.getInventory().offerOrDrop(extra);
            rest -= n;
        }
        return (int) want;
    }
}
