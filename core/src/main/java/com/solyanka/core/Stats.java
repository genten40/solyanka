package com.solyanka.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Статистика бросков для /solyanka stats (B3).
 */
public final class Stats {

    private static final AtomicLong totalRolls = new AtomicLong();
    private static final AtomicLong totalNonOne = new AtomicLong();
    private static final AtomicLong totalSuppressed = new AtomicLong();
    /** Фактические попадания: ровно 1.0 / больше / меньше — для проверки «70 %». */
    private static final AtomicLong exactlyOne = new AtomicLong();
    private static final AtomicLong aboveOne = new AtomicLong();
    private static final AtomicLong belowOne = new AtomicLong();
    /** Сколько раз сработала компенсация (неудача отзеркалена в удачу). */
    private static final AtomicLong pityCount = new AtomicLong();
    private static final Map<String, AtomicLong> perMechanic = new LinkedHashMap<>();
    private static final Map<MultiplierRoll.Tier, AtomicLong> perTier = new LinkedHashMap<>();

    private static volatile double maxSeen = 1.0;
    private static volatile double minSeen = 1.0;

    private Stats() {}

    public static void record(String mechanicId, double m) {
        totalRolls.incrementAndGet();
        if (m != 1.0) totalNonOne.incrementAndGet();
        if (m == 1.0) {
            exactlyOne.incrementAndGet();
        } else if (m > 1.0) {
            aboveOne.incrementAndGet();
        } else {
            belowOne.incrementAndGet();
        }
        perMechanic.computeIfAbsent(mechanicId, k -> new AtomicLong()).incrementAndGet();
        perTier.computeIfAbsent(MultiplierRoll.tierOf(m), k -> new AtomicLong()).incrementAndGet();
        synchronized (Stats.class) {
            if (m > maxSeen) maxSeen = m;
            if (m < minSeen) minSeen = m;
        }
    }

    /** Отметить срабатывание компенсации (pity). */
    public static void recordPity() {
        pityCount.incrementAndGet();
    }

    public static void recordSuppressed() {
        totalSuppressed.incrementAndGet();
    }

    public static long total() { return totalRolls.get(); }
    public static long nonOne() { return totalNonOne.get(); }
    public static long suppressed() { return totalSuppressed.get(); }

    /** Сколько бросков дали ровно 1.0. */
    public static long exactlyOne() { return exactlyOne.get(); }

    /** Сколько бросков дали m &gt; 1. */
    public static long aboveOne() { return aboveOne.get(); }

    /** Сколько бросков дали m &lt; 1. */
    public static long belowOne() { return belowOne.get(); }

    /** Фактическая доля «ровно 1.0» в процентах (0 — бросков ещё не было). */
    public static double neutralPercent() {
        long total = totalRolls.get();
        return total <= 0 ? 0.0 : exactlyOne.get() * 100.0 / total;
    }
    /**
     * Сколько раз компенсация превратила неудачу в удачу.
     *
     * <p>Из-за неё фактическая доля «меньше 1» на сервере ниже табличной:
     * серия из трёх провалов заканчивается удачей. «Ровно 1×» это не меняет —
     * поэтому 70 % остаются 70 %.
     */
    public static long pity() { return pityCount.get(); }

    public static double maxSeen() { return maxSeen; }
    public static double minSeen() { return minSeen; }

    public static Map<String, Long> perMechanic() {
        Map<String, Long> out = new LinkedHashMap<>();
        perMechanic.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }

    public static Map<String, Long> perTier() {
        Map<String, Long> out = new LinkedHashMap<>();
        perTier.forEach((k, v) -> out.put(k.name(), v.get()));
        return out;
    }

    public static void reset() {
        totalRolls.set(0);
        totalNonOne.set(0);
        totalSuppressed.set(0);
        exactlyOne.set(0);
        aboveOne.set(0);
        belowOne.set(0);
        pityCount.set(0);
        perMechanic.clear();
        perTier.clear();
        maxSeen = 1.0;
        minSeen = 1.0;
    }
}
