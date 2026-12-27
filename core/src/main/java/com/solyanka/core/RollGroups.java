package com.solyanka.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Группы множителей: одна физическая акция — один бросок.
 *
 * <p>Проблема, которую решает класс: на одно нажатие левой кнопки мыши срабатывало
 * несколько механик сразу (копание, дроп, опыт, скорость добычи), каждая бросала
 * свой множитель. В Actionbar прилетало 3–4 сообщения, а эффект получался
 * «сборной солянкой» из разных чисел. Теперь механики одного действия делят
 * <b>один</b> множитель: первая сработавшая бросает, остальные используют её
 * результат в пределах {@code multiplier.actionRollTicks} тиков.
 *
 * <p>Группируются только те механики, которые действительно запускаются одним
 * действием игрока; всё остальное ({@code C-11}, {@code C-19}, {@code C-27}…)
 * остаётся самостоятельным.
 */
public final class RollGroups {

    /** Префикс ключа группы: остальные механики живут в своей «личной» группе. */
    private static final String SELF = "self:";

    private static final Map<String, String> GROUPS = new LinkedHashMap<>();

    static {
        // Левая кнопка по блоку: ломаем → дроп → опыт → ускорение добычи.
        group("mine", "C-01", "C-02", "C-07", "C-12");
        // Левая кнопка по мобу: урон и крит.
        group("attack", "C-03", "C-13");
        // Костная мука и рост растений.
        group("grow", "C-09", "C-30");
        // Копание/постройка вёдрами и блоками — отдельное действие, но щедрость одна.
        group("place", "C-05", "C-31");
    }

    private RollGroups() {
    }

    private static void group(String name, String... mechanicIds) {
        for (String id : mechanicIds) {
            GROUPS.put(id, name);
        }
    }

    /**
     * Группа механики. Механики вне таблицы получают собственную группу,
     * то есть ведут себя как раньше (свой бросок на своё действие).
     */
    public static String groupOf(String mechanicId) {
        String group = GROUPS.get(mechanicId);
        return group != null ? group : SELF + mechanicId;
    }

    /** Человеческое название группы (для отладки и статистики). */
    public static String displayName(String group) {
        if (group.startsWith(SELF)) {
            return group.substring(SELF.length());
        }
        return switch (group) {
            case "mine" -> "копание";
            case "attack" -> "атака";
            case "grow" -> "рост";
            case "place" -> "постройка";
            default -> group;
        };
    }

    /** Все группы (для тестов и команды {@code /solyanka groups}). */
    public static Map<String, String> all() {
        return Map.copyOf(GROUPS);
    }
}
