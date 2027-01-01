package com.solyanka.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.solyanka.config.ConfigManager;
import com.solyanka.api.ModuleRegistry;
import com.solyanka.config.SolyankaConfig;
import com.solyanka.core.MultiplierCore;
import com.solyanka.core.Stats;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import com.solyanka.util.SolyankaText;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.Locale;
import java.util.Map;

/**
 * Команды администратора: {@code /solyanka ...} (ТЗ B3).
 *
 *  - {@code stats} — статистика бросков (всего, не-единичных, максимум/минимум,
 *    разбивка по механикам и тирам);
 *  - {@code roll <механика>} — тестовый бросок без применения;
 *  - {@code toggle <механика> on|off} — включение/выключение на лету;
 *  - {@code reload} — горячая перезагрузка {@code config/solyanka.toml};
 *  - {@code preset <имя>} — переключение пресета (vanilla_off, balanced, chaos, apocalypse);
 *  - {@code list} — список механик и их состояние.
 */
public final class SolyankaCommand {

    private SolyankaCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("solyanka")
                .requires(source -> source.hasPermissionLevel(2))
                .executes(ctx -> help(ctx.getSource()))
                .then(CommandManager.literal("stats").executes(ctx -> stats(ctx.getSource())))
                .then(CommandManager.literal("last").executes(ctx -> last(ctx.getSource())))
                .then(CommandManager.literal("modules").executes(ctx -> modules(ctx.getSource())))
                .then(CommandManager.literal("selftest").executes(ctx -> SelfTest.run(ctx.getSource())))
                .then(CommandManager.literal("module")
                        .then(CommandManager.argument("module", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String id : ModuleRegistry.ids()) {
                                        builder.suggest(id);
                                    }
                                    return builder.buildFuture();
                                })
                                .then(CommandManager.literal("on").executes(ctx ->
                                        module(ctx.getSource(), StringArgumentType.getString(ctx, "module"), true)))
                                .then(CommandManager.literal("off").executes(ctx ->
                                        module(ctx.getSource(), StringArgumentType.getString(ctx, "module"), false)))))
                .then(CommandManager.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(CommandManager.literal("reload").executes(ctx -> reload(ctx.getSource())))
                .then(CommandManager.literal("balance").executes(ctx -> balance(ctx.getSource())))
                .then(CommandManager.literal("preset")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String preset : SolyankaConfig.PRESETS) {
                                        builder.suggest(preset);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> preset(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(CommandManager.literal("force")
                        .then(CommandManager.argument("mechanic", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String id : MechanicRegistry.ids()) {
                                        builder.suggest(id);
                                    }
                                    return builder.buildFuture();
                                })
                                .then(CommandManager.literal("clear").executes(ctx ->
                                        forceClear(ctx.getSource(), StringArgumentType.getString(ctx, "mechanic"))))
                                .then(CommandManager.argument("value", DoubleArgumentType.doubleArg(0.0001, 10000.0))
                                        .executes(ctx -> force(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mechanic"),
                                                DoubleArgumentType.getDouble(ctx, "value"), 120))
                                        .then(CommandManager.argument("seconds", IntegerArgumentType.integer(1, 3600))
                                                .executes(ctx -> force(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mechanic"),
                                                        DoubleArgumentType.getDouble(ctx, "value"),
                                                        IntegerArgumentType.getInteger(ctx, "seconds")))))))
                .then(CommandManager.literal("forceclear").executes(ctx -> forceClearAll(ctx.getSource())))
                .then(CommandManager.literal("roll")
                        .then(CommandManager.argument("mechanic", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String id : MechanicRegistry.ids()) {
                                        builder.suggest(id);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> roll(ctx.getSource(), StringArgumentType.getString(ctx, "mechanic")))))
                .then(CommandManager.literal("toggle")
                        .then(CommandManager.argument("mechanic", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    for (String id : MechanicRegistry.ids()) {
                                        builder.suggest(id);
                                    }
                                    return builder.buildFuture();
                                })
                                .then(CommandManager.literal("on").executes(ctx ->
                                        toggle(ctx.getSource(), StringArgumentType.getString(ctx, "mechanic"), true)))
                                .then(CommandManager.literal("off").executes(ctx ->
                                        toggle(ctx.getSource(), StringArgumentType.getString(ctx, "mechanic"), false))))));
    }

    private static int help(ServerCommandSource source) {
        source.sendFeedback(() -> SolyankaText.of("§6Solyanka§7: stats | last | list | balance | modules | module <имя> on|off | roll <механика> | toggle <механика> on|off | force <механика> <×> [сек] | forceclear | reload | preset <имя> | selftest"), false);
        return 1;
    }

    private static int stats(ServerCommandSource source) {
        Map<String, Long> perMechanic = Stats.perMechanic();
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "§6Solyanka §7— броски: §f%d§7, с иксами: §f%d§7, подавлено: §f%d§7, max §f%.2f§7, min §f%.2f",
                Stats.total(), Stats.nonOne(), Stats.suppressed(), Stats.maxSeen(), Stats.minSeen())), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "§7Ровно 1x: §f%.2f %%§7 (цель 70)   больше 1: §f%.2f %%§7 (цель 17)   меньше 1: §f%.2f %%§7 (цель 13)",
                Stats.neutralPercent(),
                Stats.total() == 0 ? 0.0 : 100.0 * Stats.aboveOne() / Stats.total(),
                Stats.total() == 0 ? 0.0 : 100.0 * Stats.belowOne() / Stats.total())), false);
        if (perMechanic.isEmpty()) {
            source.sendFeedback(() -> SolyankaText.of("§7Пока нет данных по механикам."), false);
            return 1;
        }
        StringBuilder builder = new StringBuilder("§7По механикам: ");
        perMechanic.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .limit(12)
                .forEach(entry -> builder.append("§f").append(entry.getKey()).append("§7=")
                        .append(entry.getValue()).append(' '));
        source.sendFeedback(() -> SolyankaText.of(builder.toString().trim()), false);
        return 1;
    }

    /**
     * {@code /solyanka last} — последние 10 бросков игрока, включая ровно 1×.
     *
     * <p>Это главный ответ на вопрос «почему мод не работает / почему единица
     * не выпадает»: видно, что броски идут, что большая часть из них — ровно
     * 1× (так и задумано, 70 %), и что именно случилось на неудачных.
     */
    private static int last(ServerCommandSource source) {
        var player = source.getPlayer();
        if (player == null) {
            source.sendError(Text.literal("Команда доступна только игроку: история бросков привязана к игроку."));
            return 0;
        }
        var entries = com.solyanka.core.RollLog.recent(player);
        if (entries.isEmpty()) {
            source.sendFeedback(() -> SolyankaText.of(
                    "§7Бросков ещё не было. Сделайте действие с механикой (копните, ударьте, испеките) — и повторите."), false);
            return 1;
        }
        source.sendFeedback(() -> SolyankaText.of("§6Solyanka §7— последние броски (сверху свежие):"), false);
        for (var entry : entries) {
            // Текст собирается как Text, а не как строка: название механики и
            // текст провала — переводимые ключи, и переводит их КЛИЕНТ.
            // Сервер их не знает и вернул бы сырой ключ «solyanka.fail.C18…».
            long seconds = com.solyanka.core.RollLog.secondsAgo(player, entry);
            String when = seconds < 60 ? (seconds + " с назад") : ((seconds / 60) + " мин назад");
            net.minecraft.util.Formatting mark = entry.value() < 1.0
                    ? net.minecraft.util.Formatting.RED
                    : (entry.value() > 1.0 ? net.minecraft.util.Formatting.GREEN
                    : net.minecraft.util.Formatting.GRAY);
            net.minecraft.text.MutableText row = Text.empty()
                    .append(Text.literal(String.format(Locale.ROOT, "%-10s", when))
                            .formatted(net.minecraft.util.Formatting.DARK_GRAY))
                    .append(Text.literal(String.format(Locale.ROOT, "%-9s",
                            com.solyanka.core.MultiplierRoll.format(entry.value()))).formatted(mark))
                    .append(com.solyanka.core.ActionbarNotifier.mechanicName(entry.mechanicId())
                            .copy().formatted(net.minecraft.util.Formatting.WHITE));
            if (entry.value() < 1.0) {
                row.append(Text.literal(" — ").formatted(net.minecraft.util.Formatting.DARK_GRAY))
                        .append(com.solyanka.core.ActionbarNotifier.stepMark(entry.value())
                                .copy().formatted(net.minecraft.util.Formatting.DARK_RED))
                        .append(com.solyanka.core.ActionbarNotifier.failureText(entry.mechanicId())
                                .copy().formatted(net.minecraft.util.Formatting.RED));
            } else if (entry.value() == 1.0) {
                row.append(Text.literal(" (ровно 1x — так и должно быть чаще всего)")
                        .formatted(net.minecraft.util.Formatting.DARK_GRAY));
            }
            if (entry.forced()) {
                row.append(Text.literal(" [принудительно]")
                        .formatted(net.minecraft.util.Formatting.DARK_AQUA));
            }
            source.sendFeedback(() -> row, false);
        }
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "§7Всего за сессию: §f%d§7 бросков, ровно 1x — §f%.2f %%§7 (цель 70 %%), "
                        + "больше 1 — §f%.2f %%§7, меньше 1 — §f%.2f %%",
                Stats.total(), Stats.neutralPercent(),
                Stats.total() == 0 ? 0.0 : 100.0 * Stats.aboveOne() / Stats.total(),
                Stats.total() == 0 ? 0.0 : 100.0 * Stats.belowOne() / Stats.total())), false);
        return 1;
    }

    private static int modules(ServerCommandSource source) {
        if (ModuleRegistry.ids().isEmpty()) {
            source.sendFeedback(() -> SolyankaText.of("§7Модули не загружены — установлено только ядро."), false);
            return 1;
        }
        StringBuilder builder = new StringBuilder();
        for (String id : ModuleRegistry.ids()) {
            boolean enabled = ModuleRegistry.isEnabled(id);
            builder.append(enabled ? "§a" : "§c")
                    .append(id).append("§7 (")
                    .append(ModuleRegistry.displayName(id)).append(", механик: ")
                    .append(ModuleRegistry.mechanicCount(id)).append(")§7; ");
        }
        source.sendFeedback(() -> SolyankaText.of(builder.toString().trim()), false);
        return 1;
    }

    private static int module(ServerCommandSource source, String moduleId, boolean enabled) {
        String id = moduleId.toLowerCase(Locale.ROOT);
        if (!ModuleRegistry.setEnabled(id, enabled)) {
            source.sendError(Text.literal("Модуль не найден: " + moduleId
                    + ". Доступно: " + String.join(", ", ModuleRegistry.ids())));
            return 0;
        }
        source.sendFeedback(() -> SolyankaText.of("§7Модуль §f" + id
                + (enabled ? " §aвключён" : " §cвыключен")), true);
        return 1;
    }

    private static int list(ServerCommandSource source) {
        StringBuilder builder = new StringBuilder();
        for (Mechanic mechanic : MechanicRegistry.all()) {
            builder.append(mechanic.isEnabled() ? "§a" : "§c")
                    .append(mechanic.id()).append(' ')
                    .append(mechanic.configName().toLowerCase(Locale.ROOT)).append("§7; ");
        }
        source.sendFeedback(() -> SolyankaText.of(builder.toString().trim()), false);
        return 1;
    }

    private static int reload(ServerCommandSource source) {
        ConfigManager.reload();
        ConfigManager.get().getBool("master");
        ModuleRegistry.reload();
        source.sendFeedback(() -> SolyankaText.of("§aSolyanka: конфигурация перезагружена."), true);
        return 1;
    }

    /** {@code /solyanka balance} — простая сводка: сколько удачи и сколько неудачи. */
    private static int balance(ServerCommandSource source) {
        String table = MultiplierCore.weightsTable();
        com.solyanka.core.MultiplierRoll.Balance balance = com.solyanka.core.MultiplierRoll.balanceOf(table);
        source.sendFeedback(() -> SolyankaText.of("§6Solyanka §7— баланс множителей, таблица §e" + table), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "  §aудача §f%.2f %%§7 (m > 1)   §cнеудача §f%.2f %%§7 (m < 1)   §fровно 1x %.2f %%",
                balance.luck(), balance.unluck(), balance.neutral())), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "  §aкрупно повезло §f(m >= 100): %.2f %%§7   §cкрупный провал §f(m <= 0.01): %.2f %%",
                com.solyanka.core.MultiplierRoll.chanceAtLeast(table, 100.0),
                com.solyanka.core.MultiplierRoll.chanceBelow(table, 0.01))), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "  §7фактически на этом сервере (§f%d§7 бросков): §fровно 1x %.2f %%§7, "
                        + "больше §f%d§7, меньше §f%d§7",
                Stats.total(), Stats.neutralPercent(), Stats.aboveOne(), Stats.belowOne())), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "  §cпровалы §7(свой вред у каждой механики): %s§7   сила урона: 0.5x §f%.1f§7, 0.05x §f%.1f§7, 0.001x §f%.1f §7HP",
                ConfigManager.get().getBool("balance.mishaps") ? "§aвкл" : "§cвыкл",
                com.solyanka.core.Karma.damage(0.5, 2.0),
                com.solyanka.core.Karma.damage(0.05, 2.0),
                com.solyanka.core.Karma.damage(0.001, 2.0))), false);
        source.sendFeedback(() -> SolyankaText.of("  §7ступени провала (по ним считается вред и значок в Actionbar):"), false);
        source.sendFeedback(() -> SolyankaText.of(
                "    §7· §eмелочь §7x0.5…1 — 1–2 HP, пара единиц прочности, ничего не теряется"), false);
        source.sendFeedback(() -> SolyankaText.of(
                "    §c▲ §cощутимо §7x0.2…0.5 — 3–5 HP, теряется предмет/еда, эффект 10–20 с"), false);
        source.sendFeedback(() -> SolyankaText.of(
                "    §4▲▲ §4тяжело §7x0.01…0.2 — 10–20 HP, яд/слепота, предмет в хлам"), false);
        source.sendFeedback(() -> SolyankaText.of(
                "    §5☠ §5катастрофа §7x≤0.01 — 20–40 HP, без брони насмерть, инструмент ломается"), false);
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "  §7компенсация: %s (серия %d, сработала §f%d§7 раз)   штрафы за неудачу: %s",
                ConfigManager.get().getBool("multiplier.pityEnabled") ? "§aвкл" : "§cвыкл",
                Math.max(1, ConfigManager.get().getInt("multiplier.pityStreak")),
                Stats.pity(),
                ConfigManager.get().getBool("balance.penalties") ? "§aвкл" : "§cвыкл")), false);
        if (Stats.pity() > 0) {
            // Честно объясняем расхождение с таблицей: компенсация лечит серии
            // провалов, поэтому «меньше 1» на сервере ниже 13 %.
            source.sendFeedback(() -> SolyankaText.of(
                    "  §8компенсация не трогает ровно 1x, поэтому 70 % остаются 70 %; "
                            + "она сокращает долю «меньше 1»"), false);
        }
        return 1;
    }

    private static int preset(ServerCommandSource source, String name) {
        String preset = name.toLowerCase(Locale.ROOT);
        if (!SolyankaConfig.PRESETS.contains(preset)) {
            source.sendError(Text.literal("Неизвестный пресет: " + name + ". Доступно: " + SolyankaConfig.PRESETS));
            return 0;
        }
        SolyankaConfig config = ConfigManager.get();
        switch (preset) {
            case "vanilla_off" -> config.setRaw("master", false);
            case "balanced" -> {
                config.setRaw("master", true);
                config.setRaw("multiplier.weights", "default_table");
                config.setRaw("smartMobs.mode", "smart");
                config.setRaw("enchant.maxEnchantLevel", 255);
            }
            case "chaos" -> {
                config.setRaw("master", true);
                config.setRaw("multiplier.weights", "chaos_table");
                config.setRaw("smartMobs.mode", "smart");
                config.setRaw("enchant.maxEnchantLevel", 1024);
            }
            case "apocalypse" -> {
                config.setRaw("master", true);
                config.setRaw("multiplier.weights", "apocalypse_table");
                config.setRaw("smartMobs.mode", "apocalypse");
                config.setRaw("enchant.maxEnchantLevel", 2048);
            }
            default -> {
                return 0;
            }
        }
        config.setRaw("preset", preset);
        ConfigManager.save(config);
        ConfigManager.reload();
        source.sendFeedback(() -> SolyankaText.of("§aSolyanka: применён пресет §e" + preset), true);
        return 1;
    }

    private static int roll(ServerCommandSource source, String mechanicId) {
        Mechanic mechanic = resolve(mechanicId);
        if (mechanic == null) {
            reportMissing(source, mechanicId);
            return 0;
        }
        final Mechanic target = mechanic;
        if (source.getPlayer() == null) {
            final double value = MultiplierCore.basicRoll(target.id());
            source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                    "§7Бросок §f%s§7: §f×%.2f", target.id(), value)), false);
            return 1;
        }
        final double value = MultiplierCore.roll(source.getPlayer(), target.id());
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "§7Бросок §f%s§7: §f×%.2f", target.id(), value)), false);
        return 1;
    }

    /** /solyanka force <механика> <значение> [секунды] — принудительный множитель для тестов. */
    private static int force(ServerCommandSource source, String mechanicId, double value, int seconds) {
        Mechanic mechanic = resolve(mechanicId);
        if (mechanic == null) {
            reportMissing(source, mechanicId);
            return 0;
        }
        if (source.getPlayer() == null) {
            source.sendError(Text.literal("Команда доступна только игроку: множитель привязан к игроку."));
            return 0;
        }
        MultiplierCore.force(source.getPlayer(), mechanic.id(), value, seconds * 20);
        final Mechanic target = mechanic;
        source.sendFeedback(() -> SolyankaText.of(String.format(Locale.ROOT,
                "§aПринудительный множитель §f%s §a= §f×%.2f §aна §f%d§a с", target.id(), value, seconds)), true);
        return 1;
    }

    /** /solyanka force <механика> clear */
    private static int forceClear(ServerCommandSource source, String mechanicId) {
        Mechanic mechanic = resolve(mechanicId);
        if (mechanic == null) {
            reportMissing(source, mechanicId);
            return 0;
        }
        if (source.getPlayer() == null) {
            source.sendError(Text.literal("Команда доступна только игроку."));
            return 0;
        }
        MultiplierCore.clearForce(source.getPlayer(), mechanic.id());
        final Mechanic target = mechanic;
        source.sendFeedback(() -> SolyankaText.of("§7Принудительный множитель снят: §f" + target.id()), true);
        return 1;
    }

    /** /solyanka forceclear — снять все принудительные множители. */
    private static int forceClearAll(ServerCommandSource source) {
        if (source.getPlayer() == null) {
            source.sendError(Text.literal("Команда доступна только игроку."));
            return 0;
        }
        MultiplierCore.clearAllForces(source.getPlayer());
        source.sendFeedback(() -> SolyankaText.of("§7Все принудительные множители сняты."), true);
        return 1;
    }

    /** Поиск механики по ID или имени ключа конфигурации (терпимо к вводу). */
    private static Mechanic resolve(String mechanicId) {
        return MechanicRegistry.findLoose(mechanicId);
    }

    /**
     * Понятная ошибка «механика не найдена»: подсказывает похожие ID и,
     * если механика относится к модулю, которого нет на сервере, — какой
     * jar нужно поставить.
     */
    private static void reportMissing(ServerCommandSource source, String mechanicId) {
        String normalized = MechanicRegistry.normalizeId(mechanicId);
        String owner = EXPECTED_MODULE.get(normalized);
        StringBuilder message = new StringBuilder("Механика не найдена: ").append(mechanicId);
        if (owner != null && !com.solyanka.api.ModuleRegistry.ids().contains(owner)) {
            message.append("\n§cМодуль «").append(owner)
                    .append("» не загружен — не установлен его jar (solyanka-")
                    .append(owner).append("-*.jar).");
        } else {
            message.append("\n§7Похожие: ").append(String.join(", ", MechanicRegistry.similar(mechanicId, 6)));
            message.append("\n§7Полный список: /solyanka list");
        }
        source.sendError(Text.literal(message.toString()));
    }

    /** К какому модулю относится механика (даже если её нет в реестре). */
    private static final java.util.Map<String, String> EXPECTED_MODULE = java.util.Map.of(
            "C-18", "arrows",
            "C-24", "enchant", "C-25", "enchant", "C-33", "enchant");

    private static int toggle(ServerCommandSource source, String mechanicId, boolean enabled) {
        Mechanic mechanic = resolve(mechanicId);
        if (mechanic == null) {
            reportMissing(source, mechanicId);
            return 0;
        }
        mechanic.setRuntimeEnabled(enabled);
        final Mechanic target = mechanic;
        source.sendFeedback(() -> SolyankaText.of("§7Механика §f" + target.id() + (enabled ? " §aвключена" : " §cвыключена")), true);
        return 1;
    }

    /** Пустой обработчик для команды без аргументов (используется в тестах). */
    static int noop(CommandContext<ServerCommandSource> context) {
        return 1;
    }
}
