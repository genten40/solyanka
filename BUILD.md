# Сборка и запуск

## Требования

| Компонент | Версия |
|---|---|
| JDK | 17 (обязательно; на JDK 11 `javac` не соберёт проект) |
| Gradle | 8.10.2 (wrapper в проект не добавлен — используйте свой или `gradle wrapper`) |
| Minecraft | 1.20.1 |
| Fabric Loader | 0.16.14 |
| Fabric API | 0.92.13+1.20.1 |
| Yarn | 1.20.1+build.10 |

`JAVA_HOME` должен указывать на JDK 17:

```bash
export JAVA_HOME=/path/to/jdk-17
export PATH=$JAVA_HOME/bin:$PATH
```

## Сборка

```bash
# из каталога solyanka
gradle build            # или ./gradlew build после `gradle wrapper`
```

Результат: `build/libs/solyanka-1.0.0.jar` (ремапленный, кладётся в `mods/`).

Полезные задачи:

| Задача | Назначение |
|---|---|
| `gradle compileJava` | быстрая проверка компиляции (в т.ч. валидация миксинов процессором) |
| `gradle --offline build` | сборка без сети, если зависимости уже в кэше |
| `gradle runServer` | dev-сервер Minecraft с модом |
| `gradle runClient` | dev-клиент (нужен GPU/дисплей) |

## Запуск dev-сервера

```bash
mkdir -p run
printf 'eula=true\n' > run/eula.txt
gradle runServer
```

`run/server.properties` в репозитории настроен на минимальные требования:

```properties
online-mode=false
max-players=2
spawn-protection=0
level-type=flat
generate-structures=false
enable-rcon=true
rcon.password=solyanka
rcon.port=25575
```

`level-type=flat` и `-Xmx640M` (см. `loom { runs { server { vmArgs … } } }` в `build.gradle`)
нужны потому, что обычная генерация мира на машинах с 2 ГБ RAM приводит к `OutOfMemoryError`.

## Конфигурация

Файл создаётся автоматически при первом запуске: **`config/solyanka.toml`**
(рядом с игрой/сервером; в dev-окружении — `run/config/solyanka.toml`).

```bash
# горячая перезагрузка без рестарта сервера
/solyanka reload
```

Основные ключи:

| Ключ | Значение по умолчанию | Смысл |
|---|---|---|
| `master` | `true` | главный выключатель мода |
| `preset` | `balanced` | `vanilla_off` / `balanced` / `chaos` / `apocalypse` |
| `enchant.maxEnchantLevel` | `255` | потолок уровня чар (safe) |
| `enchant.mode` | `safe` | `safe` (255) / `experimental` (до `experimentalCap`) |
| `enchant.combineMode` | `sum` | `vanilla` (L+1) / `sum` (L+L=2L) |
| `enchant.repairCostMode` | `flat` | `vanilla` / `flat` / `disabled` |
| `multiplier.weights` | `default_table` | таблица весов множителей |
| `smartMobs.mode` | `smart` | `off` / `smart` / `apocalypse` |
| `smartMobs.aiBudgetMsPerTick` | `3.0` | бюджет умного ИИ |
| `arrows.*` | см. файл | пороги особых стрел, радиус взрыва, шанс у скелетов |
| `mechanics.C01_mining` … `mechanics.C35_sleep` | `true` (кроме `C14_crafting`) | включение каждой из 35 механик |

## Команды администратора

```
/solyanka stats                     # статистика бросков
/solyanka list                      # список механик и их состояние
/solyanka roll C-01                 # тестовый бросок
/solyanka toggle C-14 on|off        # включение/выключение на лету
/solyanka modules                   # список модулей и их состояние
/solyanka module mobs off           # выключить модуль целиком
/solyanka force C-01 1000 60        # принудительный множитель ×1000 на 60 с (для тестов)
/solyanka forceclear                # снять все принудительные множители
/solyanka reload                    # перезагрузка config/solyanka.toml
/solyanka preset chaos              # пресет: vanilla_off|balanced|chaos|apocalypse
```

Требуется уровень прав 2 (оператор).

## Проверка качества

```bash
grep -rn "@Overwrite" src/ | grep -v "\*"   # пусто (кроме упоминаний в комментариях)
gradle --offline compileJava --rerun-tasks   # 0 ошибок и 0 предупреждений
gradle runServer                      # в логе: [Solyanka] … механик зарегистрировано: 35
```

Полный список сценариев приёмки — в [`ACCEPTANCE.md`](ACCEPTANCE.md).
