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
    private static final Map<String, AtomicLong> perMechanic = new LinkedHashMap<>();
    private static final Map<MultiplierRoll.Tier, AtomicLong> perTier = new LinkedHashMap<>();

    private static volatile double maxSeen = 1.0;
    private static volatile double minSeen = 1.0;

    private Stats() {}

    public static void record(String mechanicId, double m) {
        totalRolls.incrementAndGet();
        if (m != 1.0) totalNonOne.incrementAndGet();
        perMechanic.computeIfAbsent(mechanicId, k -> new AtomicLong()).incrementAndGet();
        perTier.computeIfAbsent(MultiplierRoll.tierOf(m), k -> new AtomicLong()).incrementAndGet();
        synchronized (Stats.class) {
            if (m > maxSeen) maxSeen = m;
            if (m < minSeen) minSeen = m;
        }
    }

    public static void recordSuppressed() {
        totalSuppressed.incrementAndGet();
    }

    public static long total() { return totalRolls.get(); }
    public static long nonOne() { return totalNonOne.get(); }
    public static long suppressed() { return totalSuppressed.get(); }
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
        perMechanic.clear();
        perTier.clear();
        maxSeen = 1.0;
        minSeen = 1.0;
    }
}
