package com.solyanka.core;

import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * История бросков игрока — основа честного отображения.
 *
 * <p>Проблема, которую решает класс: игрок видит только сообщения при m ≠ 1
 * и делает вывод «1× почти не выпадает». На самом деле 70 % бросков молчат
 * по задумке. Чтобы это было видно, каждый свежий бросок (включая ровно 1×)
 * записывается в короткую историю, а команда {@code /solyanka last} показывает
 * её целиком: сколько было 1×, что выпало, что именно случилось.
 *
 * <p>Хранится последние {@value #CAPACITY} бросков на игрока — памяти это
 * не стоит почти ничего, а разбираться с «мод глючит» становится просто.
 */
public final class RollLog {

    /** Сколько последних бросков помним на игрока. */
    public static final int CAPACITY = 10;

    /** Один записанный бросок: тик, механика, множитель. */
    public record Entry(long tick, String mechanicId, double value, boolean forced) {
    }

    private static final Map<UUID, Deque<Entry>> HISTORY = new HashMap<>();

    private RollLog() {
    }

    /** Запомнить свежий бросок (вызывается один раз на действие). */
    public static void record(ServerPlayerEntity player, String mechanicId, double m, boolean forced) {
        if (player == null) {
            return;
        }
        Deque<Entry> queue = HISTORY.computeIfAbsent(player.getUuid(), key -> new ArrayDeque<>());
        long tick = player.getWorld().getTime();
        // Один тик — одна запись: механики одного действия делят бросок,
        // поэтому дубликаты в истории не нужны.
        Entry last = queue.peekLast();
        if (last != null && last.tick() == tick && !forced) {
            return;
        }
        queue.addLast(new Entry(tick, mechanicId, m, forced));
        while (queue.size() > CAPACITY) {
            queue.removeFirst();
        }
        if (HISTORY.size() > 512) {
            HISTORY.clear();
        }
    }

    /** Последние броски, новые сверху. */
    public static List<Entry> recent(ServerPlayerEntity player) {
        if (player == null) {
            return List.of();
        }
        Deque<Entry> queue = HISTORY.get(player.getUuid());
        if (queue == null) {
            return List.of();
        }
        List<Entry> out = new ArrayList<>(queue);
        java.util.Collections.reverse(out);
        return out;
    }

    /** Сколько секунд назад был бросок (для человекочитаемого вывода). */
    public static long secondsAgo(ServerPlayerEntity player, Entry entry) {
        if (player == null) {
            return 0;
        }
        return Math.max(0, (player.getWorld().getTime() - entry.tick()) / 20L);
    }

    public static void clear(UUID uuid) {
        if (uuid != null) {
            HISTORY.remove(uuid);
        }
    }

    public static void clearAll() {
        HISTORY.clear();
    }
}
