#!/usr/bin/env python3
"""Проверка «нет посторонних эффектов» (правило 1.5.0/1.6.0).

Правило игрока: множитель меняет параметры СВОЕГО действия и не навешивает
на игрока чужие эффекты. Пример нарушения, который и стал причиной проверки:
при стрельбе на 10000x выдавались Регенерация, Скорость, Спешка, Поглощение
и Огнестойкость — это была «карма» крайних значений, а не стрельба.

Скрипт падает, если:
  1) механика трогает состояние игрока/мира способом, которого нет в
     белом списке ниже (список — с обоснованием, почему это СВОЁ действие);
  2) Karma.react() зовётся не из ядра — карма не имеет права вмешиваться
     в конкретные механики (Karma.damage/severity — чистая математика, можно);
  3) в Karma.java есть наложение эффекта вне ветки balance.extremeEffects.

Запуск: python3 tools/check_side_effects.py
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# Что вообще считается «вмешательством в состояние».
PATTERN = re.compile(
    r"(addStatusEffect|setFireTicks|setHealth|\.heal\(|addExhaustion|getHungerManager"
    r"|giveItemStack|dropStack|setTimeOfDay|requestTeleport|setVelocity)"
)

# Белый список: файл -> способ -> почему это СВОЁ действие.
ALLOWED: dict[str, dict[str, str]] = {
    "ElytraMechanic.java": {"setVelocity": "полёт на элитрах: скорость — параметр самого действия"},
    "FallMechanic.java": {
        "setVelocity": "отскок при падении: подброс — это и есть эффект механики",
        "addStatusEffect": "Slow Falling нужен, чтобы собственный отскок на 80 блоков не убил",
    },
    "JumpMechanic.java": {"setVelocity": "прыжок: скорость — параметр самого действия"},
    "MiningSpeedMechanic.java": {
        "addStatusEffect": "Спешка/усталость копания — это и есть скорость копания (C-12)",
    },
    "PlaceMechanic.java": {"setBlockState": "постановка блока — сама механика"},
    "ShootingMechanic.java": {"setVelocity": "стрельба: полёт своей стрелы"},
    "SleepMechanic.java": {
        "addStatusEffect": "сон: Регенерация/Насыщение/Спешка — ванильные эффекты сна, усиленные множителем",
        "setTimeOfDay": "сон: пропуск ночи — тоже ванильное поведение сна",
    },
    "SwimMechanic.java": {
        "requestTeleport": "«торпеда» — рывок в воде, это само действие",
        "setVelocity": "«торпеда»: скорость рывка",
    },
    "TeleportMechanic.java": {"requestTeleport": "телепортация — сама механика"},
    "BucketMechanic.java": {"setBlockState": "ведро: разлив/забор жидкости — само действие"},
    "IncomingDamageMechanic.java": {
        "setHealth": "C-34: доп. сердца — это прибавка к максимуму здоровья, "
                     "и подлечить надо ровно на неё (настоящие сердца, не поглощение)",
    },
}

# Проверяем только сами механики: миксины и ядро — это «провода» движка,
# а не отдельные действия игрока.

# Проверки Karma.* только в ядре.
KARMA_ALLOWED_FILES = {"Mishap.java", "Karma.java", "MultiplierCore.java", "SelfTest.java",
                       "SolyankaCommand.java"}


def java_files() -> list[Path]:
    return sorted(ROOT.glob("*/src/main/java/com/solyanka/**/*.java"))


def mechanic_files() -> list[Path]:
    """Только файлы механик: */mechanics/*.java (в т.ч. enchant/mechanics)."""
    return [p for p in java_files() if "mechanics" in p.parts]


def check_mechanics(problems: list[str]) -> int:
    checked = 0
    for path in mechanic_files():
        text = path.read_text(encoding="utf-8")
        name = path.name
        for number, line in enumerate(text.splitlines(), start=1):
            stripped = line.strip()
            if stripped.startswith("*") or stripped.startswith("//"):
                continue
            for match in PATTERN.finditer(line):
                call = match.group(1)
                allowed = ALLOWED.get(name, {}).get(call)
                if allowed:
                    checked += 1
                    continue
                problems.append(f"{path.relative_to(ROOT)}:{number}: посторонний вызов {call}() "
                                f"— не в белом списке")
    return checked


def check_karma(problems: list[str]) -> None:
    for path in java_files():
        text = path.read_text(encoding="utf-8")
        if path.parent.name == "core" or path.name in KARMA_ALLOWED_FILES:
            continue
        for number, line in enumerate(text.splitlines(), start=1):
            stripped = line.strip()
            if stripped.startswith("*") or stripped.startswith("//"):
                continue
            # Karma.damage/severity — чистая математика ступеней, она разрешена.
            # Запрещено именно вмешательство: react() накладывает эффекты.
            if re.search(r"\bKarma\.react\(", line):
                problems.append(f"{path.relative_to(ROOT)}:{number}: механика зовёт Karma.react() "
                                f"— карма не должна вмешиваться в конкретные механики")

    karma = ROOT / "core/src/main/java/com/solyanka/core/Karma.java"
    if not karma.exists():
        problems.append("нет core/Karma.java")
        return
    lines = karma.read_text(encoding="utf-8").splitlines()
    # Границы методов: ищем строки объявления и считаем, что метод кончается на "    }".
    method_start = 0
    method_guard = False
    method_name = ""
    for number, line in enumerate(lines, start=1):
        if re.match(r"    (public|private|static).*\(.*\)\s*\{", line):
            method_start = number
            method_name = line.strip()
            method_guard = False
        if "extremeEffects" in line:
            method_guard = True
        if "addStatusEffect" in line and not method_guard:
            problems.append(f"core/Karma.java:{number}: эффект наложен вне ветки "
                            f"balance.extremeEffects (метод с {method_start}: {method_name})")


def main() -> int:
    problems: list[str] = []
    checked = check_mechanics(problems)
    check_karma(problems)
    if problems:
        for item in problems:
            print("  [!!]", item)
        print(f"посторонние эффекты: {len(problems)} нарушений")
        return 1
    print(f"[ok] посторонних эффектов нет: {checked} вызовов в белом списке, "
          f"карма молчит в механиках, все её эффекты под balance.extremeEffects")
    return 0


if __name__ == "__main__":
    sys.exit(main())
