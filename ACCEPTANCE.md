# Чек-лист приёмки мода Solyanka

Документ сопоставляет пункты ТЗ с реализацией и даёт ручной сценарий проверки.
Формат: **пункт ТЗ → где реализовано → как проверить**.

Обозначения статуса:
- ✅ реализовано, компилируется и (где применимо) проверено на dev-сервере;
- 🧪 реализовано, требует ручной проверки в игровом клиенте (в песочнице без клиента проверить нельзя);
- ⚠️ ограничение, о котором нужно знать при приёмке.

## 0. Автоматические проверки

| Проверка | Команда | Результат в этой итерации |
|---|---|---|
| Сборка | `./gradlew build` (в песочнице: `gradle --offline build`) | ✅ `BUILD SUCCESSFUL`, артефакт `artifacts/solyanka-1.0.0.jar` (212 КБ) |
| Компиляция без предупреждений | `gradle --offline compileJava --rerun-tasks` | ✅ 0 ошибок, 0 предупреждений (только note про deprecated API в `BlockOps`) |
| Применение всех миксинов | запуск dev-сервера `gradle runServer` | ✅ `Done (7.673s)!`, ошибок инъекций нет (прогон на ревизии без изменений в миксинах относительно финальной) |
| Инициализация мода | лог сервера | ✅ `[Solyanka] Инициализация завершена … механик зарегистрировано: 35` |
| Генерация конфига | `run/config/solyanka.toml` | ✅ 278 строк, UTF-8, все ключи |
| Клиентский миксин (`AnvilScreenMixin`) | запуск клиента | 🧪 проверялся статически: `AnvilScreen.drawForeground` и `AnvilScreenHandler.getLevelCost()` существуют |
| Smoke-тест команд через RCON | `tools/rcon_smoke.py` | ⚠️ не завершён: в песочнице ~2 ГБ RAM, dev-сервер зависает на инициализации мира из-за нехватки памяти (см. раздел 9) |

## 1. Модуль A — безлимитные зачарования

| Пункт | Реализация | Проверка |
|---|---|---|
| A1. Снятие лимита `Enchantment.getMaxLevel()` | `mixin/EnchantmentMixin` + `enchant/EnchantLimits` (кап из конфига, safe=255) | 🧪 книга/предмет с уровнем 10+, 50+, 200+ | 
| A1. Чтение уровней > 255 из NBT | `mixin/EnchantmentHelperMixin` (int-тег `solyanka:level`), `mixin/ItemStackMixin` | 🧪 `/give` книги с `Enchantments:[{id:...,lvl:1000}]` (в experimental) |
| A1. Расширение `getMinPower/getMaxPower` | `mixin/EnchantmentMixin` (линейная экстраполяция) | 🧪 стол с 15 книжными полками выдаёт чары выше ванильного максимума |
| A1. Отключение фильтра в `getPossibleEntries` | `mixin/EnchantmentHelperMixin` | 🧪 в предложениях стола появляются чары > ванильного max |
| A2. Наковальня: снятие «Too Expensive!» | `mixin/AnvilScreenHandlerMixin` (кап чтения 39) + `mixin/client/AnvilScreenMixin` (скрытие надписи) | 🧪 операция стоимостью 100+ уровней выполняется, красного текста нет |
| A2. `repair_cost`: vanilla / flat / disabled | `enchant/EnchantLimits#repairCostOverride`, `AnvilScreenHandlerMixin` | 🧪 повторные починки не растят стоимость при `repairCostMode = flat` |
| A2. Режим `combineMode = sum` (L+L=2L) | `AnvilScreenHandlerMixin#solyanka$sumCombine` | 🧪 два предмета с Eff V → Eff X |
| A3. Уровни > 10 арабскими цифрами | `EnchantmentMixin#getName`, `EnchantLimits#getName` | 🧪 в подсказке «Острота 15», а не «Острота XV» (где рендерится через getName) |
| A4. Предохранитель 95% снижения урона | `EnchantLimits#protectionLimit` | 🧪 защита 20+ уровня не даёт бессмертия |
| A5. Lure > 5 (рыба продолжает клевать) | `mixin/FishingBobberEntityMixin#solyanka$fixLure` | 🧪 удочка с Lure 10 — поклёвка происходит |
| A5. Quick Charge > 5 (арбалет заряжается) | `mixin/CrossbowItemMixin`, `mixin/QuickChargeEnchantmentMixin` | 🧪 арбалет с Quick Charge 10 заряжается за ≥1 тик |
| A6. Предупреждение о 32767 | `EnchantLimits#VANILLA_NBT_LIMIT`, `nbtSafeLimit()` | 🧪 при `experimental` в лог пишется предупреждение |

## 2. Модуль B — ядро множителей

| Пункт | Реализация | Проверка |
|---|---|---|
| B1. Таблица весов, лог-равномерное распределение, медиана 1.0 | `core/MultiplierRoll` (полосы 0.01…10000, веса 60/15/12/5/4/1.7/1.3/0.5/0.4/0.09/0.01 %) | ✅ формулы соответствуют ТЗ; 🧪 `/solyanka roll C-01` ×20 |
| B2. Только действия игрока | все триггеры — события Fabric (`events/FabricEvents`) + проверки в миксинах | 🧪 воронка/диспенсер/автоферма не дают бросков |
| B2. Запрет рекурсии | `core/RollContext` (флаг processing, `runInternal`) | 🧪 копание ×1000 не запускает новые броски на доп. блоках |
| B2. m = 1.0 — полностью ванильно | все механики возвращают ванильные значения при `m == 1` | 🧪 нет сообщений/звуков при m=1 |
| B2. Actionbar + звук по тирам | `core/ActionbarNotifier`, `net/SolyankaNetworking` | 🧪 сообщение «×128» нужного цвета |
| B3. `/solyanka stats` | `command/SolyankaCommand#stats`, `core/Stats` | ✅ команда зарегистрирована; 🧪 проверка в игре |
| B3. `/solyanka roll <механика>` | `SolyankaCommand#roll` | ✅ |
| B3. `/solyanka toggle <механика> on\|off` | `SolyankaCommand#toggle`, `AbstractMechanic#setRuntimeEnabled` | ✅ |
| B3. `/solyanka reload` | `SolyankaCommand#reload`, `ConfigManager#reload` | ✅ конфиг перечитывается без перезапуска |
| Приёмочный инструмент: `/solyanka force <механика> <×> [сек]` | `SolyankaCommand#force`, `MultiplierCore#force/forcedValue` | ✅ позволяет воспроизводимо проверять любую механику (см. `TESTPLAN.md`) |
| B3. Пресеты vanilla_off/balanced/chaos/apocalypse | `SolyankaCommand#preset` | ✅ `/solyanka preset chaos` пишет конфиг и применяет |

## 3. Модуль C — 35 механик

Все 35 классов лежат в `mechanics/`, регистрируются в `registry/MechanicBootstrap` (35 регистраций — проверено логом).

| ID | Класс / точка внедрения | Проверка |
|---|---|---|
| C-01 копание | `MiningMechanic` (+`core/BlockOps`, `TickQueue`) | 🧪 m≥500 — сфера r≤10; m<1 — блок ломается без дропа; m≤0.05 — не ломается |
| C-02 дроп с блока | `BlockDropMechanic` + `mixin/BlockMixin` | 🧪 ×10 — стаки агрегируются, кап 1024 |
| C-03 удар по мобу | `CombatMechanic` + `mixin/PlayerEntityMixin` | 🧪 ×10 урон; m=0.5 — половина урона возвращается игроку |
| C-04 падение | `FallMechanic` + `mixin/LivingEntityMixin` | 🧪 ×10 — подброс + Slow Falling; m=0.5 — урон ×3 |
| C-05 постановка блока | `PlaceMechanic` | 🧪 ×10 — стена/куб, предметы расходуются |
| C-06 плавание | `SwimMechanic` | 🧪 ×10 — ускорение 3 с; ×100 — рывок ≤64 блоков |
| C-07 опыт | `ExperienceMechanic` + `mixin/ExperienceOrbEntityMixin` | 🧪 ×10 — опыт ×10, кап 10000 |
| C-08 лут с мобов | `MobLootMechanic` + `mixin/EntityMixin` | 🧪 ×10 — стаки, кап 1024 |
| C-09 рост растений | `PlantGrowthMechanic` + `core/GrowthHelper` | 🧪 костная мука ×10 — стадии роста в радиусе |
| C-10 размножение | `BreedingMechanic` + `mixin/AnimalEntityMixin` | 🧪 ×4 — до 4 детёнышей (кап 8) |
| C-11 зелья | `PotionMechanic` + `mixin/LivingEntityMixin` | 🧪 ×10 — длительность ×10 (кап 8 ч), амплификатор логарифмически |
| C-12 скорость добычи | `MiningSpeedMechanic` | 🧪 Haste после удачного броска |
| C-13 крит | `CritMechanic` | 🧪 растёт шанс крита |
| C-14 крафт | `CraftingMechanic` + `mixin/CraftingResultSlotMixin` | 🧪 по умолчанию **выключено**, включается в конфиге |
| C-15 печь/варка | `FurnaceMechanic` + `core/FurnaceAccelerator` | 🧪 забор результата ускоряет процесс |
| C-16 рыбалка | `FishingMechanic` + `mixin/FishingBobberEntityMixin` | 🧪 ×10 — несколько рыб/стаков |
| C-17 еда | `FoodMechanic` + `mixin/HungerManagerMixin` + `core/FoodContext` | 🧪 ×10 — насыщение ×10 |
| C-18 стрельба | `ShootingMechanic` + `mixin/ArrowEntitySpawnMixin` | 🧪 ×8 — веер стрел (кап 32), урон ×m |
| C-19 взрывы | `ExplosionMechanic` + `mixin/TntEntityMixin`, `mixin/ExplosionMixin` | 🧪 TNT ×10 — радиус больше, кап 32 |
| C-20 щит | `ShieldMechanic` + `mixin/LivingEntityMixin` (хук `onShieldBlock`) | 🧪 поглощение ×m |
| C-21 лечение | `HealingMechanic` | 🧪 золотое яблоко ×10 — лечение ×10 |
| C-22 торговля | `TradingMechanic` + `mixin/TradeOutputSlotMixin` | 🧪 ×5 — больше товаров |
| C-23 телепорт | `TeleportMechanic` (Fabric `UseItemCallback`) | 🧪 эндер-перл ×10 — дальше, кап +64 |
| C-24 стол зачарований | `EnchantingMechanic` + `mixin/EnchantmentScreenHandlerMixin` | 🧪 уровень чары ×m (кап по конфигу) |
| C-25 наковальня-ремонт | `AnvilRepairMechanic` + `mixin/AnvilScreenHandlerMixin` | 🧪 ×4 — восстанавливается вчетверо больше прочности |
| C-26 элитры | `ElytraMechanic` | 🧪 ускорение в полёте |
| C-27 прыжок | `JumpMechanic` | 🧪 выше + Slow Falling |
| C-28 передвижение | `MovementMechanic` | 🧪 скорость ×clamp(m,0.01,5) |
| C-29 стрижка | `ShearingMechanic` + `mixin/SheepEntityMixin` | 🧪 ×10 — шерсти ×10 |
| C-30 костная мука | `BoneMealMechanic` | 🧪 радиус растёт до 32 |
| C-31 вёдра | `BucketMechanic` | 🧪 ×2+ — несколько источников |
| C-32 приручение | `TamingMechanic` | 🧪 дополнительные попытки приручения |
| C-33 точило | `GrindstoneMechanic` + `mixin/GrindstoneSlotMixin`, `mixin/ExperienceOrbSpawnMixin` | 🧪 опыт ×m |
| C-34 входящий урон | `IncomingDamageMechanic` | 🧪 m>1 — больнее, m<1 — легче |
| C-35 сон | `SleepMechanic` | 🧪 бонусные эффекты, при ×10 — пропуск ночи |

## 4. Модуль D — Upgrader Items

| Пункт | Реализация | Проверка |
|---|---|---|
| Изоляция: иксы не применяются внутри GUI апгрейдера | whitelist ванильных триггеров: все механики висят на ванильных слотах/событиях (`CraftingResultSlot`, `FurnaceOutputSlot`, `TradeOutputSlot`, `AnvilScreenHandler#onTakeOutput`, `GrindstoneScreenHandler$4`) — чужие GUI не перехватываются | 🧪 с установленным Upgrader: операции в его интерфейсе без множителей |
| Мягкая зависимость | `fabric.mod.json` → `"suggests": {"upgraderitems": "*"}` | ✅ мод грузится без Upgrader |
| Конфликт лимитов чар | `EnchantLimits#maxLevel` — приоритет максимального значения, но не выше глобального капа | ⚠️ проверяется вручную при совместной установке |

## 5. Модуль E — умные мобы

| Пункт | Реализация | Проверка |
|---|---|---|
| E1. Память о последней позиции цели | `smart/SmartBrain#updateMemory` (`setPositionTarget`, `memoryTicks`) | 🧪 спрятался за углом — моб идёт к укрытию |
| E1. Упреждение движения | `SmartBrain` (скелеты: `AbstractSkeletonEntityMixin`), прыгуны — `getJumpControl` | 🧪 скелет стреляет «на опережение» |
| E1. Бюджет 3 мс/тик, радиус 48 | `SmartBrain#tick` (`aiBudgetMsPerTick`, `TpsGuard.budgetScale`, `smartRadius`), обработка каждого моба раз в 10 тиков | 🧪 `/solyanka stats` + TPS стабилен при толпе |
| E2. Скелеты: ближний бой ≤4 блоков при наличии оружия | `SkeletonMeleeGoal` + `AbstractSkeletonEntityMixin` (goal приоритета 3) | 🧪 у части скелетов меч в руке, лук в левой; в упор — бьют мечом |
| E2. Меткость/залп | `AbstractSkeletonEntityMixin#solyanka$aimedShot`, `SmartBrain#onSkeletonShot` | 🧪 группа скелетов стреляет одновременно |
| E3. Зомби: шахтёр/бегун/прыгун/сборщик | `smart/ZombieVariants`, `mixin/ZombieEntityMixin`, `SmartBrain#zombieTactics` | 🧪 шахтёр копает к цели, бегун быстрее, прыгун прыгает |
| E4. Эндермены: дальность 4.5, лодки, блоки, кража кровати | `mixin/MeleeAttackGoalMixin`, `SmartBrain#endermanTactics` | 🧪 бьёт с 4.5 блоков; крадёт кровать у спящего |
| E5. Пауки (паутина), криперы (стелс) | `SmartBrain#spiderTactics` / `#creeperTactics` | 🧪 паук ставит паутину; крипер подкрадывается, пока игрок не смотрит |
| E6. Ведьмы лечат союзников | `SmartBrain#witchTactics` (нежить — уроном, живых — лечением) | 🧪 ведьма лечит зомби рядом |
| E7. Уважение `mobGriefing`/приватов | `core/BlockOps#mobGriefingAllowed`, `BlockOps#canModify` во всех «разрушающих» тактиках | 🧪 при `mobGriefing=false` шахтёр/эндермен/паук ничего не ломают и не ставят |

## 6. Модуль F — особые стрелы

| Пункт | Реализация | Проверка |
|---|---|---|
| Без новых предметов, только флаги в данных сущности | `core/SolyankaEntityData` (`SolyankaData` в NBT), флаги `homing`/`explosive` | ✅ данные сохраняются/читаются (`EntityMixin`) |
| Самонаводящиеся: доворот ≤4°/тик | `mixin/ArrowEntityMixin#solyanka$homingTick` (`arrows.homingTurnDegPerTick`) | 🧪 стрела доворачивает к цели |
| Отключение при потере видимости / если игрок присел | там же (raycast + `isSneaking`) | 🧪 спрятался — наведение пропадает |
| Взрывные: урон по площади | `ArrowEntityMixin#solyanka$explosiveHit` (`explosiveRadius`, блоки не рушатся по умолчанию) | 🧪 стрела взрывается при попадании |
| Выдача игроку через множители | `ShootingMechanic` (порог 20 — самонаводка, 100 — взрыв) | 🧪 C-18 ×100 — взрывная стрела |
| Скелеты со спец-стрелами | `SmartBrain#initTraits` (`arrows.skeletonSpawnChance`) | 🧪 скелет стреляет самонаводящейся |

## 7. Производительность и безопасность

| Пункт | Реализация | Проверка |
|---|---|---|
| Бюджет 50 мс/тик, массовые операции в очередь | `core/TickQueue` (`performance.blocksPerTick` = 256), `MiningMechanic` режет на 4096 блоков/событие | 🧪 копание ×1000 без просадки TPS |
| Только загруженные чанки | `BlockOps.isPosLoaded` во всех операциях с блоками | ✅ проверки в коде |
| Никогда не грузим чанки принудительно | `FurnaceAccelerator.boost` и `BlockOps` проверяют `isChunkLoaded` | ✅ |
| Уважение приватов/spawn protection | `BlockOps.canModify` | 🧪 в привате блоки не ломаются |
| TPS-Guard < 18 | `core/TpsGuard` (`budgetScale`), используется в `SmartBrain` и очереди | 🧪 при просадке бюджеты ИИ уменьшаются |
| Горячая перезагрузка конфига | `/solyanka reload` | ✅ |
| Пресеты | `/solyanka preset …` | ✅ |

## 8. Совместимость

| Пункт | Реализация |
|---|---|
| Никаких `@Overwrite` | только `@Inject` / `@Redirect` / `@ModifyArg` / `@ModifyVariable` / аксессоры — `grep -rn "@Overwrite" src` даёт только два упоминания в javadoc, реальных аннотаций нет |
| Проверка имён методов по Yarn 1.20.1+build.10 | все точки внедрения сверены по `javap`/декомпиляции; применение миксинов подтверждено запуском сервера |

## 9. Известные ограничения

1. **Проверено автоматически только то, что можно проверить без игрока**: сборка, инъекции миксинов, инициализация, генерация конфига, регистрация механик. Игровые сценарии (🧪) требуют запуска клиента/игрока.
2. **Клиентский миксин** (`mixin/client/AnvilScreenMixin`) в песочнице не запускался — проверены только существование целевых методов.
3. **Ручные тесты.** Пошаговый протокол (с принудительными множителями через `/solyanka force`) — в [`TESTPLAN.md`](TESTPLAN.md).
4. **RAM песочницы.** Машина, на которой велась разработка, имеет ~2 ГБ RAM. Dev-сервер с обычной генерацией мира падает с `OutOfMemoryError`, поэтому проверки выполнялись на `level-type=flat` и `-Xmx400M`. Полный smoke-тест команд через RCON (`/solyanka list|stats|roll|toggle|preset|reload`) в этой песочнице завершить не удалось — сервер зависает на инициализации из-за нехватки памяти. На машине с 4 ГБ и более этот шаг выполняется командой:
   ```bash
   gradle runServer      # сервер уже настроен на RCON: run/server.properties
   python3 tools/rcon_smoke.py "solyanka list" "solyanka stats" "solyanka roll C-01" \
       "solyanka toggle C-14 on" "solyanka preset chaos" "solyanka reload"
   ```
5. C-22 «скидка» реализована как множитель количества товаров (цены сделок не меняются, чтобы не ломать NBT жителей).
6. C-07 выдаёт опыт напрямую (без разбиения на орбы) — сумма та же, кап 10000 соблюдён.
7. C-15 ускоряет процесс, «подкручивая» прогресс плавки/варки в блоке на несколько секунд (`core/FurnaceAccelerator`), а не мгновенно выдаёт результат.

---

## Разделение на моды (1.1.0)

| Артефакт | Механики | Миксины | Проверено в CI |
|---|---|---|---|
| `solyanka-core` | — (каркас) | 2 аксессора | загрузка, конфиг, 35 механик в реестре, команды |
| `solyanka-multipliers` | 31 (C-01…C-35) | 15 | миксины применяются, `/solyanka roll C-01`, `force` через фейкигрока |
| `solyanka-enchant` | 3 (C-24, C-25, C-33) | 10 + client | миксины применяются без ошибок |
| `solyanka-mobs` | 0 (логика в тике) | 4 | `module mobs off|on`, тик мозга |
| `solyanka-arrows` | 1 (C-18) | 2 | C-18 в реестре, миксины применяются |

Классы, миксины и `fabric.mod.json` раскладываются по пяти jar задачей
`splitJars` (`tools/split_jars.py`); она же падает, если хотя бы один класс
не распределён.

## Автоматическая приёмка (GitHub Actions)

Что проверяется без участия человека — workflow [`smoke`](.github/workflows/smoke.yml)
поднимает **чистый сервер Fabric 1.20.1** (Ubuntu, JDK 17), ставит мод + Fabric API + Carpet
и прогоняет 23 проверки. Последний прогон: **все зелёные**.

| Проверка | Как проверяется |
|---|---|
| Мод грузится загрузчиком | `- solyanka 1.0.0` в списке модов |
| 33 миксина применяются к реальному jar | нет `Mixin apply failed`, `InjectionError`, `NoSuchMethodError` |
| Сервер стартует | строка `Done (` в консоли |
| Конфиг генерируется | `config/solyanka.toml`: 131 ключ, 35 механик |
| Реестр механик | `/solyanka list` → 35 ID `C-01…C-35` |
| Статистика | `/solyanka stats` отвечает |
| Переключение механик | `/solyanka toggle C-14 on` → «включена» |
| Пресеты | `/solyanka preset chaos` → «применён пресет chaos» |
| Перезагрузка конфига | `/solyanka reload` → «конфигурация перезагружена» |
| Бросок множителя | `/solyanka roll C-01` → `×818.49` (пример) |
| Отказ без игрока | `/solyanka force`, `/solyanka forceclear` из консоли → понятная ошибка |
| **Принудительный множитель для игрока** | Carpet-фейкигрок: `/execute as Bot run solyanka force C-01 5.0 60` → `×5.00 на 60 с` |
| Статистика по игроку | `/execute as Bot run solyanka stats` → счётчики по механикам |
| Снятие множителей | `/execute as Bot run solyanka forceclear` → «Все принудительные множители сняты» |
| Сборка на чистой машине | `./gradlew build` → 5 jar в `build/jars/` на ubuntu-latest — success |
| Модули | `/solyanka modules` → multipliers, enchant, mobs, arrows |
| Выключение модуля | `/solyanka module mobs off` / `on` |

Что остаётся за человеком (нужен игровой клиент или второй игрок):

- отображение Actionbar (цвета, читаемость текста, частота сообщений);
- `AnvilScreenMixin` — отсутствие «Too Expensive!» в интерфейсе наковальни;
- ощущения от механик: копание, полёт на элитрах, веер стрел, взрывы;
- поведение мобов глазами: шахтёр копает, эндермен крадёт кровать, ведьма лечит зомби,
  крипер подкрадывается, когда на него не смотрят;
- многопользовательский сценарий (два клиента, разные множители у игроков).
