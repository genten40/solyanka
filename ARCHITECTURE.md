# Solyanka — архитектурный план (рабочий документ)

## Модульная архитектура (1.1.0)

Пять артефактов из одной кодовой базы:

```
                  ┌──────────────────────────┐
                  │ solyanka-core            │
                  │ config, registry,        │
                  │ MultiplierCore, Stats,   │
                  │ command, events, api     │
                  └────┬───────┬───────┬─────┘
        (entrypoint "solyanka" в fabric.mod.json каждого модуля)
      ┌──────────────┼───────┼───────┼──────────────┐
 multipliers      enchant  mobs   arrows
 31 механика    A + 3 мех.  E      F + C-18
 15 миксинов    10 миксинов 4      2
```

- ядро при старте спрашивает у Fabric список точек входа `solyanka`
  (`FabricLoader#getEntrypoints`) и вызывает `SolyankaModule#onInitialize()`;
- модуль передаёт себя и свои механики в `ModuleRegistry.register(...)`, тот
  регистрирует механики в общем `MechanicRegistry` с привязкой к модулю;
- тик сервера рассылает `ModuleRegistry.tick(world)` только включённым модулям;
- отсутствующий jar = отсутствующий модуль: ядро работает без него, потому что
  все проверки идут через реестр механик;
- выключатель `module.<id>` в конфиге + `/solyanka module <id> on|off` гасят
  механики модуля на лету.

Сборка: один проход compile+remap (иначе Loom в подпроектах отдаёт jar с
неремапнутыми методами), затем `tools/split_jars.py` режет результат на 5 модов.

## Метаданные
- Mod ID: `solyanka`, Minecraft 1.20.1, Fabric Loader 0.16.14, Fabric API 0.92.13+1.20.1
- Yarn 1.20.1+build.10, Java 17, Loom 1.7.4, Gradle 8.10.2
- Локализация: ru_ru, en_us. Пакеты: `com.solyanka`.

## Верифицированные точки (named 1.20.1+build.10, проверено javap/CFR)
- Enchantment.getMaxLevel() ✓; getMinPower(I) ✓; getMaxPower(I) ✓; getName(I) ✓
- EnchantmentHelper.getLevelFromNbt(NbtCompound) ✓ (clamp 0..255); writeLevelToNbt ✓; getPossibleEntries(ILnet/minecraft/item/ItemStack;Z) ✓; removeConflicts ✓; get(ItemStack)/set(Map,ItemStack) ✓
- AnvilScreenHandler.updateResult() ✓ (public), поля levelCost(Property), player, input, output; константы 40/39 в байткоде; getNextCost(I) ✓
- LivingEntity.modifyAppliedDamage(DamageSource,float) ✓ protected; isUndead() ✓; heal(F) ✓; addStatusEffect ✓
- MobEntity.setPositionTarget(BlockPos,int) ✓ / getPositionTarget() ✓ / hasPositionTarget() ✓ / clearPositionTarget()
- MeleeAttackGoal.getSquaredMaxAttackDistance(LivingEntity) ✓
- BoatEntity.setInputs(boolean×4) ✓
- EndermanEntity.getCarriedBlock()/setCarriedBlock(BlockState) ✓; isPlayerStaring(PlayerEntity) package-private ✓
- ZombieEntity.BABY_SPEED_BONUS — это private static final EntityAttributeModifier (UUID BABY_SPEED_ID) ✓
- ArrowEntity.tick()/onHit(LivingEntity) ✓; getExperienceAmount() на ExperienceOrbEntity ✓
- Fabric: PlayerBlockBreakEvents.BEFORE/After ✓, UseBlockCallback ✓, AttackEntityCallback ✓, AttackBlockCallback ✓, UseItemCallback ✓, ServerTickEvents ✓, ServerLifecycleEvents ✓, ServerPlayNetworking ✓

## Структура пакетов
```
com.solyanka
├── SolyankaMod               (ModInitializer)
├── SolyankaClient            (ClientModInitializer) — HUD-нотификации
├── config/  SolyankaConfig (TOML-подобный парсер), ConfigManager (hot reload)
├── core/    MultiplierRoll (таблица весов), RollContext, SessionGuard, TpsGuard, TickQueue, ActionbarNotifier
├── registry/ Mechanic, MechanicRegistry
├── mechanics/ MechanicBootstrap + player/* (C-01..C-35), enchant/* (A1..A5), arrows/* (F)
├── commands/ SolyankaCommand
├── net/      SolyankaNet (payloads для actionbar)
├── mixin/    enchant (EnchantmentMixin, EnchantmentHelperMixin, AnvilMixin, EnchantmentScreenHandlerMixin)
│             damage (LivingEntityMixin, PlayerEntityMixin, ...)
│             mobs (SmartMobMixin-ы)
│             arrows (ArrowEntityMixin, ...)
└── smart/    SmartMobManager, ZombieVariants, etc.
```

## Ключевые решения
1. Система множителей: чистая функция `MultiplierRoll.roll(Random)` по таблице весов B1; тестируемый модуль.
2. Реестр механик: `Mechanic` (id, configKey, enabled, handler); `MechanicRegistry.register(...)` — добавление механики = 1 новый класс.
3. Actionbar: сервер шлёт S2C payload `solyanka:actionbar` (MultiplierS2CPacket); клиент рисует HUD-цветной текст + звук. Для ванильных клиентов без мода — fallback: сервер шлёт обычный Actionbar через `sendMessage(..., true)` когда клиент не поддерживает канал (проверка `ServerPlayNetworking.canSend`).
4. Рекурсия: ThreadLocal-флаг `RollContext.processing` + per-player cooldown-ключи; все внутренние действия идут через `SessionGuard.runSilently(() -> ...)`.
5. Бюджеты: `TickQueue` — задачи с лимитом блоков/тик (256); TPS-Guard — измерение MSPT в ServerTickEvents, при TPS<18 масштабирует бюджеты.
6. Конфиг: свой мини-парсер TOML (без внешних зависимостей) + запись значений по умолчанию.
7. Gateway для C-14 (крафт): миксин в CraftingResultSlot.onTakeItem / CraftingScreenHandler — по умолчанию off.
8. Умные мобы: `SmartMobManager` (бюджет 3 мс/тик, радиус 48), NBT-флаги через `Entity.getCommandTags()`-независимый подход: PersistentData (NBT через mixin в writeCustomDataToNbt/readCustomDataFromNbt или `Entity.addCommandTag`? нет — используем `EntityDataSaver` интерфейс-миксин).
9. Стрелы: флаги в NBT стрелы (`solyanka:homing`, `solyanka:explosive`) через mixin на ArrowEntity + tick().
10. Ведьмы: цель-лечение союзников через цели AI (не переписываем внутренности).
