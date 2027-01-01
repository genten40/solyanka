package com.solyanka.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Плоская модель конфигурации мода Solyanka.
 *
 * Все значения хранятся в одном дереве «секция → ключ → значение»
 * (например, "enchant.maxEnchantLevel" -> 255). Это позволяет:
 *  - свободно читать значения из любого места кода;
 *  - выполнять горячую перезагрузку (/solyanka reload) без пересоздания объектов;
 *  - записывать файл обратно с сохранением пользовательских правок и комментариев.
 *
 * Поддерживаемые типы: boolean, int, long, double, String.
 */
public final class SolyankaConfig {

    /** Значения конфигурации. */
    private final Map<String, Object> values = new LinkedHashMap<>();

    /** Комментарии к ключам (для генерации файла). */
    private final Map<String, String> comments = new LinkedHashMap<>();

    /** Ключи, которые пользователь явно задал в файле (их не перетирает пресет). */
    private final Set<String> userKeys = new HashSet<>();

    public static final List<String> PRESETS = List.of("vanilla_off", "balanced", "chaos", "apocalypse");

    // ------------------------------------------------------------------
    // Значения по умолчанию
    // ------------------------------------------------------------------

    /** Все известные ключи с дефолтными значениями. */
    public static SolyankaConfig defaults() {
        SolyankaConfig c = new SolyankaConfig();

        // ------------------------- Глобальные -------------------------
        c.putBool("master", true, "Главный выключатель мода (false — полное ванильное поведение)");
        c.putStr("preset", "balanced", "Пресет: vanilla_off | balanced | chaos | apocalypse");

        // ---------------------- Модули (отдельные jar) -----------------
        c.putBool("module.multipliers", true,
                "Модуль «Множители» (solyanka-multipliers): механики C-01…C-35 без зачарований и стрел");
        c.putBool("module.enchant", true,
                "Модуль «Зачарования» (solyanka-enchant): модуль A, C-24, C-25, C-33");
        c.putBool("module.mobs", true,
                "Модуль «Умные мобы» (solyanka-mobs): модуль E");
        c.putBool("module.arrows", true,
                "Модуль «Особые стрелы» (solyanka-arrows): модуль F и C-18");

        // --------------------- Модуль A: зачарования -------------------
        c.putInt("enchant.maxEnchantLevel", 255,
                "Потолок уровня зачарований (safe: 1..255, experimental: до experimentalCap)");
        c.putStr("enchant.mode", "safe", "Режим: safe (потолок 255) | experimental (потолок experimentalCap)");
        c.putInt("enchant.experimentalCap", 1_000_000, "Потолок уровня чар в experimental-режиме");
        c.putInt("enchant.maxAnvilCost", Integer.MAX_VALUE,
                "Максимальная стоимость операции в наковальне (снимает «Too Expensive!»)");
        c.putStr("enchant.combineMode", "sum", "Объединение одинаковых чар: vanilla (L+1) | sum (L+L=2L)");
        c.putStr("enchant.repairCostMode", "flat", "Штраф repair_cost: vanilla | flat | disabled");
        c.putInt("enchant.repairCostFlatValue", 0, "Значение repair_cost в режиме flat");
        c.putBool("enchant.uncapEffects", true, "Снятие эффективных капов чар (защита, падение, Lure, Quick Charge)");
        c.putBool("enchant.allowIncompatible", true,
                "Разрешить несовместимые чары в наковальне (Защита + Огнеупорность и т.п.)");
        c.putInt("enchant.multishotMaxArrows", 15,
                "Мульти-выстрел: максимум снарядов при высоком уровне чара (1 уровень = 3, 2 = 5, …)");
        c.putDouble("enchant.maxDamageReductionPercent", 95.0,
                "Предохранитель: максимальное снижение урона защитой, %");
        c.putBool("enchant.arabicNumerals", true, "Показывать уровни > 10 арабскими цифрами");

        // ---------------------- Модуль B: множители --------------------
        c.putStr("multiplier.weights", "default_table",
                "Таблица весов: default_table (удача 45 % / неудача 45 % / ровно 1x 10 %)"
                        + " | classic_table (как в 1.2.x: 80 % ровно 1x)"
                        + " | chaos_table | apocalypse_table");
        c.putBool("multiplier.messages", true, "Показывать сообщение в Actionbar о выпавшем множителе");
        c.putBool("multiplier.sounds", true, "Проигрывать звук при множителе, отличном от 1.0");
        c.putBool("multiplier.allowMobActions", false, "Разрешить броски для действий мобов (по умолчанию выкл.)");
        c.putBool("multiplier.allowAutomation", false, "Разрешить броски для воронок/диспенсеров/автоферм");
        c.putInt("multiplier.actionRollTicks", 2,
                "Сколько тиков общий множитель действия считается «тем же» действием");
        c.putBool("multiplier.pityEnabled", true,
                "Компенсация: после серии неудач следующий бросок становится удачным");
        c.putInt("multiplier.pityStreak", 3,
                "Компенсация: сколько неудач подряд терпеть до гарантированной удачи");

        // --------- Баланс удачи и неудачи: штрафы у механик ------------
        c.putBool("balance.penalties", true,
                "Неудачный множитель (m < 1) даёт ощутимый штраф, а не просто отсутствие бонуса");
        c.putBool("balance.extremeEffects", false, "Крайние множители навешивают общие эффекты (старое поведение)");
        c.putBool("balance.mishaps", true,
                "Уникальные провалы механик: у каждой механики свой вред (тупится кирка, рвётся крыло, травит зелье...)");
        c.putDouble("balance.mishapScale", 1.0,
                "Сила урона в провалах (1.0 — расчётный баланс, 0.5 — мягче, 2.0 — жёстче)");
        c.putDouble("balance.mishapCap", 40.0,
                "Потолок урона за один провал (40 = две полоски здоровья, хватает, чтобы убить)");
        c.putBool("balance.events", true,
                "Титулы и эффекты на крайних значениях: 100x «очень круто», 1000x «дар», 0.01x «очень плохо», 0.001x «карма»");

        // ------------------- Производительность и защита ---------------
        c.putInt("performance.blocksPerTick", 256, "Лимит блоков на тик для массовых операций");
        c.putInt("performance.maxQueueBlocks", 16384, "Максимум блоков в очереди за одно событие");
        c.putInt("performance.maxShapeBlocks", 32768, "Максимум позиций в одной форме (сфера/тоннель)");
        c.putInt("performance.maxShapeRadius", 64, "Максимальный радиус сферы/области");
        c.putBool("performance.tpsGuard", true, "Включать TPS-Guard (снижение бюджетов при просадке)");
        c.putDouble("performance.tpsGuardThreshold", 18.0, "Порог TPS для TPS-Guard");
        c.putBool("performance.respectMobGriefing", true, "Уважать gamerule mobGriefing в действиях мобов");
        c.putBool("performance.respectSpawnProtection", true, "Уважать spawn protection / приваты сервера");
        c.putStr("performance.extraProtectedBlocks",
                "minecraft:bedrock,minecraft:barrier,minecraft:end_portal_frame,minecraft:command_block,"
                        + "minecraft:chain_command_block,minecraft:repeating_command_block,minecraft:structure_block,"
                        + "minecraft:jigsaw,minecraft:end_portal,minecraft:nether_portal",
                "Дополнительный чёрный список блоков (через запятую)");

        // ------------------------ Модуль E: мобы -----------------------
        c.putStr("smartMobs.mode", "smart", "Режим умных мобов: off | smart | apocalypse");
        c.putDouble("smartMobs.aiBudgetMsPerTick", 3.0, "Бюджет умного ИИ (мс на тик на весь мир)");
        c.putInt("smartMobs.smartRadius", 48, "Радиус активности умного ИИ вокруг игрока (блоков)");
        c.putInt("smartMobs.memoryTicks", 200, "Сколько тиков моб помнит последнюю позицию цели");
        c.putBool("smartMobs.skeletonMelee", true, "Скелеты переходят в ближний бой на дистанции ≤ 4 блока");
        c.putBool("smartMobs.skeletonPrecision", true, "Скелеты стреляют с упреждением и меньшим разбросом");
        c.putBool("smartMobs.skeletonVolley", true, "Скелеты координируют залпы (до 4 скелетов)");
        c.putInt("smartMobs.volleySize", 4, "Максимальное число скелетов в залпе");
        c.putBool("smartMobs.zombieMiner", true, "Зомби-шахтёр прокапывает путь к цели");
        c.putBool("smartMobs.zombieRunner", true, "Зомби-бегун двигается со скоростью детёныша");
        c.putBool("smartMobs.zombieJumper", true, "Зомби-прыгун преодолевает разрывы и уступы");
        c.putBool("smartMobs.zombieLoot", true, "Зомби подбирают лучшую экипировку с земли");
        c.putInt("smartMobs.minerBlocksPerTick", 2, "Сколько блоков зомби-шахтёр ломает за тик");
        c.putBool("smartMobs.endermanReach", true, "Эндермены бьют с дистанции до 4.5 блоков");
        c.putBool("smartMobs.endermanBoat", true, "Эндермены гребут в лодке к цели");
        c.putBool("smartMobs.endermanBlocks", true, "Эндермены строят мосты/столбы несомым блоком");
        c.putBool("smartMobs.endermanBedSteal", true, "Эндермены крадут кровать у спящего игрока");
        c.putBool("smartMobs.spiderWeb", true, "Пауки ставят паутину");
        c.putInt("smartMobs.spiderWebCharges", 3, "Заряды паутины у паука");
        c.putInt("smartMobs.spiderWebLifetimeSeconds", 60, "Время автоочистки паутины, секунд");
        c.putBool("smartMobs.creeperStealth", true, "Криперы подкрадываются, пока игрок не смотрит");
        c.putDouble("smartMobs.creeperStealthRange", 24.0, "Дистанция стелса крипера");
        c.putBool("smartMobs.witchHeal", true, "Ведьмы лечат союзников (нежить — зельем урона)");
        c.putDouble("smartMobs.witchHealRange", 16.0, "Радиус поиска раненых союзников у ведьмы");
        c.putBool("smartMobs.everyHostile", true, "Уникальная тактика для каждого враждебного моба (E8)");

        // ---------------------- Модуль F: стрелы ----------------------
        c.putBool("arrows.takeOverShooting", false,
                "Мод «Стрелы» перехватывает стрельбу: иксы на стрелы не действуют (включается автоматически, когда у мода стрел появятся свои механики)");
        c.putBool("arrows.enabled", true, "Включить особые стрелы (самонаводящиеся и взрывные)");
        c.putInt("arrows.homingThreshold", 3, "Мод «Стрелы»: множитель, с которого стрела самонаводящаяся (задел на GEN-7)");
        c.putInt("arrows.explosiveThreshold", 10, "Мод «Стрелы»: множитель, с которого стрела взрывная (задел на GEN-7)");
        c.putDouble("arrows.volleyFrom", 1.1, "Иксы (C-18): с какого множителя из лука вылетает вторая стрела");
        c.putInt("arrows.homingTurnDegPerTick", 4, "Максимальный доворот самонаводящейся стрелы за тик, градусы");
        c.putDouble("arrows.homingRange", 32.0, "Максимальная дистанция самонаведения");
        c.putDouble("arrows.skeletonSpawnChance", 0.08, "Шанс, что скелет будет стрелять особой стрелой");
        c.putBool("arrows.explosiveBreakBlocks", false, "Разрушают ли взрывные стрелы блоки");
        c.putDouble("arrows.explosiveRadius", 3.0, "Радиус взрыва особой стрелы");
        c.putDouble("arrows.explosiveDamage", 8.0, "Урон взрыва особой стрелы");
        c.putInt("arrows.specialLifetimeTicks", 2400, "Время жизни особых стрел, выданных игроку (тиков)");

        // -------------------- Модуль C: 35 механик ---------------------
        String[][] mechanics = {
                {"C01_mining", "C-01", "Копание блока (тоннель 3×3, сфера при m ≥ 500)"},
                {"C02_block_drop", "C-02", "Дроп с блока умножается на m"},
                {"C03_melee_damage", "C-03", "Удар по мобу (урон и отражение)"},
                {"C04_fall_damage", "C-04", "Падение (подброс или повышенный урон)"},
                {"C05_block_place", "C-05", "Постановка блока (линия/стена/куб)"},
                {"C06_swimming", "C-06", "Плавание (ускорение и рывок)"},
                {"C07_experience", "C-07", "Опыт (значение орба)"},
                {"C08_mob_loot", "C-08", "Лут с мобов"},
                {"C09_plant_growth", "C-09", "Рост растений (стадии в радиусе)"},
                {"C10_animal_breed", "C-10", "Размножение животных (число детёнышей)"},
                {"C11_potions", "C-11", "Зелья (длительность эффекта)"},
                {"C12_mining_speed", "C-12", "Скорость добычи (временный баф)"},
                {"C13_critical_hit", "C-13", "Критический удар (шанс и сила)"},
                {"C14_crafting", "C-14", "Крафт (результат умножается) — по умолчанию выкл."},
                {"C15_furnace", "C-15", "Печка и варочная стойка (ускорение процесса)"},
                {"C16_fishing", "C-16", "Рыбалка (улов умножается)"},
                {"C17_food", "C-17", "Еда (насыщение умножается)"},
                {"C18_shooting", "C-18", "Стрельба из лука/арбалета (пучок, автонаводка, взрывы)"},
                {"C19_explosions", "C-19", "Взрывы (сила умножается, кап радиуса 32)"},
                {"C20_shield_block", "C-20", "Блокирование щитом"},
                {"C21_healing", "C-21", "Лечение"},
                {"C22_trading", "C-22", "Торговля (скидка/дополнительные товары)"},
                {"C23_teleport", "C-23", "Телепортация (эндер-перл, хорус)"},
                {"C24_enchanting", "C-24", "Зачарование в столе (уровень чар умножается)"},
                {"C25_anvil_repair", "C-25", "Ремонт в наковальне (прочность умножается)"},
                {"C26_elytra", "C-26", "Элитры (ускорение полёта)"},
                {"C27_jump", "C-27", "Прыжок (только высота, без плавного падения)"},
                {"C28_movement", "C-28", "Передвижение (скорость бега/ходьбы)"},
                {"C29_shearing", "C-29", "Стрижка овец"},
                {"C30_bonemeal", "C-30", "Костная мука (радиус действия)"},
                {"C31_buckets", "C-31", "Вёдра (несколько источников)"},
                {"C32_taming", "C-32", "Приручение (шанс)"},
                {"C33_grindstone", "C-33", "Точило (возвращаемый опыт)"},
                {"C34_incoming_damage", "C-34", "Входящий урон (обратная полярность)"},
                {"C35_sleep", "C-35", "Сон (бонусные эффекты, пропуск ночи)"}
        };
        for (String[] mechanic : mechanics) {
            c.putBool("mechanics." + mechanic[0], !"C14_crafting".equals(mechanic[0]),
                    mechanic[1] + " " + mechanic[2]);
        }

        // Параметры отдельных механик
        c.putInt("mechanics.C01_maxBlocks", 16384, "C-01: максимум блоков за одно событие");
        c.putInt("mechanics.C01_sphereThreshold", 500, "C-01: с какого множителя копается сфера");
        c.putInt("mechanics.C01_sphereRadius", 16, "C-01: максимальный радиус сферы");
        c.putDouble("mechanics.C01_minMultiplierToBreak", 0.05, "C-01: при m ≤ этого значения блок не ломается");
        c.putInt("config.version", 2, "Версия схемы конфига (нужна для авто-обновления значений)");
        c.putInt("mechanics.C02_dropCap", 16384, "C-02: потолок предметов за раз (закон: ровно в m раз больше)");
        c.putInt("mechanics.C03_damageCap", 1000000000, "C-03: потолок урона (1.7.0: снят, урон = ровно ×m)");
        c.putDouble("mechanics.C03_reflectMultiplier", 1.0, "C-03: коэффициент отражения урона при m < 1");
        c.putInt("mechanics.C04_maxLaunch", 120, "C-04: максимальная высота подброса (блоки)");
        c.putDouble("mechanics.C04_regenFrom", 1.5, "C-04: с какого множителя падение даёт Регенерацию");
        c.putInt("mechanics.C05_maxBlocks", 12000, "C-05: потолок постройки (сколько x — столько блоков)");
        c.putDouble("mechanics.C06_maxSpeedMultiplier", 10.0, "C-06: кап ускорения плавания");
        c.putInt("mechanics.C06_boostTicks", 60, "C-06: длительность ускорения плавания (тиков)");
        c.putInt("mechanics.C07_xpCap", 1000000, "C-07: потолок опыта за один орб (1.7.0: поднят)");
        c.putInt("mechanics.C09_maxStages", 16, "C-09: максимум стадий роста");
        c.putInt("mechanics.C09_maxRadius", 64, "C-09: потолок радиуса роста (площадь = ровно m)");
        c.putInt("mechanics.C10_maxBabies", 64, "C-10: потолок детёнышей (по закону — ровно m)");
        c.putInt("mechanics.C11_maxDurationHours", 8, "C-11: кап длительности эффекта (часы)");
        c.putInt("mechanics.C12_boostTicks", 100, "C-12: длительность бафа скорости добычи (тиков)");
        c.putDouble("mechanics.C13_maxCritChance", 0.75, "C-13: максимальный шанс крита");
        c.putDouble("mechanics.C14_cap", 16384, "C-14: потолок крафта за раз (излишки — стаками)");
        c.putInt("mechanics.C15_maxAccelerationTicks", 1200, "C-15: кап ускорения плавки/варки (тиков)");
        c.putInt("mechanics.C15_maxFactor", 10000, "C-15: потолок «за раз» для плавки (по закону ×m)");
        c.putInt("mechanics.C18_maxArrows", 256, "C-18: максимум стрел в пучке");
        c.putDouble("mechanics.C18_selfDamageBase", 6.0,
                "C-18: сила урона, когда провал разворачивает стрелу в стрелка");
        c.putDouble("mechanics.C18_volleyFrom", 1.1, "C-18: с какого множителя стрел больше одной");
        c.putDouble("mechanics.C18_homingThreshold", 3.0, "C-18: с какого множителя весь пучок самонаводится");
        c.putDouble("mechanics.C18_explosiveThreshold", 10.0, "C-18: с какого множителя весь пучок взрывается");
        c.putDouble("mechanics.C18_homingTurnDegPerTick", 6.0, "C-18: доворот самонаводящейся стрелы, градусы за тик");
        c.putDouble("mechanics.C18_homingRange", 40.0, "C-18: радиус самонаведения");
        c.putDouble("mechanics.C18_explosionRadiusBase", 2.5, "C-18: базовый радиус взрыва стрелы");
        c.putDouble("mechanics.C18_explosionRadiusPerLog", 1.2, "C-18: прибавка радиуса на каждый порядок множителя");
        c.putDouble("mechanics.C18_explosionRadiusMax", 64.0, "C-18: потолок радиуса взрыва (объём = ровно m)");
        c.putBool("mechanics.C18_explosiveBreakBlocks", false, "C-18: разрушают ли взрывы стрел блоки");
        c.putInt("mechanics.C18_explosionsPerTick", 24, "C-18: максимум взрывов стрел за тик");
        c.putDouble("mechanics.C18_explosionPowerBase", 2.0, "C-18: базовая сила взрыва стрелы");
        c.putDouble("mechanics.C18_explosionPowerPerLog", 1.5, "C-18: прибавка силы взрыва на каждый порядок множителя");
        c.putDouble("mechanics.C18_explosionPowerMax", 10000000.0, "C-18: потолок урона взрыва (урон = ровно ×m)");
        c.putDouble("mechanics.C18_maxDamage", 1000000000.0, "C-18: потолок урона стрелы (1.7.0: снят, урон = ровно ×m)");
        c.putInt("mechanics.C19_maxRadius", 1024, "C-19: потолок силы взрыва (по закону ×m)");
        c.putDouble("mechanics.C19_minPower", 0.15, "C-19: минимум силы взрыва при неудаче (доля)");
        c.putDouble("mechanics.C20_maxWear", 20.0, "C-20: во сколько раз быстрее изнашивается щит при неудаче");
        c.putDouble("mechanics.C26_dragFactor", 0.5, "C-26: доля скорости элитр при неудаче");
        c.putDouble("mechanics.C28_minFactor", 0.25, "C-28: минимальная доля скорости при неудаче");
        c.putDouble("mechanics.C34_maxIncrease", 20.0, "C-34: во сколько раз больше урона по игроку при неудаче");
        c.putInt("mechanics.C34_heartsSeconds", 60, "C-34: сколько секунд держатся доп. сердца");
        c.putDouble("mechanics.C34_heartsCap", 0.0, "C-34: потолок доп. здоровья (0 = без потолка, сердца = ровно m)");
        c.putBool("mechanics.C23_enderPearl", false,
                "C-23: действует ли множитель на эндер-пёрл (по умолчанию нет)");
        c.putInt("mechanics.C23_maxTeleport", 64, "C-23: кап дополнительной дистанции телепортации");
        c.putInt("mechanics.C26_boostTicks", 100, "C-26: длительность ускорения полёта (тиков)");
        c.putInt("mechanics.C28_cooldownTicks", 1200, "C-28: как редко меняется скорость (тиков; 1200 = раз в 60 с)");
        c.putInt("mechanics.C35_bonusTicks", 600, "C-35: длительность бонусных эффектов после сна");
        c.putInt("mechanics.C09_maxBlocks", 16384, "C-09/C-30: потолок растений за раз (по закону ×m)");
        c.putInt("mechanics.C11_maxAmplifier", 255, "C-11: кап амплификатора эффекта (обычно растёт логарифмически)");
        c.putInt("mechanics.C17_foodCap", 1000000, "C-17: потолок насыщения (по закону ×m)");
        c.putInt("mechanics.C20_shieldCap", 1024, "C-20: кап поглощения урона щитом");
        c.putInt("mechanics.C21_healCap", 1000000, "C-21: потолок лечения (1.7.0: по закону ×m)");
        c.putInt("mechanics.C22_cap", 16384, "C-22: потолок товаров за сделку (излишки — стаками)");
        c.putDouble("mechanics.C26_maxFlightSpeed", 2.5, "C-26: кап скорости полёта на элитрах (блоков за тик)");
        c.putInt("mechanics.C30_maxRadius", 64, "C-30: максимальный радиус костной муки");
        c.putInt("mechanics.C31_maxSources", 10000, "C-31: максимум источников из одного ведра (по закону ×m)");
        c.putInt("mechanics.C34_incomingCap", 1024, "C-34: кап входящего урона");
        return c;
    }

    // ------------------------------------------------------------------
    // API доступа
    // ------------------------------------------------------------------

    public void putBool(String key, boolean v, String comment) { put(key, v, comment); }
    public void putInt(String key, int v, String comment) { put(key, v, comment); }
    public void putLong(String key, long v, String comment) { put(key, v, comment); }
    public void putDouble(String key, double v, String comment) { put(key, v, comment); }
    public void putStr(String key, String v, String comment) { put(key, v, comment); }

    private void put(String key, Object value, String comment) {
        values.put(key, value);
        if (comment != null) {
            comments.put(key, comment);
        }
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }

    public Object get(String key) {
        return values.get(key);
    }

    public boolean getBool(String key) {
        Object o = values.get(key);
        return o instanceof Boolean b && b;
    }

    public int getInt(String key) {
        Object o = values.get(key);
        if (o instanceof Number n) {
            return n.intValue();
        }
        return 0;
    }

    public long getLong(String key) {
        Object o = values.get(key);
        if (o instanceof Number n) {
            return n.longValue();
        }
        return 0L;
    }

    public double getDouble(String key) {
        Object o = values.get(key);
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        return 0.0;
    }

    public String getStr(String key) {
        Object o = values.get(key);
        return o == null ? "" : String.valueOf(o);
    }

    /** Список строк из значения через запятую. */
    public String[] getCsv(String key) {
        String raw = getStr(key);
        if (raw.isBlank()) {
            return new String[0];
        }
        return raw.split("\\s*,\\s*");
    }

    public void setRaw(String key, Object value) {
        values.put(key, value);
    }

    public void setUserValue(String key, Object value) {
        values.put(key, value);
        userKeys.add(key);
    }

    public boolean isUserKey(String key) {
        return userKeys.contains(key);
    }

    public void markUserKey(String key) {
        userKeys.add(key);
    }

    public Object remove(String key) {
        return values.remove(key);
    }

    public Map<String, Object> allValues() {
        return values;
    }

    public Map<String, String> allComments() {
        return comments;
    }

    public List<String> keys() {
        return new ArrayList<>(values.keySet());
    }

    public SolyankaConfig copy() {
        SolyankaConfig c = new SolyankaConfig();
        c.values.putAll(values);
        c.comments.putAll(comments);
        c.userKeys.addAll(userKeys);
        return c;
    }
}
