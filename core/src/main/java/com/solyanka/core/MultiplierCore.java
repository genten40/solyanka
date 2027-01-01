package com.solyanka.core;

import com.solyanka.config.ConfigManager;
import com.solyanka.net.SolyankaNetworking;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;


/**
 * Центральное ядро системы множителей («Иксы»), модуль B из ТЗ.
 *
 * Задачи класса:
 *  1) выдать множитель m для конкретной механики с учётом всех условий
 *     (главный выключатель, включённость механики, запрет рекурсии);
 *  2) зафиксировать результат в статистике (/solyanka stats);
 *  3) показать игроку сообщение в Actionbar и проиграть звук при m != 1.0.
 *
 * Правила из ТЗ (B2):
 *  - множитель применяется только к действиям игрока;
 *  - рекурсия запрещена: внутренние действия, вызванные множителем, не дают
 *    новых бросков (см. {@link RollContext#isProcessing()});
 *  - при m == 1.0 поведение полностью ванильное, без сообщений и звуков.
 */
public final class MultiplierCore {

    /** Резервный генератор для вызовов без игрока (команда /solyanka roll, тесты). */
    private static final net.minecraft.util.math.random.Random FALLBACK_RANDOM =
            net.minecraft.util.math.random.Random.create();

    /**
     * Общий множитель на действие: {@code UUID игрока -> группа -> (значение, тик)}.
     * Очищается при выходе игрока и остановке сервера.
     */
    private static final Map<UUID, Map<String, SharedRoll>> SHARED = new HashMap<>();

    /**
     * Серии неудач: {@code UUID игрока -> группа -> сколько неудач подряд}.
     * Нужны для компенсации (см. {@code multiplier.pityEnabled}).
     */
    private static final Map<UUID, Map<String, Integer>> BAD_STREAK = new HashMap<>();

    /** Запомненный множитель действия. */
    private record SharedRoll(double value, long tick) {
    }

    private MultiplierCore() {
    }

    // ------------------------------------------------------------------
    // Проверки доступности
    // ------------------------------------------------------------------

    /** Включён ли мод целиком (master). */
    public static boolean isMasterEnabled() {
        return ConfigManager.get().getBool("master");
    }

    /** Включена ли конкретная механика (master + конфиг + runtime-toggle). */
    public static boolean isMechanicEnabled(String mechanicId) {
        if (!isMasterEnabled()) {
            return false;
        }
        Mechanic mechanic = MechanicRegistry.byId(mechanicId);
        return mechanic != null && mechanic.isEnabled();
    }

    /**
     * Можно ли сейчас выдать множитель этому игроку:
     *  - игрок должен существовать;
     *  - не должно быть активной внутренней обработки (запрет рекурсии).
     */
    public static boolean canRoll(ServerPlayerEntity player) {
        if (player == null || player.isRemoved()) {
            return false;
        }
        return !RollContext.isProcessing();
    }

    // ------------------------------------------------------------------
    // Основной бросок
    // ------------------------------------------------------------------

    /**
     * Бросок множителя для действия игрока.
     *
     * @param player      игрок, совершивший действие (обязателен)
     * @param mechanicId  идентификатор механики, например "C-01"
     * @return множитель m ∈ [0.0001, 10000] либо строго 1.0, если бросок
     *         запрещён (мод/механика выключены, рекурсия)
     */
    public static double roll(ServerPlayerEntity player, String mechanicId) {
        return roll(player, mechanicId, true);
    }

    /**
     * Бросок множителя с управлением уведомлением.
     *
     * @param notify показывать ли Actionbar/звук при m != 1.0
     */
    public static double roll(ServerPlayerEntity player, String mechanicId, boolean notify) {
        if (!isMechanicEnabled(mechanicId)) {
            return 1.0;
        }
        if (!canRoll(player)) {
            Stats.recordSuppressed();
            return 1.0;
        }
        // Приёмочное тестирование: администратор может задать множитель вручную
        // (/solyanka force <механика> <значение> [секунды]).
        double forced = forcedValue(player, mechanicId);
        if (forced > 0.0) {
            Stats.record(mechanicId, forced);
            RollLog.record(player, mechanicId, forced, true);
            if (notify) {
                Karma.react(player, forced);
                ActionbarNotifier.notify(player, mechanicId, forced);
            }
            return forced;
        }

        // Один множитель на действие: механики одной группы (копание, атака…)
        // делят результат первого броска, чтобы не выдавать игроку 3–4 разных числа
        // за одно нажатие (см. RollGroups).
        // Общий бросок НЕОТКЛЮЧАЕМ: одно действие — одно число.
        String group = RollGroups.groupOf(mechanicId);
        long now = player.getWorld().getTime();
        Map<String, SharedRoll> perPlayer = SHARED.computeIfAbsent(player.getUuid(), key -> new HashMap<>());
        SharedRoll cached = perPlayer.get(group);
        int ttl = Math.max(1, ConfigManager.get().getInt("multiplier.actionRollTicks"));
        if (cached != null && now - cached.tick() <= ttl) {
            Stats.record(mechanicId, cached.value());
            return cached.value();
        }

        double m = MultiplierRoll.roll(player.getRandom(), weightsTable());
        m = applyPity(player, group, m);
        Stats.record(mechanicId, m);
        // История хранит и «скучные» броски ровно 1.0 — иначе игроку кажется,
        // что единица не выпадает никогда (см. /solyanka last).
        RollLog.record(player, mechanicId, m, false);
        perPlayer.put(group, new SharedRoll(m, now));
        if (m != 1.0 && notify) {
            // Крайние значения — событие: 100x/1000x «очень круто»,
            // 0.01x/0.001x «очень плохо» (см. Karma).
            Karma.react(player, m);
            ActionbarNotifier.notify(player, mechanicId, m);
        }
        return m;
    }

    /**
     * Компенсация неудач: если игроку несколько бросков подряд не везло,
     * следующий бросок «отзеркаливается» (m -> 1/m) и становится удачным.
     *
     * <p>Зачем: таблица симметрична (удача 45 % / неудача 45 %), но короткая
     * серия из трёх провалов подряд воспринимается как поломка. Компенсация
     * сохраняет общий баланс на длинной дистанции и убирает ощущение
     * «мод всегда мешает».
     *
     * <p>Отключается ключом {@code multiplier.pityEnabled = false}.
     */
    private static double applyPity(ServerPlayerEntity player, String group, double m) {
        if (!ConfigManager.get().getBool("multiplier.pityEnabled")) {
            return m;
        }
        if (m == 1.0) {
            return m;
        }
        Map<String, Integer> streaks = BAD_STREAK.computeIfAbsent(player.getUuid(), key -> new HashMap<>());
        if (m > 1.0) {
            streaks.put(group, 0);
            return m;
        }
        int limit = Math.max(1, ConfigManager.get().getInt("multiplier.pityStreak"));
        int streak = streaks.merge(group, 1, Integer::sum);
        if (streak < limit) {
            return m;
        }
        // Серия набралась — отзеркаливаем неудачу в удачу того же порядка.
        streaks.put(group, 0);
        Stats.recordPity();
        double mirrored = 1.0 / Math.max(m, MultiplierRoll.MIN);
        return Math.max(1.05, Math.min(mirrored, MultiplierRoll.MAX));
    }

    /** Забыть множители действия игрока (выход с сервера). */
    public static void clearShared(ServerPlayerEntity player) {
        if (player != null) {
            SHARED.remove(player.getUuid());
            BAD_STREAK.remove(player.getUuid());
            Karma.forget(player.getUuid());
            Mishap.forget(player.getUuid());
            // История бросков НЕ чистится при выходе: игрок как раз после
            // перезахода чаще всего и спрашивает «а что вообще выпадало».
            // Она переживёт релог и очистится при остановке сервера.
        }
    }

    /** Забыть все множители действий (остановка сервера). */
    public static void clearAllShared() {
        SHARED.clear();
        BAD_STREAK.clear();
    }

    /** Текущий общий множитель действия (для отладки: 0 — нет). */
    public static double sharedValue(ServerPlayerEntity player, String mechanicId) {
        if (player == null) {
            return 0.0;
        }
        Map<String, SharedRoll> perPlayer = SHARED.get(player.getUuid());
        if (perPlayer == null) {
            return 0.0;
        }
        SharedRoll roll = perPlayer.get(RollGroups.groupOf(mechanicId));
        return roll == null ? 0.0 : roll.value();
    }

    // ------------------------------------------------------------------
    // Принудительный множитель (только для приёмочных тестов)
    // ------------------------------------------------------------------

    /** Префикс ключа в {@link PlayerState}. */
    private static final String FORCE_PREFIX = "force:";

    /** Задать принудительный множитель для механики на N тиков. */
    public static void force(ServerPlayerEntity player, String mechanicId, double value, int ticks) {
        PlayerState.set(player, FORCE_PREFIX + mechanicId,
                Math.max(MultiplierRoll.MIN, Math.min(value, MultiplierRoll.MAX)),
                Math.max(1, ticks));
    }

    /** Снять принудительный множитель. */
    public static void clearForce(ServerPlayerEntity player, String mechanicId) {
        PlayerState.remove(player, FORCE_PREFIX + mechanicId);
    }

    /** Снять все принудительные множители игрока. */
    public static void clearAllForces(ServerPlayerEntity player) {
        for (String id : com.solyanka.registry.MechanicRegistry.ids()) {
            PlayerState.remove(player, FORCE_PREFIX + id);
        }
    }

    /** Текущий принудительный множитель (0 — не задан). */
    public static double forcedValue(ServerPlayerEntity player, String mechanicId) {
        return PlayerState.get(player, FORCE_PREFIX + mechanicId);
    }

    /**
     * Бросок без контекста игрока — используется служебно (например,
     * тестовым броском из консоли). Уведомления не отправляются.
     */
    public static double basicRoll(String mechanicId) {
        if (!isMechanicEnabled(mechanicId)) {
            return 1.0;
        }
        double m = MultiplierRoll.roll(FALLBACK_RANDOM, weightsTable());
        Stats.record(mechanicId, m);
        return m;
    }

    /**
     * Бросок для команды /solyanka roll — без учёта включённости механики
     * (администратору нужно уметь протестировать любую механику),
     * но с записью в статистику.
     */
    public static double forcedRoll(String mechanicId) {
        double m = MultiplierRoll.roll(FALLBACK_RANDOM, weightsTable());
        Stats.record(mechanicId, m);
        return m;
    }

    /** Имя таблицы весов из конфига (с проверкой допустимых значений). */
    public static String weightsTable() {
        String table = ConfigManager.get().getStr("multiplier.weights");
        return MultiplierRoll.tableNames().contains(table) ? table : "default_table";
    }

    /**
     * Попытка выполнить внутреннее действие (дополнительные блоки, урон,
     * дроп) так, чтобы оно не породило новых бросков.
     */
    public static void internal(Runnable action) {
        RollContext.runInternal(action);
    }
}
