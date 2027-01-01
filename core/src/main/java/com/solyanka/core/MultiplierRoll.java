package com.solyanka.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.util.math.random.Random;

/**
 * Ядро системы множителей («Иксы») — модуль B1 из ТЗ.
 *
 * <h2>Равный баланс удачи и неудачи</h2>
 *
 * <p>Таблица по умолчанию — <b>симметричная</b>: на каждую удачную полосу есть
 * такая же по весу зеркальная неудачная (m ↔ 1/m). Поэтому
 * <ul>
 *   <li>удача (m &gt; 1) — 45 %;</li>
 *   <li>неудача (m &lt; 1) — 45 %;</li>
 *   <li>ровно 1.0 (как в ваниле) — 10 %.</li>
 * </ul>
 * Поскольку внутри полосы значение берётся равномерно по log10, средний
 * log10(m) = 0: удача и неудача компенсируют друг друга на длинной дистанции.
 *
 * <pre>
 *  Полоса              Вес        Полоса (зеркало)     Вес
 *  ровно 1.0          10.00 %       —                   —
 *  (1, 2]             15.00 %       [0.5, 1)           15.00 %
 *  (2, 4]             10.00 %       [0.25, 0.5)        10.00 %
 *  (4, 10]             8.00 %       [0.1, 0.25)         8.00 %
 *  (10, 30]            5.00 %       [1/30, 0.1)         5.00 %
 *  (30, 100]           3.50 %       [0.01, 1/30)        3.50 %
 *  (100, 1000]         2.50 %       [0.001, 0.01)       2.50 %
 *  (1000, 10000]       1.00 %       [0.0001, 0.001)     1.00 %
 *  ------------------------------------------------------------------
 *  Итого удача       45.00 %       неудача            45.00 %
 * </pre>
 *
 * <p>Внутри полосы — равномерно по логарифмической шкале (log10).
 * Медиана распределения всегда равна 1.0.
 *
 * <p>Дополнительные таблицы:
 * <ul>
 *   <li>{@code classic_table} — прежняя таблица 1.2.x: 80 % бросков ровно 1.0;</li>
 *   <li>{@code chaos_table} — реже нейтраль (6 %), удача/неудача по 47 %;</li>
 *   <li>{@code apocalypse_table} — почти без нейтрали (2 %), по 49 %, тяжёлые хвосты.</li>
 * </ul>
 * Все таблицы симметричны, поэтому переключение пресета не даёт перекоса
 * «только в плюс» или «только в минус».
 */
public final class MultiplierRoll {

    /** Минимальный множитель: зеркало максимального (1 / 10000). */
    public static final double MIN = 0.0001;
    /** Максимальный множитель. */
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
        // Симметричная таблица по умолчанию: удача 45 %, неудача 45 %, ровно 1.0 — 10 %.
        TABLES.put("default_table", new Table(new Band[]{
                new Band(1.0, 1.0, 10.00, true, true),          // ровно 1.0 — каждый десятый бросок
                new Band(1.0, 2.0, 15.00, false, true),         // удача: мелочь
                new Band(2.0, 4.0, 10.00, false, true),
                new Band(4.0, 10.0, 8.00, false, true),
                new Band(10.0, 30.0, 5.00, false, true),
                new Band(30.0, 100.0, 3.50, false, true),
                new Band(100.0, 1000.0, 2.50, false, true),
                new Band(1000.0, 10000.0, 1.00, false, true),   // джекпот
                new Band(0.5, 1.0, 15.00, true, false),         // неудача: мелочь (зеркало (1, 2])
                new Band(0.25, 0.5, 10.00, true, false),
                new Band(0.1, 0.25, 8.00, true, false),
                new Band(0.0333333, 0.1, 5.00, true, false),
                new Band(0.01, 0.0333333, 3.50, true, false),
                new Band(0.001, 0.01, 2.50, true, false),
                new Band(0.0001, 0.001, 1.00, true, false)      // провал (зеркало джекпота)
        }));

        // Прежнее поведение 1.2.x: 4 броска из 5 — ровно 1.0.
        TABLES.put("classic_table", new Table(new Band[]{
                new Band(1.0, 1.0, 80.00, true, true),
                new Band(1.0, 2.0, 7.50, false, true),
                new Band(0.5, 1.0, 6.00, true, false),
                new Band(2.0, 5.0, 2.50, false, true),
                new Band(0.2, 0.5, 2.00, true, false),
                new Band(5.0, 20.0, 0.85, false, true),
                new Band(0.05, 0.2, 0.65, true, false),
                new Band(20.0, 100.0, 0.25, false, true),
                new Band(0.01, 0.05, 0.18, true, false),
                new Band(100.0, 1000.0, 0.06, false, true),
                new Band(1000.0, 10000.0, 0.01, false, true)
        }));

        // Хаос: нейтраль 6 %, удача 47 %, неудача 47 %.
        TABLES.put("chaos_table", new Table(new Band[]{
                new Band(1.0, 1.0, 6.00, true, true),
                new Band(1.0, 2.0, 14.00, false, true),
                new Band(2.0, 4.0, 12.00, false, true),
                new Band(4.0, 10.0, 9.00, false, true),
                new Band(10.0, 30.0, 6.00, false, true),
                new Band(30.0, 100.0, 3.50, false, true),
                new Band(100.0, 1000.0, 2.00, false, true),
                new Band(1000.0, 10000.0, 0.50, false, true),
                new Band(0.5, 1.0, 14.00, true, false),
                new Band(0.25, 0.5, 12.00, true, false),
                new Band(0.1, 0.25, 9.00, true, false),
                new Band(0.0333333, 0.1, 6.00, true, false),
                new Band(0.01, 0.0333333, 3.50, true, false),
                new Band(0.001, 0.01, 2.00, true, false),
                new Band(0.0001, 0.001, 0.50, true, false)
        }));

        // Апокалипсис: нейтраль 2 %, удача 49 %, неудача 49 %, тяжёлые хвосты.
        TABLES.put("apocalypse_table", new Table(new Band[]{
                new Band(1.0, 1.0, 2.00, true, true),
                new Band(1.0, 2.0, 12.00, false, true),
                new Band(2.0, 4.0, 11.00, false, true),
                new Band(4.0, 10.0, 10.00, false, true),
                new Band(10.0, 30.0, 8.00, false, true),
                new Band(30.0, 100.0, 5.00, false, true),
                new Band(100.0, 1000.0, 2.50, false, true),
                new Band(1000.0, 10000.0, 0.50, false, true),
                new Band(0.5, 1.0, 12.00, true, false),
                new Band(0.25, 0.5, 11.00, true, false),
                new Band(0.1, 0.25, 10.00, true, false),
                new Band(0.0333333, 0.1, 8.00, true, false),
                new Band(0.01, 0.0333333, 5.00, true, false),
                new Band(0.001, 0.01, 2.50, true, false),
                new Band(0.0001, 0.001, 0.50, true, false)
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

    /** Сводка по таблице: сколько процентов удачи, неудачи и нейтрали. */
    public record Balance(String table, double luck, double unluck, double neutral, int bands) {
        /** Перекос в сторону удачи или неудачи (в процентах). */
        public double skew() {
            return luck - unluck;
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT,
                    "%s: удача %.2f %%, неудача %.2f %%, ровно 1x %.2f %%",
                    table, luck, unluck, neutral);
        }
    }

    /** Сводка по таблице по имени (неизвестное имя — таблица по умолчанию). */
    public static Balance balanceOf(String tableName) {
        Table table = TABLES.get(tableName == null ? "default_table" : tableName.toLowerCase(Locale.ROOT));
        if (table == null) {
            table = TABLES.get("default_table");
        }
        double luck = 0.0;
        double unluck = 0.0;
        double neutral = 0.0;
        for (Band band : table.bands) {
            if (band.isPoint() && band.lo() == 1.0) {
                neutral += band.weight();
            } else if (band.lo() >= 1.0) {
                luck += band.weight();
            } else {
                unluck += band.weight();
            }
        }
        return new Balance(tableName, luck, unluck, neutral, table.bands.length);
    }

    /** Сводка по таблице по умолчанию. */
    public static Balance defaultBalance() {
        return balanceOf("default_table");
    }

    /** Вероятность получить m не меньше указанного порога (порог = граница полосы). */
    public static double chanceAtLeast(String tableName, double threshold) {
        Table table = TABLES.get(tableName == null ? "default_table" : tableName.toLowerCase(Locale.ROOT));
        if (table == null) {
            table = TABLES.get("default_table");
        }
        double sum = 0.0;
        for (Band band : table.bands) {
            if (band.lo() >= threshold && !(band.isPoint() && band.lo() == 1.0)) {
                sum += band.weight();
            }
        }
        return sum;
    }

    /** Вероятность получить m меньше указанного порога (порог = граница полосы). */
    public static double chanceBelow(String tableName, double threshold) {
        Table table = TABLES.get(tableName == null ? "default_table" : tableName.toLowerCase(Locale.ROOT));
        if (table == null) {
            table = TABLES.get("default_table");
        }
        double sum = 0.0;
        for (Band band : table.bands) {
            if (band.hi() <= threshold && band.lo() < 1.0) {
                sum += band.weight();
            }
        }
        return sum;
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
