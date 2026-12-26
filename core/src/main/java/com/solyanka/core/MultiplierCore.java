package com.solyanka.core;

import com.solyanka.config.ConfigManager;
import com.solyanka.net.SolyankaNetworking;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import net.minecraft.server.network.ServerPlayerEntity;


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
     * @return множитель m ∈ [0.01, 10000] либо строго 1.0, если бросок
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
            if (notify) {
                ActionbarNotifier.notify(player, mechanicId, forced);
            }
            return forced;
        }
        double m = MultiplierRoll.roll(player.getRandom(), weightsTable());
        Stats.record(mechanicId, m);
        if (m != 1.0 && notify) {
            ActionbarNotifier.notify(player, mechanicId, m);
        }
        return m;
    }

    // ------------------------------------------------------------------
    // Принудительный множитель (только для приёмочных тестов)
    // ------------------------------------------------------------------

    /** Префикс ключа в {@link PlayerState}. */
    private static final String FORCE_PREFIX = "force:";

    /** Задать принудительный множитель для механики на N тиков. */
    public static void force(ServerPlayerEntity player, String mechanicId, double value, int ticks) {
        PlayerState.set(player, FORCE_PREFIX + mechanicId, Math.max(0.01, Math.min(value, 10000.0)),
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
