package com.solyanka.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.math.random.Random;

/**
 * Ядро системы множителей («Иксы») — модуль B1 из ТЗ.
 *
 * Таблица весов по умолчанию (сумма = 100.0%):
 *   Ровно 1.0        75.00%
 *   (1, 2]            9.38%
 *   [0.5, 1)          7.50%
 *   (2, 5]            3.13%
 *   [0.2, 0.5)        2.50%
 *   (5, 20]           1.06%
 *   [0.05, 0.2)       0.81%
 *   (20, 100]         0.31%
 *   [0.01, 0.05)      0.25%
 *   (100, 1000]      0.056%
 *   (1000, 10000]   0.006%
 *
 * Внутри диапазона — равномерно по логарифмической шкале (log10).
 * Медиана всегда равна 1.0.
 *
 * Дополнительно поддерживаются таблицы пресетов chaos_table и apocalypse_table
 * (ТЗ, раздел 9: «chaos — с увеличенными капами», «apocalypse — частые
 * экстремальные множители»).
 */
public final class MultiplierRoll {

    public static final double MIN = 0.01;
    public static final double MAX = 10000.0;

    /** Полоса таблицы весов. */
    private record Band(double lo, double hi, double weight, boolean loInclusive, boolean hiInclusive) {

        boolean isPoint() {
            return lo == hi;
        }

        /** Логарифмически равномерная выборка внутри полосы. */
        double sample(Random random) {
            if (isPoint()) {
                return lo;
            }
            double logLo = Math.log10(lo);
            double logHi = Math.log10(hi);
            double value = Math.pow(10.0, logLo + random.nextDouble() * (logHi - logLo));
            if (!loInclusive && value <= lo) {
                value = Math.nextUp(lo);
            }
            if (!hiInclusive && value >= hi) {
                value = Math.nextDown(hi);
            }
            return Math.min(Math.max(value, MIN), MAX);
        }
    }

    /** Таблица весов: имя + полосы. */
    private static final class Table {
        final Band[] bands;
        final double total;

        Table(Band[] bands) {
            this.bands = bands;
            double sum = 0.0;
            for (Band band : bands) {
                sum += band.weight();
            }
            this.total = sum;
        }
    }

    private static final Map<String, Table> TABLES = new LinkedHashMap<>();

    static {
        TABLES.put("default_table", new Table(new Band[]{
                new Band(1.0, 1.0, 75.00, true, true),       // ровно 1.0 — чаще всего
                new Band(1.0, 2.0, 9.375, false, true),      // (1, 2]
                new Band(0.5, 1.0, 7.50, true, false),       // [0.5, 1)
                new Band(2.0, 5.0, 3.125, false, true),      // (2, 5]
                new Band(0.2, 0.5, 2.50, true, false),       // [0.2, 0.5)
                new Band(5.0, 20.0, 1.0625, false, true),    // (5, 20]
                new Band(0.05, 0.2, 0.8125, true, false),    // [0.05, 0.2)
                new Band(20.0, 100.0, 0.3125, false, true),  // (20, 100]
                new Band(0.01, 0.05, 0.25, true, false),     // [0.01, 0.05)
                new Band(100.0, 1000.0, 0.05625, false, true),  // (100, 1000]
                new Band(1000.0, 10000.0, 0.00625, false, true) // (1000, 10000]
        }));

        TABLES.put("chaos_table", new Table(new Band[]{
                new Band(1.0, 1.0, 25.00, true, true),
                new Band(1.0, 2.0, 20.00, false, true),
                new Band(0.5, 1.0, 15.00, true, false),
                new Band(2.0, 5.0, 12.00, false, true),
                new Band(0.2, 0.5, 8.00, true, false),
                new Band(5.0, 20.0, 7.00, false, true),
                new Band(0.05, 0.2, 5.00, true, false),
                new Band(20.0, 100.0, 4.00, false, true),
                new Band(0.01, 0.05, 2.00, true, false),
                new Band(100.0, 1000.0, 1.50, false, true),
                new Band(1000.0, 10000.0, 0.50, false, true)
        }));

        TABLES.put("apocalypse_table", new Table(new Band[]{
                new Band(1.0, 1.0, 12.00, true, true),
                new Band(1.0, 2.0, 18.00, false, true),
                new Band(0.5, 1.0, 10.00, true, false),
                new Band(2.0, 5.0, 15.00, false, true),
                new Band(0.2, 0.5, 6.00, true, false),
                new Band(5.0, 20.0, 14.00, false, true),
                new Band(0.05, 0.2, 4.00, true, false),
                new Band(20.0, 100.0, 10.00, false, true),
                new Band(0.01, 0.05, 2.00, true, false),
                new Band(100.0, 1000.0, 7.00, false, true),
                new Band(1000.0, 10000.0, 2.00, false, true)
        }));
    }

    private MultiplierRoll() {
    }

    /** Имена доступных таблиц (для команд и конфига). */
    public static List<String> tableNames() {
        return List.copyOf(TABLES.keySet());
    }

    /** Суммарный вес таблицы по умолчанию (для тестов/статистики). */
    public static double totalWeight() {
        return TABLES.get("default_table").total;
    }

    /** Основной бросок по таблице по умолчанию. */
    public static double roll(Random random) {
        return roll(random, "default_table");
    }

    /**
     * Бросок по указанной таблице весов.
     * Алгоритм из ТЗ: r ∈ [0, сумма весов); последовательно вычитаем вес полосы;
     * если r ≤ 0 — выбрана эта полоса; внутри полосы — log10-равномерно.
     */
    public static double roll(Random random, String tableName) {
        Table table = TABLES.get(tableName == null ? "default_table" : tableName.toLowerCase(Locale.ROOT));
        if (table == null) {
            table = TABLES.get("default_table");
        }
        double r = random.nextDouble() * table.total;
        for (Band band : table.bands) {
            r -= band.weight();
            if (r <= 0.0) {
                return band.sample(random);
            }
        }
        return 1.0;
    }

    /** Тир множителя — используется для цвета Actionbar и звука. */
    public static Tier tierOf(double m) {
        if (m == 1.0) {
            return Tier.NORMAL;
        }
        double deviation = m >= 1.0 ? m : 1.0 / Math.max(m, 1e-6);
        if (deviation < 2.0) {
            return Tier.MINOR;
        }
        if (deviation < 5.0) {
            return Tier.NOTABLE;
        }
        if (deviation < 20.0) {
            return Tier.RARE;
        }
        if (deviation < 100.0) {
            return Tier.EPIC;
        }
        if (deviation < 1000.0) {
            return Tier.LEGENDARY;
        }
        return Tier.MYTHIC;
    }

    /** Тиры множителя. */
    public enum Tier {
        NORMAL,
        MINOR,
        NOTABLE,
        RARE,
        EPIC,
        LEGENDARY,
        MYTHIC
    }

    /** Формат «x128», «x0.5», «x0.0123» и т.п. */
    public static String format(double m) {
        if (m == Math.rint(m) && Math.abs(m) < 1e15) {
            return "x" + (long) m;
        }
        if (m >= 100.0) {
            return "x" + Math.round(m);
        }
        if (m >= 10.0) {
            return "x" + String.format(Locale.ROOT, "%.1f", m);
        }
        if (m >= 1.0) {
            return "x" + String.format(Locale.ROOT, "%.2f", m);
        }
        if (m >= 0.1) {
            return "x" + String.format(Locale.ROOT, "%.2f", m);
        }
        return "x" + String.format(Locale.ROOT, "%.4f", m);
    }
}
