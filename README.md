![build](https://github.com/genten40/solyanka/actions/workflows/build.yml/badge.svg)
![smoke](https://github.com/genten40/solyanka/actions/workflows/smoke.yml/badge.svg)

# Solyanka

Мод для **Minecraft 1.20.1 (Fabric)**, реализующий ТЗ «Иксы»:
систему случайных множителей (`×0.01 … ×10000`), снятие лимитов зачарований и наковальни,
35 игровых механик, умных мобов и особые стрелы.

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
src/main/java/com/solyanka/
├── SolyankaMod.java            точка входа: конфиг → механики → события → команды
├── command/                    /solyanka stats|list|roll|toggle|reload|preset
├── config/                     SolyankaConfig (модель), ConfigManager (toml, hot reload)
├── core/                       ядро: множители, очередь тиков, TPS-Guard, дроп, состояния игрока
├── enchant/                    EnchantLimits — капы, режимы, имена чар
├── events/                     FabricEvents (Fabric API → хуки), MechanicHooks (диспетчер)
├── mechanics/                  35 классов механик C-01 … C-35
├── mixin/                      внедрения в ванильные классы (только Inject/Redirect/аксессоры)
├── net/                        канал solyanka:multiplier (Actionbar)
├── registry/                   Mechanic, AbstractMechanic, MechanicRegistry, MechanicBootstrap
│   └── trigger/                17 интерфейсов-триггеров (MiningListener, DropListener, …)
├── smart/                      SmartBrain, ZombieVariants, SkeletonMeleeGoal (модуль E)
└── util/                       текстовые помощники
src/main/resources/
├── fabric.mod.json
├── solyanka.mixins.json
└── assets/solyanka/lang/ru_ru.json
```

### Как добавить свою механику

1. Создать класс в `mechanics/`, наследующий `AbstractMechanic`, и реализовать нужный
   триггер-интерфейс из `registry/trigger/` (например `MiningListener`).
2. Зарегистрировать его одной строкой в `registry/MechanicBootstrap#registerAll`.
3. Добавить ключ `mechanics.<Имя>` в `config/SolyankaConfig#defaults` — он же станет
   переключателем в конфиге и в `/solyanka toggle`.

Больше ничего менять не нужно: бросок множителя, уведомление в Actionbar, проверка
включённости и запрет рекурсии выполняются в `AbstractMechanic` / `MechanicHooks`.

## Требования по производительности

- массовые операции (копание, постройка) идут через `core/TickQueue` — не более
  `performance.blocksPerTick` (256) блоков за тик, не более `performance.maxQueueBlocks` (4096) на событие;
- все действия — только в загруженных чанках, без принудительной загрузки;
- умный ИИ — не более 3 мс на тик с учётом `TPS-Guard` (при TPS < 18 бюджеты снижаются);
- уважаются `mobGriefing`, spawn protection и приваты сервера (`core/BlockOps#canModify`).

## Лицензия

MIT.
