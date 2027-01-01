#!/usr/bin/env python3
"""Проверка баланса таблиц множителей: удача == неудача.

Читает полосы прямо из MultiplierRoll.java (никаких копий чисел) и проверяет:
  1. вес удачи и вес неудачи отличаются не больше чем на 0.5 %;
  2. нейтраль (ровно 1.0) не больше 25 % — иначе «иксы» почти не играют;
  3. у каждой удачной полосы есть зеркальная неудачная (m -> 1/m) того же веса;
  4. средний log10 образцов ≈ 0 (нет перекоса).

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

TOLERANCE = 0.5      # допустимый перекос удача/неудача, %
# Старая таблица 1.2.x намеренно оставлена «как было» — её баланс не проверяем.
EXEMPT = {"classic_table"}
MAX_NEUTRAL = 25.0   # максимальная доля «ровно 1.0», %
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
        if abs(luck - unluck) > TOLERANCE:
            problems.append(f"{name}: перекос удача/неудача {luck - unluck:+.2f} %")
        if neutral > MAX_NEUTRAL:
            problems.append(f"{name}: слишком много нейтрали {neutral:.2f} % (макс {MAX_NEUTRAL} %)")

        # зеркальность: каждой удачной полосе — неудачная того же веса
        good = [(lo, w) for lo, hi, w in bands if hi > 1.0]
        bad = [(hi, w) for lo, hi, w in bands if lo < 1.0]
        for lo, w in good:
            mirror = 1.0 / lo
            if not any(abs(b_hi - mirror) <= max(0.002, mirror * 0.02) and abs(b_w - w) < 1e-6
                       for b_hi, b_w in bad):
                problems.append(f"{name}: у полосы от {lo:g} нет зеркальной {mirror:g} весом {w:g} %")

        # средний log10 — должен быть нулевым
        rnd = random.Random(1234567)
        values = [sample(bands, rnd) for _ in range(SAMPLES)]
        mean_log = sum(math.log10(v) for v in values) / len(values)
        measured_luck = sum(1 for v in values if v > 1.0) / len(values) * 100.0
        measured_unluck = sum(1 for v in values if v < 1.0) / len(values) * 100.0
        print(f"    выборка: удача {measured_luck:.2f} %, неудача {measured_unluck:.2f} %, "
              f"средний log10 {mean_log:+.4f}")
        if abs(mean_log) > 0.05:
            problems.append(f"{name}: средний log10 {mean_log:+.4f} — перекос в сторону "
                            f"{'удачи' if mean_log > 0 else 'неудачи'}")

    if problems:
        for p in problems:
            print(f"[fail] {p}")
        return 1
    print("[ok] баланс таблиц: удача и неудача равны")
    return 0


if __name__ == "__main__":
    sys.exit(main())
