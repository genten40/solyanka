#!/usr/bin/env python3
"""Проверка закона силы «ровно множитель» (1.7.x).

Зачем этот файл. В 1.7.0 закон был объявлен, но два потолка его тихо съедали:
жёсткое `4096` в `BlockOps.sphere/tunnel3x3` (из-за него «10 000 блоков» на
10000x превращались в 4096) и `Math.min(..., 4096)` в копке. Такой класс ошибок
не видно ни в игре, ни в selftest, если проверять только функцию-счётчик.

Поэтому проверка идёт по всей цепочке: значение по закону → потолок механики →
потолок формы → очередь тиков. Если хоть один потолок ниже значения закона,
скрипт падает.

Запуск: python3 tools/check_scaling.py
"""

from __future__ import annotations

import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CONFIG = ROOT / "core/src/main/java/com/solyanka/config/SolyankaConfig.java"
BLOCKOPS = ROOT / "core/src/main/java/com/solyanka/core/BlockOps.java"
TICKQUEUE = ROOT / "core/src/main/java/com/solyanka/core/TickQueue.java"
LOOTSCALE = ROOT / "core/src/main/java/com/solyanka/core/LootScale.java"
MOVEMENT = ROOT / "multipliers/src/main/java/com/solyanka/mechanics/MovementMechanic.java"

TOP = 10000.0  # самый высокий множитель


def defaults() -> dict[str, float]:
    """Значения по умолчанию из SolyankaConfig: putInt/putDouble(ключ, значение)."""
    text = CONFIG.read_text(encoding="utf-8")
    out: dict[str, float] = {}
    for match in re.finditer(r'c\.put(?:Int|Double)\("([\w.]+)",\s*(-?[\d.eE+]+)', text):
        out[match.group(1)] = float(match.group(2))
    return out


def java_constant(path: Path, pattern: str) -> float | None:
    match = re.search(pattern, path.read_text(encoding="utf-8"))
    if not match:
        return None
    # В Java литералы пишут как 32_768 — подчёркивания убираем.
    return float(match.group(1).replace("_", ""))


def volume_radius(volume: int) -> int:
    """Радиус сферы, в которую влезает volume блоков (как в MiningMechanic)."""
    return max(1, math.ceil((3.0 * volume / (4.0 * math.pi)) ** (1.0 / 3.0)))


def sphere_blocks(radius: int) -> int:
    return sum(1 for dx in range(-radius, radius + 1)
               for dy in range(-radius, radius + 1)
               for dz in range(-radius, radius + 1)
               if dx * dx + dy * dy + dz * dz <= radius * radius)


def main() -> int:
    d = defaults()
    problems: list[str] = []
    lines: list[str] = []

    shape_limit = java_constant(BLOCKOPS, r'configured = (\d+);')
    shape_radius = d.get("performance.maxShapeRadius", 64)
    queue_limit = d.get("performance.maxQueueBlocks", 0)
    queue_max = java_constant(TICKQUEUE, r'MAX_QUEUE = ([\d_]+)')
    loot_items = java_constant(LOOTSCALE, r'MAX_ITEMS = (\d+);')
    speed_max = java_constant(MOVEMENT, r'MAX_FACTOR = ([\d.eE+]+);')

    # --- C-01 копка: ровно m блоков ---
    want = int(min(TOP, d["mechanics.C01_maxBlocks"], queue_limit, shape_limit or 0))
    radius = volume_radius(want)
    capacity = sphere_blocks(radius) if radius <= 64 else 0
    ok = want >= TOP and radius <= shape_radius and capacity >= want
    lines.append(f"копка: 10000x → {want} блоков, сфера радиусом {radius} "
                 f"({capacity} слотов), потолки: форма {int(shape_limit or 0)}, очередь {int(queue_limit)}")
    if not ok:
        problems.append("копка: потолок съедает закон "
                        f"(нужно 10000, выходит {want}; радиус {radius} при потолке {int(shape_radius)})")

    # --- C-05 постройка: ровно m блоков ---
    place = min(TOP, d["mechanics.C05_maxBlocks"], queue_limit)
    lines.append(f"постройка: 10000x → {int(place)} блоков "
                 f"(потолок {int(d['mechanics.C05_maxBlocks'])}, очередь {int(queue_limit)})")
    if place < TOP:
        problems.append(f"постройка: доходит только до {int(place)} из 10000")

    # --- C-02 дроп: ровно m предметов ---
    drop = min(TOP, d["mechanics.C02_dropCap"], loot_items or 0)
    lines.append(f"дроп: 10000x → {int(drop)} предметов (потолки {int(d['mechanics.C02_dropCap'])} / {int(loot_items or 0)})")
    if drop < TOP:
        problems.append(f"дроп: доходит только до {int(drop)} из 10000")

    # --- C-18 стрелы: урон взрыва = ровно m × базовый, радиус = ∛m ---
    blast_power = min(8.0 * TOP, d["mechanics.C18_explosionPowerMax"])
    blast_radius = min(2.0 * TOP ** (1.0 / 3.0), d["mechanics.C18_explosionRadiusMax"])
    bolts = min(160, d["mechanics.C18_maxArrows"])
    lines.append(f"стрелы: {int(bolts)} стрел, радиус взрыва {blast_radius:.0f}, "
                 f"урон взрыва {int(blast_power)} (×{blast_power / 8.0:.0f} базового)")
    if blast_power < 8.0 * TOP * 0.999:
        problems.append(f"стрелы: урон взрыва упирается в {int(blast_power)} вместо {int(8.0 * TOP)}")
    if blast_radius < 40.0:
        problems.append(f"стрелы: радиус взрыва {blast_radius:.0f} — меньше ожидаемых 40+")

    # --- C-34 сердца: 2·m HP поглощения ---
    hearts = 2.0 * TOP
    lines.append(f"сердца: 10000x → {int(hearts)} HP жёлтого поглощения (потолок "
                 f"{d['mechanics.C34_heartsCap']:.0f} = без предела)")
    if d["mechanics.C34_heartsCap"] > 0 and d["mechanics.C34_heartsCap"] < hearts:
        problems.append("сердца: потолок C34_heartsCap ниже 20 000")

    # --- C-28 скорость: ровно m ---
    lines.append(f"скорость: 10000x → ×{speed_max:.0f} (технический предел атрибута)")
    if (speed_max or 0) < TOP:
        problems.append(f"скорость: технический предел {speed_max} ниже 10000")

    # --- C-31 ведро: ровно m источников (было 16 — закон съедался) ---
    bucket = min(TOP, d.get("mechanics.C31_maxSources", 0), shape_limit or 0)
    lines.append(f"ведро: 10000x → {int(bucket)} источников "
                 f"(потолок {int(d.get('mechanics.C31_maxSources', 0))}, форма {int(shape_limit or 0)})")
    if bucket < TOP:
        problems.append(f"ведро: доходит только до {int(bucket)} из 10000 (потолок C31_maxSources)")

    # --- C-15 печь: ровно m (ускорение плавки) ---
    furnace = min(TOP, d.get("mechanics.C15_maxFactor", 0))
    lines.append(f"печь: 10000x → ×{int(furnace)} за раз (потолок C15_maxFactor)")
    if furnace < TOP:
        problems.append(f"печь: потолок {int(furnace)} съедает закон (нужно 10000)")

    # --- C-09 рост: растений не меньше, чем площадь закона ---
    plants = min(d.get("mechanics.C09_maxBlocks", 0), TOP)
    lines.append(f"рост: 10000x → до {int(plants)} растений за раз (потолок C09_maxBlocks)")
    if plants < TOP:
        problems.append(f"рост: потолок {int(plants)} ниже площади закона 10000")

    # --- C-14 крафт / C-22 торговля: ровно m предметов (излишки — стаками) ---
    for key, title in [("mechanics.C14_cap", "крафт"), ("mechanics.C22_cap", "торговля")]:
        have = min(TOP, d.get(key, 0))
        lines.append(f"{title}: 10000x → {int(have)} предметов (потолок {int(d.get(key, 0))})")
        if have < TOP:
            problems.append(f"{title}: доходит только до {int(have)} из 10000")

    # --- прочее: урон, лечение, насыщение, опыт ---
    for key, need, title in [
        ("mechanics.C03_damageCap", 10_000 * 100, "удар (база 100 урона)"),
        ("mechanics.C18_maxDamage", 10_000 * 100, "урон стрелы"),
        ("mechanics.C21_healCap", 10_000 * 20, "лечение"),
        ("mechanics.C17_foodCap", 10_000 * 20, "насыщение"),
        ("mechanics.C07_xpCap", 10_000 * 10, "опыт"),
    ]:
        have = d.get(key, 0)
        lines.append(f"{title}: потолок {int(have)} при нужных {need}")
        if have < need:
            problems.append(f"{title}: потолок {int(have)} ниже {need}")

    # --- очередь тиков должна вмещать худший случай ---
    worst = max(TOP, place)
    if queue_max and queue_max < worst:
        problems.append(f"очередь тиков {int(queue_max)} меньше худшего действия {int(worst)}")

    for line in lines:
        print("   ", line)
    if problems:
        for item in problems:
            print("  [!!]", item)
        print(f"закон силы: {len(problems)} нарушений")
        return 1
    print("[ok] закон силы соблюдён на всех ступенях: потолки не съедают ×m")
    return 0


if __name__ == "__main__":
    sys.exit(main())
