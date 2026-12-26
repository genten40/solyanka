package com.solyanka.core;

import com.solyanka.config.ConfigManager;

/**
 * TPS-Guard (ТЗ, раздел «Производительность и безопасность»).
 *
 * Измеряет длительность серверных тиков и при падении TPS ниже порога
 * (по умолчанию 18) уменьшает бюджеты массовых операций и умного ИИ.
 */
public final class TpsGuard {

    private static final double NANOS_PER_MILLI = 1_000_000.0;

    private static long tickStartNanos;
    private static double averageMspt = 50.0;
    private static double lastMspt = 50.0;
    private static int sampleCount;

    private TpsGuard() {
    }

    /** Начало серверного тика. */
    public static void onTickStart() {
        tickStartNanos = System.nanoTime();
    }

    /** Конец серверного тика: обновляем скользящее среднее. */
    public static void onTickEnd() {
        if (tickStartNanos == 0L) {
            return;
        }
        double mspt = (System.nanoTime() - tickStartNanos) / NANOS_PER_MILLI;
        tickStartNanos = 0L;
        lastMspt = mspt;
        // Экспоненциальное сглаживание: быстрее реагируем на просадки.
        if (sampleCount < 20) {
            averageMspt = (averageMspt * sampleCount + mspt) / (sampleCount + 1);
            sampleCount++;
        } else {
            averageMspt = averageMspt * 0.9 + mspt * 0.1;
        }
    }

    /** Среднее время тика в миллисекундах. */
    public static double averageMspt() {
        return averageMspt;
    }

    /** Последнее измеренное время тика. */
    public static double lastMspt() {
        return lastMspt;
    }

    /** Оценка TPS по среднему MSPT. */
    public static double estimatedTps() {
        double mspt = Math.max(averageMspt, 1.0);
        return Math.min(20.0, 1000.0 / mspt);
    }

    /** Находится ли сервер в «просадке» (TPS ниже порога из конфига). */
    public static boolean isLagging() {
        if (!ConfigManager.get().getBool("performance.tpsGuard")) {
            return false;
        }
        double threshold = ConfigManager.get().getDouble("performance.tpsGuardThreshold");
        if (threshold <= 0.0) {
            threshold = 18.0;
        }
        return estimatedTps() < threshold;
    }

    /**
     * Масштаб бюджетов: 1.0 в норме, 0.5 при просадке, 0.25 при сильной просадке.
     * Используется очередью блоков и умным ИИ.
     */
    public static double budgetScale() {
        if (!isLagging()) {
            return 1.0;
        }
        double tps = estimatedTps();
        if (tps < 12.0) {
            return 0.25;
        }
        return 0.5;
    }

    /** Сброс измерений при старте сервера. */
    public static void reset() {
        averageMspt = 50.0;
        lastMspt = 50.0;
        sampleCount = 0;
        tickStartNanos = 0L;
    }
}
