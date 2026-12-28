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
                "arrows.volleyFrom",
                "arrows.homingThreshold",
                "arrows.explosiveThreshold",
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

        // 6. Если установлен модуль стрел — его механика должна быть на месте.
        if (installed.contains("arrows")) {
            boolean hasArrowsMechanic = MechanicRegistry.findLoose("C-18") != null;
            (hasArrowsMechanic ? ok : fail).add(hasArrowsMechanic
                    ? "механика C-18 (стрельба) на месте"
                    : "модуль стрел загружен, но механика C-18 не зарегистрирована");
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
