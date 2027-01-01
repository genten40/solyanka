package com.solyanka.core;

/**
 * Кривая силы множителя — единый закон роста для всех «объёмных» эффектов.
 *
 * <p>Проблема, которую решает класс: раньше каждая механика считала размер
 * по-своему ({@code 8·log10(m)}, {@code 3·log10(m)}, {@code round(m)}), и все
 * упирались в свои потолки. Из-за этого 1000× и 10000× выглядели одинаково:
 * пучок стрел замирал на 32, радиус взрыва — на 8, сфера копки — на 10.
 *
 * <p>Теперь сила задаётся <b>якорями на порядках</b> — что должно быть на 10×,
 * 100×, 1000× и 10000× — и интерполируется в логарифмическом масштабе.
 * Требование игрока («100× должно ощущаться как раньше 10000×, а 1000× и
 * 10000× — ещё на порядок выше») выполняется тем, что якорь на 100× равен
 * прежнему максимуму, а якоря выше него — крупнее прежнего максимума.
 *
 * <p>Масштаб: {@code level(1) = 0}, {@code level(10) = 1}, {@code level(100) = 2},
 * {@code level(1000) = 3}, {@code level(10000) = 4}. Ниже 10× значение растёт
 * пропорционально порядку (1× — ноль, 3× — примерно треть якоря 10×), выше
 * 10000× — держится на последнем якоре.
 */
public final class Power {

    /** Порядок множителя: 1× → 0, 10× → 1, 100× → 2, 1000× → 3, 10000× → 4. */
    public static double level(double m) {
        return Math.log10(Math.max(1.0, m));
    }

    /**
     * Значение по якорям на 10× / 100× / 1000× / 10000×.
     *
     * @param m       выпавший множитель
     * @param at10    значение на 10× (и линейная доля ниже — до нуля на 1×)
     * @param at100   значение на 100×
     * @param at1000  значение на 1000×
     * @param at10000 значение на 10000× (и потолок выше)
     */
    public static double curve(double m, double at10, double at100, double at1000, double at10000) {
        double level = level(m);
        if (level <= 0.0) {
            return 0.0;
        }
        if (level >= 4.0) {
            return at10000;
        }
        double[] anchors = {0.0, at10, at100, at1000, at10000};
        int lower = (int) Math.floor(level);
        double t = level - lower;
        return anchors[lower] + (anchors[lower + 1] - anchors[lower]) * t;
    }

    /** То же, но целым числом и не меньше {@code min}. */
    public static int curveInt(double m, double at10, double at100, double at1000,
                               double at10000, int min) {
        return Math.max(min, (int) Math.round(curve(m, at10, at100, at1000, at10000)));
    }

    /** Ограничить значение сверху потолком из конфига (потолок может быть 0 — «без предела»). */
    public static double cap(double value, double limit) {
        return limit <= 0.0 ? value : Math.min(value, limit);
    }

    private Power() {
    }
}
