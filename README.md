![build](https://github.com/genten40/solyanka/actions/workflows/build.yml/badge.svg)
![smoke](https://github.com/genten40/solyanka/actions/workflows/smoke.yml/badge.svg)

# Solyanka

Набор модов для **Minecraft 1.20.1 (Fabric)**, реализующий ТЗ «Иксы»:
система случайных множителей (`×0.01 … ×10000`), снятие лимитов зачарований и наковальни,
35 игровых механик, умные мобы и особые стрелы.

С версии **1.1.0** проект разделён на **ядро + 4 независимых мода** — можно ставить
любой набор (ядро обязательно):

| Файл | Что даёт | Зависимости |
|---|---|---|
| `solyanka-core-1.1.0.jar` | каркас: конфиг, реестр механик, ядро множителей, статистика, команды, события | Fabric API |
| `solyanka-multipliers-1.1.0.jar` | **иксы**: 31 механика C-01…C-35 (копание, дроп, урон, плавка, крафт, зелья, торговля…) | core |
| `solyanka-enchant-1.1.0.jar` | **зачарования**: модуль A целиком + C-24, C-25, C-33 | core |
| `solyanka-mobs-1.1.0.jar` | **умные мобы**: модуль E (память, тактики, варианты зомби, паутина, кража кровати) | core |
| `solyanka-arrows-1.1.0.jar` | **стрелы**: модуль F + C-18 (залп, самонаведение, взрыв) | core |

Каждый модуль подключает свои миксины сам: не поставили модуль — в игре нет ни одной
его правки ванильных классов. Выключить модуль, не удаляя файл: `/solyanka module mobs off`.

- **Сборка:** [`BUILD.md`](BUILD.md)
- **Архитектура:** [`ARCHITECTURE.md`](ARCHITECTURE.md)
- **Чек-лист приёмки:** [`ACCEPTANCE.md`](ACCEPTANCE.md)
- **Ручные тесты:** [`TESTPLAN.md`](TESTPLAN.md)
- **Проверка «с нуля», простыми шагами:** [`КАК-ПРОВЕРИТЬ.md`](КАК-ПРОВЕРИТЬ.md)
- **Скачать готовый jar:** [Releases](https://github.com/genten40/solyanka/releases/latest)

## Что делает мод

| Модуль | Содержание |
|---|---|
| **A** | Безлимитные зачарования: уровни до 255 (safe) / 1 000 000 (experimental), снятие «Too Expensive!», режимы `repair_cost`, `combineMode = sum`, снятие эффективных капов (Protection/Fall/Lure/Quick Charge) с предохранителем 95 % |
| **B** | Ядро множителей: таблица весов с лог-равномерным распределением и медианой 1.0, Actionbar-уведомления по тирам, запрет рекурсии, только действия игрока |
| **C** | 35 механик: копание тоннелей/сфер, дроп ×m, урон и отражение, подброс при падении, постройка блоков, плавание, опыт, лут, рост растений, размножение, зелья, криты, крафт, печи, рыбалка, еда, залпы стрел, взрывы, щит, лечение, торговля, телепорт, стол зачарований, наковальня, элитры, прыжок, передвижение, стрижка, костная мука, вёдра, приручение, точило, входящий урон, сон |
| **D** | Изоляция от `Upgrader items`: множители не применяются внутри чужих GUI, зависимость мягкая (`suggests`) |
| **E** | Умные мобы без новых сущностей: память о цели, упреждение, бюджет 3 мс/тик, радиус 48; скелеты (меткость, ближний бой, залпы), зомби (шахтёр/бегун/прыгун/сборщик), эндермены (рука 4.5, лодки, блоки, кража кровати), пауки (паутина), криперы (стелс), ведьмы (лечение отряда) |
| **F** | Особые стрелы через флаги в данных сущности: самонаводящиеся (доворот ≤4°/тик, отключаются по видимости) и взрывные; без новых предметов |

## Структура проекта

```
core/            solyanka-core            (id: solyanka)
├── api/         SolyankaModule, ModuleRegistry — контракт модулей
├── command/     /solyanka stats|list|modules|module|roll|toggle|force|forceclear|reload|preset
├── config/      SolyankaConfig (все ключи, включая 35 механик), ConfigManager (toml, hot reload)
├── core/        множители, состояния игрока, очередь тиков, TPS-Guard, дроп, контексты
├── events/      FabricEvents (Fabric API → хуки), MechanicHooks (диспетчер по ID механики)
├── mixin/       аксессоры печи/варочной стойки (нужны ядру)
├── net/         канал solyanka:multiplier (Actionbar)
├── registry/    Mechanic, AbstractMechanic, MechanicRegistry (+ привязка к модулю)
└── util/
multipliers/     solyanka-multipliers     (id: solyanka_multipliers)
├── mechanics/   31 механика множителей
└── mixin/       15 внедрений (копание, дроп, урон, печи, зелья, TNT, торговля, овцы…)
enchant/         solyanka-enchant         (id: solyanka_enchant)
├── enchant/     EnchantLimits
├── mechanics/   C-24, C-25, C-33
└── mixin/       10 внедрений (стол, наковальня, точило, ItemStack, Quick Charge) + client/AnvilScreen
mobs/            solyanka-mobs            (id: solyanka_mobs)
├── smart/       SmartBrain, ZombieVariants, SkeletonMeleeGoal
└── mixin/       4 внедрения (скелет, зомби, MeleeAttackGoal, MobEntity)
arrows/          solyanka-arrows          (id: solyanka_arrows)
├── mechanics/   C-18
└── mixin/       2 внедрения (ArrowEntity, ArrowEntitySpawn)
```

Каждый подпроект — отдельный Loom-мод со своим `fabric.mod.json` и своим
mixin-конфигом; зависимость от ядра — `modImplementation project(':core')`.

### Как добавить свою механику

1. Создать класс в `multipliers/mechanics/` (или в своём модуле), наследующий
   `AbstractMechanic`, и реализовать нужный триггер-интерфейс из `registry/trigger/`.
2. Добавить его одной строкой в `List.of(...)` внутри `onInitialize()` модуля
   (`MultipliersModule`, `EnchantModule`, …).
3. Добавить ключ `mechanics.<Имя>` в `core/config/SolyankaConfig#defaults` — он же станет
   переключателем в конфиге и в `/solyanka toggle`.

Новый модуль = новый подпроект с `fabric.mod.json`, точкой входа `"solyanka"` и классом,
реализующим `com.solyanka.api.SolyankaModule` (регистрация через
`ModuleRegistry.register(this, List.of(...))`). Ядро найдёт его само.

Больше ничего менять не нужно: бросок множителя, уведомление в Actionbar, проверка
включённости и запрет рекурсии выполняются в `AbstractMechanic` / `MechanicHooks`.

## Требования по производительности

- массовые операции (копание, постройка) идут через `core/TickQueue` — не более
  `performance.blocksPerTick` (256) блоков за тик, не более `performance.maxQueueBlocks` (16384) на событие и `performance.maxShapeBlocks` (32768) на форму;
- все действия — только в загруженных чанках, без принудительной загрузки;
- умный ИИ — не более 3 мс на тик с учётом `TPS-Guard` (при TPS < 18 бюджеты снижаются);
- уважаются `mobGriefing`, spawn protection и приваты сервера (`core/BlockOps#canModify`).

## Команды

```
/solyanka stats                     статистика бросков (всего / с иксами / подавлено / max / min)
/solyanka list                     35 механик с состоянием
/solyanka modules                  модули: включён/выключен, число механик
/solyanka module <имя> on|off      выключить модуль целиком (multipliers|enchant|mobs|arrows)
/solyanka roll <механика>          сделать бросок вручную
/solyanka toggle <механика> on|off включить/выключить механику
/solyanka force <механика> <×> [сек]  принудительный множитель (для тестов)
/solyanka forceclear              снять все принудительные множители
/solyanka reload                   перечитать конфиг
/solyanka preset vanilla_off|balanced|chaos|apocalypse
```

## Лицензия

MIT.
