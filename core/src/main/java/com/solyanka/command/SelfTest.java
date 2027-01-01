package com.solyanka.command;

import com.solyanka.config.ConfigManager;
import com.solyanka.core.MultiplierRoll;
import com.solyanka.core.RollGroups;
import com.solyanka.registry.Mechanic;
import com.solyanka.registry.MechanicRegistry;
import com.solyanka.api.ModuleRegistry;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /solyanka selftest} — быстрая самопроверка мода прямо в игре.
 *
 * <p>Проверяет то, что нельзя увидеть глазами: цела ли таблица множителей,
 * делят ли механики одного действия один бросок, на месте ли обязательные
 * ключи конфига, загрузились ли модули и механики. Отчёт можно скопировать
 * и прислать разработчику — по нему видно состояние сервера.
 */
public final class SelfTest {

    private SelfTest() {
    }

    /** Выполнить проверки и отправить отчёт в чат/консоль. */
    public static int run(ServerCommandSource source) {
        List<String> ok = new ArrayList<>();
        List<String> fail = new ArrayList<>();

        // 1. Таблица множителей.
        double total = MultiplierRoll.totalWeight();
        if (Math.abs(total - 100.0) < 0.001) {
            ok.add(String.format("таблица множителей: сумма %.2f %%", total));
        } else {
            fail.add(String.format("таблица множителей: сумма %.2f %% вместо 100 %%", total));
        }

        // 2. Одно действие — один бросок.
        String mine = RollGroups.groupOf("C-01");
        boolean shared = mine.equals(RollGroups.groupOf("C-02"))
                && mine.equals(RollGroups.groupOf("C-07"))
                && mine.equals(RollGroups.groupOf("C-12"));
        (shared ? ok : fail).add(shared
                ? "копание C-01/C-02/C-07/C-12 — один бросок"
                : "копание: механики не делят бросок");

        // 3. Обязательные ключи конфига.
        String[] required = {
                "multiplier.actionRollTicks",
                "mechanics.C18_shooting",
                "mechanics.C28_cooldownTicks",
                "mechanics.C18_volleyFrom",
                "mechanics.C18_homingThreshold",
                "mechanics.C18_explosiveThreshold",
                "mechanics.C18_maxArrows",
                "mechanics.C18_maxDamage",
                "mechanics.C18_explosionPowerMax",
                "arrows.takeOverShooting",
                "multiplier.pityEnabled",
                "multiplier.pityStreak",
                "balance.penalties",
                "mechanics.C19_minPower",
                "mechanics.C20_maxWear",
                "mechanics.C28_minFactor",
                "mechanics.C34_maxIncrease",
                "mechanics.C23_enderPearl"
        };
        List<String> missing = new ArrayList<>();
        for (String key : required) {
            if (!ConfigManager.get().has(key)) {
                missing.add(key);
            }
        }
        (missing.isEmpty() ? ok : fail).add(missing.isEmpty()
                ? "конфиг: все обязательные ключи на месте"
                : "конфиг: нет ключей " + String.join(", ", missing));

        // 4. Эндер-пёрлы без множителей.
        boolean pearlOff = !ConfigManager.get().getBool("mechanics.C23_enderPearl");
        (pearlOff ? ok : fail).add(pearlOff
                ? "эндер-пёрлы: множитель не применяется"
                : "эндер-пёрлы: множитель включён (mechanics.C23_enderPearl=true)");

        // 5. Модули: установленные jar должны быть загружены.
        //    Независимость: любой набор модулей — рабочий; ошибкой считается
        //    только ситуация «jar лежит в mods, а модуль не зарегистрирован».
        java.util.Set<String> installed = new java.util.TreeSet<>();
        java.util.Set<String> broken = new java.util.TreeSet<>();
        try {
            for (net.fabricmc.loader.api.ModContainer container
                    : net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods()) {
                String id = container.getMetadata().getId();
                if (!id.startsWith("solyanka_")) {
                    continue;
                }
                String module = id.substring("solyanka_".length());
                installed.add(module);
                if (!ModuleRegistry.ids().contains(module)) {
                    broken.add(module);
                }
            }
        } catch (Throwable ignored) {
            // Fabric Loader недоступен (теоретически) — пропускаем проверку.
        }
        List<String> installedList = new ArrayList<>(installed);
        (broken.isEmpty() ? ok : fail).add(broken.isEmpty()
                ? "модули: " + (installedList.isEmpty() ? "только ядро" : String.join(", ", installedList))
                : "модули не загрузились: " + String.join(", ", broken) + " (смотри logs/latest.log)");

        // 6. Если установлены множители — механика стрельбы C-18 должна быть на месте.
        if (installed.contains("multipliers")) {
            boolean hasShooting = MechanicRegistry.findLoose("C-18") != null;
            (hasShooting ? ok : fail).add(hasShooting
                    ? "иксы: механика C-18 (стрельба) на месте"
                    : "модуль множителей загружен, но C-18 не зарегистрирована");
        }

        // 8. Свой источник: механика откликается только на своё действие.
        //    Раньше бросок делался для всех слушателей, и ломание блока могло
        //    выдать «иксы рыбалки». Теперь у каждой механики есть supports(),
        //    а MechanicHooks пропускает чужие источники до броска.
        java.util.List<String> foreign = new ArrayList<>();
        for (Mechanic mechanic : MechanicRegistry.all()) {
            if (mechanic instanceof com.solyanka.registry.trigger.DropListener listener) {
                int n = 0;
                for (com.solyanka.registry.trigger.DropListener.Source src
                        : com.solyanka.registry.trigger.DropListener.Source.values()) {
                    if (listener.supports(src)) {
                        n++;
                    }
                }
                if (n == 0 || n > 2) {
                    foreign.add(mechanic.id() + " (дроп: " + n + " действий)");
                }
            }
            if (mechanic instanceof com.solyanka.registry.trigger.ExperienceListener listener) {
                int n = 0;
                for (com.solyanka.registry.trigger.ExperienceListener.Source src
                        : com.solyanka.registry.trigger.ExperienceListener.Source.values()) {
                    if (listener.supports(src)) {
                        n++;
                    }
                }
                if (n == 0 || n > 2) {
                    foreign.add(mechanic.id() + " (опыт: " + n + " действий)");
                }
            }
            if (mechanic instanceof com.solyanka.registry.trigger.TransferListener listener) {
                int n = 0;
                for (com.solyanka.registry.trigger.TransferListener.Source src
                        : com.solyanka.registry.trigger.TransferListener.Source.values()) {
                    if (listener.supports(src)) {
                        n++;
                    }
                }
                if (n == 0 || n > 2) {
                    foreign.add(mechanic.id() + " (перенос: " + n + " действий)");
                }
            }
        }
        (foreign.isEmpty() ? ok : fail).add(foreign.isEmpty()
                ? "иксы: каждая механика слушает только своё действие"
                : "иксы: механики слушают чужие действия — " + String.join(", ", foreign));

        // 9. Иксы на стрелы: пучок растёт с множителем, 1000x и 10000x различаются.
        if (installed.contains("multipliers")) {
            try {
                Class<?> bundle = Class.forName("com.solyanka.multipliers.ArrowBundle");
                java.lang.reflect.Method size = bundle.getMethod("bundleSize", double.class);
                int n10 = ((Number) size.invoke(null, 10.0)).intValue();
                int n100 = ((Number) size.invoke(null, 100.0)).intValue();
                int n1000 = ((Number) size.invoke(null, 1000.0)).intValue();
                int n10000 = ((Number) size.invoke(null, 10000.0)).intValue();
                boolean grows = n10 <= n100 && n100 < n1000 && n1000 < n10000;
                (grows ? ok : fail).add(grows
                        ? String.format("стрелы: пучок %d/%d/%d/%d стрел (10x/100x/1000x/10000x)",
                                n10, n100, n1000, n10000)
                        : String.format("стрелы: пучок не растёт с множителем (%d/%d/%d/%d)",
                                n10, n100, n1000, n10000));
                java.lang.reflect.Method off = bundle.getMethod("iksOffForArrows");
                boolean offNow = (Boolean) off.invoke(null);
                ok.add(offNow
                        ? "стрелы: стрельбой управляет мод «Стрелы» — иксы на стрелы выключены"
                        : "стрелы: иксы стреляют пучком сами (мод «Стрелы» не вмешивается)");
            } catch (Throwable t) {
                fail.add("стрелы: ArrowBundle недоступен — " + t.getClass().getSimpleName());
            }
        }

        // 10. Баланс: удача и неудача должны быть равны.
        String table = com.solyanka.core.MultiplierCore.weightsTable();
        com.solyanka.core.MultiplierRoll.Balance balance =
                com.solyanka.core.MultiplierRoll.balanceOf(table);
        if ("classic_table".equals(table)) {
            ok.add("баланс: таблица classic_table (как в 1.2.x, 80 % бросков — ровно 1x)");
        } else if (balance.skew() < 0.0 || balance.skew() > 5.0) {
            // Удача должна весить больше неудачи, но не более чем на 5 п.п.
            fail.add(String.format(
                    "баланс: преимущество удачи %.2f п.п. вне диапазона 0…5 — "
                            + "удача %.2f %%, неудача %.2f %% (%s)",
                    balance.skew(), balance.luck(), balance.unluck(), table));
        } else {
            ok.add(String.format(
                    "баланс: удача %.2f %% / неудача %.2f %% / ровно 1x %.2f %% (%s)",
                    balance.luck(), balance.unluck(), balance.neutral(), table));
        }

        // 10.1 Требование игрока: ровно 1x — 70 % бросков.
        double expectedNeutral = switch (table) {
            case "chaos_table" -> 30.0;
            case "apocalypse_table" -> 10.0;
            case "classic_table" -> 80.0;
            default -> 70.0;
        };
        boolean luckEdge = balance.luck() > balance.unluck();
        (luckEdge ? ok : fail).add(String.format(
                "преимущество удачи: удача %.2f %% > неудача %.2f %% — %s",
                balance.luck(), balance.unluck(), luckEdge ? "есть" : "НЕТ"));
        double neutralDiff = Math.abs(balance.neutral() - expectedNeutral);
        (neutralDiff <= 1.0 ? ok : fail).add(String.format(
                "ровно 1x: %.2f %% (ожидалось %.0f %%)", balance.neutral(), expectedNeutral));

        // 11. Компенсация неудач.
        boolean pity = ConfigManager.get().getBool("multiplier.pityEnabled");
        int pityStreak = ConfigManager.get().getInt("multiplier.pityStreak");
        ok.add(pity
                ? "компенсация: после " + Math.max(1, pityStreak) + " неудач подряд следующий бросок удачный"
                : "компенсация: выключена (multiplier.pityEnabled=false)");

        // 12. Штрафы за неудачу у механик.
        boolean penalties = ConfigManager.get().getBool("balance.penalties");
        ok.add(penalties
                ? "неудача: штрафы включены (меньше дропа, слабее удар, потерянные предметы)"
                : "неудача: штрафы выключены — при m < 1 механики просто не дают бонуса");

        // 13. «Карма»: неудача обязана вредить игроку напрямую.
        boolean karma = ConfigManager.get().getBool("balance.mishaps");
        if (!karma) {
            ok.add("провалы: выключены (balance.mishaps=false)");
        } else {
            float light = com.solyanka.core.Karma.damage(0.5, 1.0);
            float heavy = com.solyanka.core.Karma.damage(0.05, 1.0);
            float lethal = com.solyanka.core.Karma.damage(0.001, 1.0);
            boolean grows = light > 0.0f && light < heavy && heavy < lethal;
            boolean deadly = com.solyanka.core.Karma.damage(0.001, 4.0) >= 20.0f;
            (grows && deadly ? ok : fail).add(String.format(
                    "провалы: сила урона растёт с провалом (0.5x → %.1f, 0.05x → %.1f, 0.001x → %.1f), "
                            + "глубокий провал смертелен: %s",
                    light, heavy, lethal, deadly ? "да" : "НЕТ"));
        }

        // 14. Крайние значения должны быть осмысленными событиями.
        double epic = MultiplierRoll.chanceAtLeast(table, MultiplierRoll.SPECTACULAR);
        double myth = MultiplierRoll.chanceAtLeast(table, MultiplierRoll.MYTHIC);
        double doom = MultiplierRoll.chanceBelow(table, MultiplierRoll.DISASTER);
        double curse = MultiplierRoll.chanceBelow(table, MultiplierRoll.CURSE);
        boolean extremes = epic > 0.0 && myth > 0.0 && myth < epic && doom > 0.0 && curse > 0.0 && curse < doom;
        (extremes ? ok : fail).add(String.format(
                "края: 100x — %.2f %%, 1000x — %.2f %%, 0.01x — %.2f %%, 0.001x — %.2f %% (%s)",
                epic, myth, doom, curse, table));

        // 15. Проверка «на живом»: 200 000 настоящих бросков.
        int samples = 200_000;
        int neutral = 0;
        int above = 0;
        int below = 0;
        net.minecraft.util.math.random.Random simRandom =
                net.minecraft.util.math.random.Random.create(20260101L);
        for (int i = 0; i < samples; i++) {
            double value = MultiplierRoll.roll(simRandom, table);
            if (value == 1.0) {
                neutral++;
            } else if (value > 1.0) {
                above++;
            } else {
                below++;
            }
        }
        double measuredNeutral = neutral * 100.0 / samples;
        double measuredAbove = above * 100.0 / samples;
        double measuredBelow = below * 100.0 / samples;
        boolean measuredOk = Math.abs(measuredNeutral - expectedNeutral) <= 1.0
                && measuredAbove > measuredBelow;
        (measuredOk ? ok : fail).add(String.format(
                "проверка 200 000 бросков: ровно 1x %.2f %%, больше %.2f %%, меньше %.2f %%",
                measuredNeutral, measuredAbove, measuredBelow));

        // 16. Реальная статистика сервера (если уже играли).
        long realRolls = com.solyanka.core.Stats.total();
        if (realRolls >= 100) {
            double realNeutral = com.solyanka.core.Stats.neutralPercent();
            ok.add(String.format("ваши броски: %d, из них ровно 1x %.2f %%",
                    realRolls, realNeutral));
        } else {
            ok.add("ваши броски: пока мало данных (нужно 100+)");
        }

        // 17. Ступени провала: единая лестница, а не «где как получится».
        //     Требование: мелкий провал не должен наказывать как катастрофа.
        com.solyanka.core.Mishap.Tier soft = com.solyanka.core.Mishap.tier(0.7);
        com.solyanka.core.Mishap.Tier medium = com.solyanka.core.Mishap.tier(0.35);
        com.solyanka.core.Mishap.Tier hard = com.solyanka.core.Mishap.tier(0.05);
        com.solyanka.core.Mishap.Tier cat = com.solyanka.core.Mishap.tier(0.001);
        boolean ladder = soft == com.solyanka.core.Mishap.Tier.SOFT
                && medium == com.solyanka.core.Mishap.Tier.MEDIUM
                && hard == com.solyanka.core.Mishap.Tier.HARD
                && cat == com.solyanka.core.Mishap.Tier.CATASTROPHE
                && com.solyanka.core.Mishap.tier(1.0) == com.solyanka.core.Mishap.Tier.NONE;
        (ladder ? ok : fail).add(ladder
                ? "ступени: 0.7 → мелочь, 0.35 → ощутимо, 0.05 → тяжело, 0.001 → катастрофа"
                : String.format("ступени: сбилась лестница (%s/%s/%s/%s)", soft, medium, hard, cat));
        boolean ordered = com.solyanka.core.Mishap.atLeast(0.05, com.solyanka.core.Mishap.Tier.MEDIUM)
                && !com.solyanka.core.Mishap.atLeast(0.35, com.solyanka.core.Mishap.Tier.HARD)
                && com.solyanka.core.Mishap.atLeast(0.001, com.solyanka.core.Mishap.Tier.CATASTROPHE)
                && !com.solyanka.core.Mishap.atLeast(0.35, com.solyanka.core.Mishap.Tier.CATASTROPHE);
        (ordered ? ok : fail).add(ordered
                ? "ступени: проверка «не ниже N» работает (глубокий провал проходит все низкие ступени)"
                : "ступени: проверка «не ниже N» врёт");

        // 18. Отображение: разные по силе провалы должны выглядеть по-разному.
        String shownSoft = MultiplierRoll.format(0.5);
        String shownDeep = MultiplierRoll.format(0.001);
        String markSoft = com.solyanka.core.ActionbarNotifier.stepMark(0.7).getString();
        String markDeep = com.solyanka.core.ActionbarNotifier.stepMark(0.001).getString();
        boolean readable = !shownSoft.equals(shownDeep) && !markSoft.equals(markDeep);
        (readable ? ok : fail).add(readable
                ? String.format("вид: x0.5 пишется как «%s» %s, x0.001 — «%s» %s",
                        shownSoft, markSoft.trim(), shownDeep, markDeep.trim())
                : "вид: x0.5 и x0.001 выглядят одинаково — игрок не отличит провал от катастрофы");

        // 19.1 Тексты провалов: у каждой механики есть своя фраза, и все фразы
        //      разные. Проверка читает языковой файл прямо из jar — так видно,
        //      что переименование механики не оставило провал без подписи.
        try (java.io.InputStream in = SelfTest.class
                .getResourceAsStream("/assets/solyanka/lang/ru_ru.json")) {
            if (in == null) {
                fail.add("язык: файл ru_ru.json не найден в jar — игрок увидит сырые ключи");
            } else {
                String json = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                java.util.List<String> withoutText = new ArrayList<>();
                for (Mechanic mechanic : MechanicRegistry.all()) {
                    if (!json.contains("\"solyanka.fail." + mechanic.configName() + "\"")) {
                        withoutText.add(mechanic.id());
                    }
                }
                java.util.Map<String, String> seen = new java.util.HashMap<>();
                java.util.List<String> same = new ArrayList<>();
                java.util.regex.Matcher textMatcher = java.util.regex.Pattern
                        .compile("\"solyanka\\.fail\\.([A-Za-z0-9_]+)\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
                int texts = 0;
                while (textMatcher.find()) {
                    texts++;
                    String previous = seen.put(textMatcher.group(2), textMatcher.group(1));
                    if (previous != null) {
                        same.add(previous + "/" + textMatcher.group(1));
                    }
                }
                boolean textsOk = withoutText.isEmpty() && same.isEmpty() && texts >= 35;
                (textsOk ? ok : fail).add(textsOk
                        ? "подписи провалов: " + texts + " разных фраз, у каждой механики своя"
                        : "подписи провалов: без текста " + withoutText
                                + (same.isEmpty() ? "" : ", одинаковые у " + same));
            }
        } catch (java.io.IOException ex) {
            fail.add("язык: не удалось прочитать ru_ru.json — " + ex.getClass().getSimpleName());
        }

        // 19. История бросков: игрок должен уметь посмотреть, что выпало.
        boolean history = com.solyanka.core.RollLog.CAPACITY >= 5;
        (history ? ok : fail).add(history
                ? "история: /solyanka last хранит последние " + com.solyanka.core.RollLog.CAPACITY + " бросков"
                : "история: буфер бросков слишком мал");

        // 20. Кривая силы: требование игрока — на 100× ощущаться как раньше на
        //     10000×, а 1000× и 10000× быть ещё крупнее прежнего потолка.
        //     Проверки работают только когда модуль multipliers установлен.
        if (installed.contains("multipliers")) {
            double[] scalingLadder = {10.0, 100.0, 1000.0, 10000.0};
            int[] fallHeight = new int[scalingLadder.length];
            boolean fallGrows = true;
            try {
                Class<?> fall = Class.forName("com.solyanka.mechanics.FallMechanic");
                java.lang.reflect.Method launch = fall.getMethod("launchHeight", double.class, double.class);
                for (int i = 0; i < scalingLadder.length; i++) {
                    fallHeight[i] = ((Number) launch.invoke(null, scalingLadder[i], 120.0)).intValue();
                    if (i > 0 && fallHeight[i] <= fallHeight[i - 1]) {
                        fallGrows = false;
                    }
                }
            } catch (Throwable t) {
                fallGrows = false;
            }
            (fallGrows ? ok : fail).add(fallGrows
                    ? String.format("падение: отскок %d/%d/%d/%d блоков (10x/100x/1000x/10000x)",
                            fallHeight[0], fallHeight[1], fallHeight[2], fallHeight[3])
                    : "падение: отскок не растёт с множителем");

            int[] bundle = new int[scalingLadder.length];
            boolean bundleGrows = true;
            boolean hundredIsOldMax = false;
            try {
                Class<?> arrowBundle = Class.forName("com.solyanka.multipliers.ArrowBundle");
                java.lang.reflect.Method size = arrowBundle.getMethod("bundleSize", double.class);
                for (int i = 0; i < scalingLadder.length; i++) {
                    bundle[i] = ((Number) size.invoke(null, scalingLadder[i])).intValue();
                    if (i > 0 && bundle[i] <= bundle[i - 1]) {
                        bundleGrows = false;
                    }
                }
                // 32 стрелы — это ровно прежний потолок 1.4.x: значит, на 100x
                // игрок получает то, что раньше давало только 10000x.
                hundredIsOldMax = bundle[1] == 32;
            } catch (Throwable t) {
                bundleGrows = false;
            }
            boolean arrowsScaling = bundleGrows && hundredIsOldMax;
            (arrowsScaling ? ok : fail).add(arrowsScaling
                    ? String.format("сила: 100x даёт %d стрел — как раньше 10000x (пучок %d/%d/%d/%d)",
                            bundle[1], bundle[0], bundle[1], bundle[2], bundle[3])
                    : String.format("сила: пучок не по кривой (%d/%d/%d/%d, на 100x ожидалось 32)",
                            bundle[0], bundle[1], bundle[2], bundle[3]));

            // Требование 1.6.0: 10000x должно быть РЕАЛЬНО в ~100 раз мощнее 100x,
            // а не «на 30 %». Считаем мощность залпа: стрел × площадь × сила.
            double ratio = 0.0;
            boolean hundredfold = false;
            try {
                Class<?> arrowBundle2 = Class.forName("com.solyanka.multipliers.ArrowBundle");
                java.lang.reflect.Method volley = arrowBundle2.getMethod("volleyPower", double.class);
                double power100 = (Double) volley.invoke(null, 100.0);
                double power10000 = (Double) volley.invoke(null, 10000.0);
                ratio = power100 > 0 ? power10000 / power100 : 0.0;
                hundredfold = ratio >= 100.0;
            } catch (Throwable t) {
                hundredfold = false;
            }
            (hundredfold ? ok : fail).add(hundredfold
                    ? String.format("сила: 10000x мощнее 100x в %.0f раз — как требуется (~100)", ratio)
                    : String.format("сила: 10000x мощнее 100x только в %.0f раз — нужно ~100", ratio));

            int p12 = 0;
            int p100 = 0;
            int p10000 = 0;
            int s05 = 0;
            int s001 = 0;
            boolean literal = false;
            try {
                Class<?> place = Class.forName("com.solyanka.mechanics.PlaceMechanic");
                java.lang.reflect.Method placeCount = place.getMethod("placeCount", double.class, int.class);
                java.lang.reflect.Method stealCount = place.getMethod("stealCount", double.class);
                p12 = ((Number) placeCount.invoke(null, 12.0, 12000)).intValue();
                p100 = ((Number) placeCount.invoke(null, 100.0, 12000)).intValue();
                p10000 = ((Number) placeCount.invoke(null, 10000.0, 12000)).intValue();
                s05 = ((Number) stealCount.invoke(null, 0.5)).intValue();
                s001 = ((Number) stealCount.invoke(null, 0.001)).intValue();
                literal = p12 == 12 && p100 == 100 && p10000 == 10000 && s05 == 2 && s001 == 1000;
            } catch (Throwable t) {
                literal = false;
            }
            (literal ? ok : fail).add(literal
                    ? String.format("блоки: сколько x — столько блоков (12x → %d, 100x → %d, 10000x → %d), "
                            + "провал забирает %d и %d", p12, p100, p10000, s05, s001)
                    : String.format("блоки: постановка не равна множителю (%d/%d/%d, отбор %d/%d)",
                            p12, p100, p10000, s05, s001));

            // 1.7.0: закон «ровно множитель» по количеству.
            int q100 = 0;
            int q10000 = 0;
            boolean quantityLaw = false;
            try {
                Class<?> mining = Class.forName("com.solyanka.mechanics.MiningMechanic");
                java.lang.reflect.Method mineCount = mining.getMethod("mineCount", double.class, int.class);
                q100 = ((Number) mineCount.invoke(null, 100.0, 16384)).intValue();
                q10000 = ((Number) mineCount.invoke(null, 10000.0, 16384)).intValue();
                quantityLaw = q100 == 100 && q10000 == 10000;
            } catch (Throwable t) {
                quantityLaw = false;
            }
            (quantityLaw ? ok : fail).add(quantityLaw
                    ? String.format("закон: копка = ровно множитель (100x → %d блоков, 10000x → %d)", q100, q10000)
                    : String.format("закон: копка не равна множителю (%d / %d)", q100, q10000));

            // Скорость: ровно множитель, без полов и потолков (кроме технических).
            double v10k = 0.0;
            double v03 = 0.0;
            boolean speedLaw = false;
            try {
                Class<?> movement = Class.forName("com.solyanka.mechanics.MovementMechanic");
                java.lang.reflect.Method speedFactor = movement.getMethod("speedFactor", double.class);
                v10k = (Double) speedFactor.invoke(null, 10000.0);
                v03 = (Double) speedFactor.invoke(null, 0.001);
                speedLaw = Math.abs(v10k - 10000.0) < 1e-6 && Math.abs(v03 - 0.001) < 1e-9;
            } catch (Throwable t) {
                speedLaw = false;
            }
            (speedLaw ? ok : fail).add(speedLaw
                    ? String.format("скорость: ровно множитель (10000x → ×%.0f, 0.001x → ×%s) и держится до смены",
                            v10k, "0.001")
                    : String.format("скорость: не равна множителю (%.3f / %.5f)", v10k, v03));

            // Сердца (1.7.1): жёлтые (поглощение), +m сердец = 2m HP, без потолка.
            double h100 = 0.0;
            double h10k = 0.0;
            boolean heartsLaw = false;
            try {
                Class<?> incoming = Class.forName("com.solyanka.mechanics.IncomingDamageMechanic");
                java.lang.reflect.Method hearts = incoming.getDeclaredMethod("heartsBonus", double.class);
                hearts.setAccessible(true);
                h100 = (Double) hearts.invoke(null, 100.0);
                h10k = (Double) hearts.invoke(null, 10000.0);
                heartsLaw = Math.abs(h100 - 200.0) < 1e-6 && Math.abs(h10k - 20000.0) < 1e-6;
            } catch (Throwable t) {
                heartsLaw = false;
            }
            (heartsLaw ? ok : fail).add(heartsLaw
                    ? String.format("сердца: +m жёлтых сердец (100x → %.0f HP, 10000x → %.0f HP)", h100, h10k)
                    : String.format("сердца: не по закону (%.1f / %.1f HP)", h100, h10k));

            // Ведро (1.7.1): ровно множитель источников, а не «сколько влезло».
            int b100 = 0;
            int b10k = 0;
            boolean bucketLaw = false;
            try {
                Class<?> bucket = Class.forName("com.solyanka.mechanics.BucketMechanic");
                java.lang.reflect.Method sources = bucket.getMethod("sourceCount", double.class);
                b100 = ((Number) sources.invoke(null, 100.0)).intValue();
                b10k = ((Number) sources.invoke(null, 10000.0)).intValue();
                bucketLaw = b100 == 100 && b10k == 10000;
            } catch (Throwable t) {
                bucketLaw = false;
            }
            (bucketLaw ? ok : fail).add(bucketLaw
                    ? String.format("ведро: ровно множитель источников (100x → %d, 10000x → %d)", b100, b10k)
                    : String.format("ведро: не равно множителю (%d / %d)", b100, b10k));

            // Печь (1.7.1): ровно множитель ускорения.
            int f100 = 0;
            int f10k = 0;
            boolean furnaceLaw = false;
            try {
                Class<?> furnace = Class.forName("com.solyanka.mechanics.FurnaceMechanic");
                java.lang.reflect.Method factor = furnace.getMethod("factorFor", double.class);
                f100 = ((Number) factor.invoke(null, 100.0)).intValue();
                f10k = ((Number) factor.invoke(null, 10000.0)).intValue();
                furnaceLaw = f100 == 100 && f10k == 10000;
            } catch (Throwable t) {
                furnaceLaw = false;
            }
            (furnaceLaw ? ok : fail).add(furnaceLaw
                    ? String.format("печь: ровно множитель (100x → ×%d, 10000x → ×%d)", f100, f10k)
                    : String.format("печь: не равна множителю (%d / %d)", f100, f10k));

            // Крафт (1.7.1): один стак + излишки, поэтому 10 000 — это 10 000.
            int c10k = 0;
            boolean craftLaw = false;
            try {
                c10k = com.solyanka.core.Overflow.amount(10_000L, 16384);
                craftLaw = c10k == 10_000;
            } catch (Throwable t) {
                craftLaw = false;
            }
            (craftLaw ? ok : fail).add(craftLaw
                    ? String.format("крафт: излишки стаками — 10000x выдаёт %d предметов", c10k)
                    : String.format("крафт: выдаёт только %d из 10000", c10k));

            // Падение: регенерация с 1.5x, уровень растёт до V.
            StringBuilder chain = new StringBuilder();
            boolean regenOk = false;
            try {
                Class<?> fall2 = Class.forName("com.solyanka.mechanics.FallMechanic");
                java.lang.reflect.Method regen = fall2.getMethod("regenAmplifier", double.class);
                int r11 = ((Number) regen.invoke(null, 1.1)).intValue();
                int r15 = ((Number) regen.invoke(null, 1.5)).intValue();
                int r100 = ((Number) regen.invoke(null, 100.0)).intValue();
                int r10k = ((Number) regen.invoke(null, 10000.0)).intValue();
                regenOk = r11 == -1 && r15 == 0 && r100 == 2 && r10k == 4;
                chain.append(String.format("1.1x → %s, 1.5x → %d, 100x → %d, 10000x → %d",
                        r11 == -1 ? "нет" : String.valueOf(r11 + 1), r15 + 1, r100 + 1, r10k + 1));
            } catch (Throwable t) {
                regenOk = false;
            }
            (regenOk ? ok : fail).add(regenOk
                    ? "падение: Регенерация " + chain
                    : "падение: регенерация не по лестнице (" + chain + ")");

            // Стрелы: объём взрыва ровно в m раз, урон взрыва ровно в m раз.
            boolean blastLaw = false;
            String blastText = "";
            try {
                Class<?> arrowBundle3 = Class.forName("com.solyanka.multipliers.ArrowBundle");
                java.lang.reflect.Method radius3 = arrowBundle3.getMethod("explosionRadius", double.class);
                java.lang.reflect.Method power3 = arrowBundle3.getMethod("explosionPower", double.class);
                double r10k = (Double) radius3.invoke(null, 10000.0);
                double p10k = (Double) power3.invoke(null, 10000.0);
                blastLaw = Math.abs(p10k / 8.0 - 10000.0) < 1.0 && r10k > 40.0;
                blastText = String.format("радиус %.0f, урон взрыва %.0f (×%s базового)",
                        r10k, p10k, "10000");
            } catch (Throwable t) {
                blastLaw = false;
            }
            (blastLaw ? ok : fail).add(blastLaw
                    ? "стрелы: взрыв по закону — " + blastText
                    : "стрелы: взрыв не по закону (" + blastText + ")");

            int[] sphere = new int[scalingLadder.length];
            boolean sphereGrows = true;
            try {
                Class<?> mining = Class.forName("com.solyanka.mechanics.MiningMechanic");
                java.lang.reflect.Method radius = mining.getMethod("sphereRadius", double.class);
                for (int i = 0; i < scalingLadder.length; i++) {
                    sphere[i] = ((Number) radius.invoke(null, scalingLadder[i])).intValue();
                    if (i > 0 && sphere[i] <= sphere[i - 1]) {
                        sphereGrows = false;
                    }
                }
            } catch (Throwable t) {
                sphereGrows = false;
            }
            (sphereGrows ? ok : fail).add(sphereGrows
                    ? String.format("копка: сфера радиусом %d/%d/%d/%d (10x/100x/1000x/10000x)",
                            sphere[0], sphere[1], sphere[2], sphere[3])
                    : "копка: радиус сферы не растёт с множителем");
        }

        // 7. Модули и механики.
        int loadedModules = ModuleRegistry.ids().size();
        int mechanics = 0;
        for (Mechanic mechanic : MechanicRegistry.all()) {
            if (mechanic.isEnabled()) {
                mechanics++;
            }
        }
        // Ноль модулей (только ядро) и ноль механик (модуль мобов живёт миксинами)
        // — это нормальные состояния, а не поломка.
        ok.add("модулей загружено: " + loadedModules);
        ok.add("активных механик: " + mechanics);

        for (String line : ok) {
            source.sendFeedback(() -> Text.literal("[ok] " + line), false);
        }
        for (String line : fail) {
            source.sendError(Text.literal("[!] " + line));
        }
        source.sendFeedback(() -> Text.literal(String.format(
                "selftest: %d ok, %d fail", ok.size(), fail.size())), false);
        return fail.isEmpty() ? 1 : 0;
    }
}
