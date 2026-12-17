package com.solyanka.core;

import com.solyanka.SolyankaMod;
import com.solyanka.config.ConfigManager;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Очередь массовых операций (ТЗ, раздел «Производительность и безопасность»).
 *
 * Копание тоннелей, взрывы, массовая установка блоков и прочие «тяжёлые»
 * действия не выполняются в одном тике: они складываются в очередь и
 * исполняются порциями (по умолчанию 256 блоков за тик, при просадке TPS —
 * меньше). Максимальный размер очереди ограничен, чтобы не съесть память.
 */
public final class TickQueue {

    /** Жёсткий предел очереди: защита от лавинообразного роста. */
    private static final int MAX_QUEUE = 32_768;

    private static final Deque<Runnable> QUEUE = new ArrayDeque<>();

    private TickQueue() {
    }

    /** Добавить задачу в очередь. */
    public static void submit(Runnable task) {
        if (task == null) {
            return;
        }
        if (QUEUE.size() >= MAX_QUEUE) {
            SolyankaMod.LOGGER.warn("[Solyanka] Очередь задач переполнена, задача отброшена");
            return;
        }
        QUEUE.addLast(task);
    }

    /** Сколько задач ещё ожидает исполнения. */
    public static int size() {
        return QUEUE.size();
    }

    /** Очистить очередь (остановка сервера, /reload). */
    public static void clear() {
        QUEUE.clear();
    }

    /**
     * Исполнить порцию задач. Вызывается в конце серверного тика.
     */
    public static void tick() {
        if (QUEUE.isEmpty()) {
            return;
        }
        int base = ConfigManager.get().getInt("performance.blocksPerTick");
        if (base <= 0) {
            base = 256;
        }
        int budget = Math.max(1, (int) Math.round(base * TpsGuard.budgetScale()));
        int executed = 0;
        while (executed < budget && !QUEUE.isEmpty()) {
            Runnable task = QUEUE.pollFirst();
            if (task == null) {
                break;
            }
            try {
                task.run();
            } catch (RuntimeException ex) {
                SolyankaMod.LOGGER.error("[Solyanka] Ошибка в отложенной задаче: {}", ex.toString());
            }
            executed++;
        }
    }
}
