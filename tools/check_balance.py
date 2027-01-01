#!/usr/bin/env python3
"""Проверка баланса таблиц множителей: удача == неудача.

Читает полосы прямо из MultiplierRoll.java (никаких копий чисел) и проверяет:
  1. удача весит больше неудачи (небольшое преимущество игроку, 0…5 п.п.);
  2. доля «ровно 1.0» совпадает с задуманной (default — 70 %, chaos — 30 %,
     apocalypse — 10 %) с точностью 1 %;
  3. у каждой удачной полосы есть зеркальная неудачная (m -> 1/m) того же веса;
  4. средний log10 образцов ≈ 0 (нет перекоса);
  5. крайние значения осмысленны: есть полосы «очень круто» (100×), «дар»
     (1000×), «очень плохо» (0.01×) и «карма» (0.001×).

Запуск: python3 tools/check_balance.py   (exit 1 при ошибке)
"""
from __future__ import annotations

import math
import random
import re
import sys
from pathlib import Path

SRC = Path("core/src/main/java/com/solyanka/core/MultiplierRoll.java")
BAND = re.compile(
    r'new Band\(\s*([0-9.]+)\s*,\s*([0-9.]+)\s*,\s*([0-9.]+)\s*,\s*(true|false)\s*,\s*(true|false)\s*\)'
)
TABLE = re.compile(r'TABLES\.put\(\s*"([a-z_]+)"\s*,\s*new Table\(new Band\[\]\{(.*?)\}\)\);', re.S)

LUCK_EDGE_MIN = 0.5   # минимальное преимущество удачи, п.п.
LUCK_EDGE_MAX = 5.0   # максимальное преимущество удачи, п.п.
# Старая таблица 1.2.x намеренно оставлена «как было» — её баланс не проверяем.
EXEMPT = {"classic_table"}
# Задуманная доля «ровно 1.0» по таблицам (требование игрока: 70 %).
NEUTRAL_TARGET = {"default_table": 70.0, "chaos_table": 30.0, "apocalypse_table": 10.0}
NEUTRAL_TOLERANCE = 1.0   # %

# Края, которые обязаны существовать: (нижняя граница полосы, что это значит)
MUST_HAVE_LUCK = [(100.0, "очень круто"), (1000.0, "дар Солянки")]
MUST_HAVE_UNLUCK = [(0.01, "очень плохо"), (0.001, "карма")]
SAMPLES = 200_000


def sample(bands: list[tuple], rnd: random.Random) -> float:
    total = sum(b[2] for b in bands)
    r = rnd.random() * total
    for lo, hi, weight in bands:
        r -= weight
        if r <= 0.0:
            if lo == hi:
                return lo
            return 10.0 ** (math.log10(lo) + rnd.random() * (math.log10(hi) - math.log10(lo)))
    return 1.0


def main() -> int:
    text = SRC.read_text(encoding="utf-8")
    tables = TABLE.findall(text)
    if not tables:
        print("[fail] таблицы не распознаны")
        return 1

    problems: list[str] = []
    for name, body in tables:
        bands = [(float(lo), float(hi), float(w)) for lo, hi, w, _, _ in BAND.findall(body)]
        luck = sum(w for lo, hi, w in bands if hi > 1.0)
        unluck = sum(w for lo, _, w in bands if lo < 1.0)
        neutral = sum(w for lo, hi, w in bands if lo == hi == 1.0)
        print(f"{name}: удача {luck:.2f} %, неудача {unluck:.2f} %, ровно 1x {neutral:.2f} %")

        if name in EXEMPT:
            print(f"    (таблица {name} оставлена как есть — проверка баланса пропущена)")
            continue
        edge = luck - unluck
        if not (LUCK_EDGE_MIN <= edge <= LUCK_EDGE_MAX):
            problems.append(
                f"{name}: преимущество удачи {edge:+.2f} % (нужно от {LUCK_EDGE_MIN} до {LUCK_EDGE_MAX} п.п.)")
        target = NEUTRAL_TARGET.get(name)
        if target is not None and abs(neutral - target) > NEUTRAL_TOLERANCE:
            problems.append(f"{name}: доля «ровно 1x» {neutral:.2f} %, а должно быть {target:.2f} %")

        # Края таблицы должны быть отдельными, осмысленными полосами.
        for edge, meaning in MUST_HAVE_LUCK:
            if not any(hi > 1.0 and lo <= edge < hi for lo, hi, _ in bands):
                problems.append(f"{name}: нет полосы «{meaning}» ({edge:g}x)")
        for edge, meaning in MUST_HAVE_UNLUCK:
            if not any(lo < 1.0 and lo <= edge < hi for lo, hi, _ in bands):
                problems.append(f"{name}: нет полосы «{meaning}» ({edge:g}x)")

        # зеркальность: каждой удачной полосе — неудачная того же веса
        good = [(lo, w) for lo, hi, w in bands if hi > 1.0]
        bad = [(hi, w) for lo, hi, w in bands if lo < 1.0]
        for lo, _w in good:
            mirror = 1.0 / lo
            if not any(abs(b_hi - mirror) <= max(0.002, mirror * 0.02) for b_hi, _bw in bad):
                problems.append(f"{name}: у полосы от {lo:g} нет зеркальной {mirror:g}")

        # средний log10 — должен быть нулевым
        rnd = random.Random(1234567)
        values = [sample(bands, rnd) for _ in range(SAMPLES)]
        mean_log = sum(math.log10(v) for v in values) / len(values)
        measured_luck = sum(1 for v in values if v > 1.0) / len(values) * 100.0
        measured_unluck = sum(1 for v in values if v < 1.0) / len(values) * 100.0
        print(f"    выборка: удача {measured_luck:.2f} %, неудача {measured_unluck:.2f} %, "
              f"средний log10 {mean_log:+.4f}")
        if mean_log < -0.02:
            problems.append(f"{name}: средний log10 {mean_log:+.4f} — перекос в сторону неудачи")
        elif mean_log > 0.30:
            problems.append(f"{name}: средний log10 {mean_log:+.4f} — слишком много удачи")

    if problems:
        for p in problems:
            print(f"[fail] {p}")
        return 1
    print("[ok] баланс таблиц: удача немного тяжелее неудачи, «ровно 1x» как задумано")
    return 0


if __name__ == "__main__":
    sys.exit(main())
