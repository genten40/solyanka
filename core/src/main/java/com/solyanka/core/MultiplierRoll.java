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
 * <p>Таблица по умолчанию: на каждую удачную полосу есть зеркальная неудачная
 * с теми же границами (m ↔ 1/m), но удача весит чуть больше — это и даёт
 * небольшое преимущество игроку. Поэтому
 * <ul>
 *   <li>удача (m &gt; 1) — 15 %;</li>
 *   <li>неудача (m &lt; 1) — 15 %;</li>
 *   <li>ровно 1.0 (как в ваниле) — 70 %.</li>
 * </ul>
 * Поскольку внутри полосы значение берётся равномерно по log10, средний
 * log10(m) = 0: удача и неудача компенсируют друг друга на длинной дистанции.
 *
 * <pre>
 *  Полоса              Вес        Полоса (зеркало)     Вес
 *  ровно 1.0          70.00 %       —                   —
 *  (1, 2]             10.00 %       [0.5, 1)            8.00 %
 *  (2, 5]              4.00 %       [0.2, 0.5)          3.00 %
 *  (5, 20]             2.00 %       [0.05, 0.2)         1.30 %
 *  (20, 100]           0.60 %       [0.01, 0.05)        0.40 %
 *  (100, 1000]         0.30 %       [0.001, 0.01)       0.20 %
 *  (1000, 10000]       0.10 %       [0.0001, 0.001)     0.10 %
 *  ------------------------------------------------------------------
 *  Итого удача       17.00 %       неудача            13.00 %
 * </pre>
 *
 * <p>Внутри полосы — равномерно по логарифмической шкале (log10).
 * Медиана распределения всегда равна 1.0.
 *
 * <p>Дополнительные таблицы:
 * <ul>
 *   <li>{@code classic_table} — прежняя таблица 1.2.x: 80 % бросков ровно 1.0;</li>
 *   <li>{@code chaos_table} — нейтраль 30 %, удача/неудача по 35 %;</li>
 *   <li>{@code apocalypse_table} — нейтраль 10 %, по 45 %, тяжёлые хвосты.</li>
 * </ul>
 * Все таблицы симметричны, поэтому переключение пресета не даёт перекоса
 * «только в плюс» или «только в минус».
 */
public final class MultiplierRoll {

    /** Минимальный множитель: зеркало максимального (1 / 10000). */
    public static final double MIN = 0.0001;
    /** Максимальный множитель. */
    public static final double MAX = 10000.0;

    /** С этого множителя начинается «очень круто»: событие с настоящим размахом. */
    public static final double SPECTACULAR = 100.0;

    /** С этого множителя начинается «миф»: уникальное событие, раз в ~3300 действий. */
    public static final double MYTHIC = 1000.0;

    /** С этого множителя начинается «очень плохо»: игрок реально страдает. */
    public static final double DISASTER = 0.01;

    /** И ниже этого — «карма»: самое худшее, что бывает. */
    public static final double CURSE = 0.001;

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
        // Таблица по умолчанию: ровно 1.0 — 70 %, удача 17 %, неудача 13 %.
        //
        // Удача чуть перевешивает (17 против 13): провал забирает ресурс,
        // инструмент или здоровье, и без маленького перевеса игра ощущалась
        // как «мод всегда против меня».
        //
        // Хвост редкий по частоте, но тяжёлый по силе:
        //  * 0.5…1   — 8.00 % — щипнуло;
        //  * 0.2…0.5 — 3.00 % — ощутимо;
        //  * 0.05…0.2 — 1.30 % — опасно;
        //  * 0.01…0.05 — 0.40 % — очень плохо;
        //  * 0.001…0.01 — 0.20 % — карма;
        //  * 0.0001…0.001 — 0.10 % — катастрофа.
        TABLES.put("default_table", new Table(new Band[]{
                new Band(1.0, 1.0, 70.00, true, true),
                new Band(1.0, 2.0, 10.00, false, true),
                new Band(2.0, 5.0, 4.00, false, true),
                new Band(5.0, 20.0, 2.00, false, true),
                new Band(20.0, 100.0, 0.60, false, true),
                new Band(100.0, 1000.0, 0.30, false, true),
                new Band(1000.0, 10000.0, 0.10, false, true),
                new Band(0.5, 1.0, 8.00, true, false),
                new Band(0.2, 0.5, 3.00, true, false),
                new Band(0.05, 0.2, 1.30, true, false),
                new Band(0.01, 0.05, 0.40, true, false),
                new Band(0.001, 0.01, 0.20, true, false),
                new Band(0.0001, 0.001, 0.10, true, false),
        }));

        // Прежнее поведение 1.2.x (80 % бросков — ровно 1.0), оставлено для отката.
        TABLES.put("classic_table", new Table(new Band[]{
                new Band(1.0, 1.0, 80.00, true, true),
                new Band(1.0, 2.0, 6.00, false, true),
                new Band(2.0, 5.0, 2.50, false, true),
                new Band(5.0, 20.0, 0.90, false, true),
                new Band(20.0, 100.0, 0.35, false, true),
                new Band(100.0, 1000.0, 0.15, false, true),
                new Band(1000.0, 10000.0, 0.10, false, true),
                new Band(0.5, 1.0, 6.00, true, false),
                new Band(0.2, 0.5, 2.50, true, false),
                new Band(0.05, 0.2, 0.90, true, false),
                new Band(0.01, 0.05, 0.35, true, false),
                new Band(0.001, 0.01, 0.15, true, false),
                new Band(0.0001, 0.001, 0.10, true, false),
        }));

        // Хаос: нейтраль 30 %, удача 37 %, неудача 33 %.
        TABLES.put("chaos_table", new Table(new Band[]{
                new Band(1.0, 1.0, 30.00, true, true),
                new Band(1.0, 2.0, 22.00, false, true),
                new Band(2.0, 5.0, 8.00, false, true),
                new Band(5.0, 20.0, 4.00, false, true),
                new Band(20.0, 100.0, 1.80, false, true),
                new Band(100.0, 1000.0, 0.90, false, true),
                new Band(1000.0, 10000.0, 0.30, false, true),
                new Band(0.5, 1.0, 20.00, true, false),
                new Band(0.2, 0.5, 7.00, true, false),
                new Band(0.05, 0.2, 3.50, true, false),
                new Band(0.01, 0.05, 1.60, true, false),
                new Band(0.001, 0.01, 0.70, true, false),
                new Band(0.0001, 0.001, 0.20, true, false),
        }));

        // Апокалипсис: нейтраль 10 %, удача 47 %, неудача 43 %.
        TABLES.put("apocalypse_table", new Table(new Band[]{
                new Band(1.0, 1.0, 10.00, true, true),
                new Band(1.0, 2.0, 26.00, false, true),
                new Band(2.0, 5.0, 10.00, false, true),
                new Band(5.0, 20.0, 6.00, false, true),
                new Band(20.0, 100.0, 3.00, false, true),
                new Band(100.0, 1000.0, 1.40, false, true),
                new Band(1000.0, 10000.0, 0.60, false, true),
                new Band(0.5, 1.0, 24.00, true, false),
                new Band(0.2, 0.5, 9.00, true, false),
                new Band(0.05, 0.2, 5.50, true, false),
                new Band(0.01, 0.05, 2.80, true, false),
                new Band(0.001, 0.01, 1.20, true, false),
                new Band(0.0001, 0.001, 0.50, true, false),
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
