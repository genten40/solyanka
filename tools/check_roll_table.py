#!/usr/bin/env python3
"""Проверка таблиц множителей в MultiplierRoll.java.

Ловит две ошибки, которые уже случались:
  1. сумма весов != 100 % (тогда часть диапазона недостижима);
  2. нулевой вес у полосы — такой множитель «невозможен» на практике.

Запуск: python3 tools/check_roll_table.py   (exit 1 при ошибке)
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

SRC = Path("core/src/main/java/com/solyanka/core/MultiplierRoll.java")
BAND = re.compile(
    r'new Band\(\s*([0-9.]+)\s*,\s*([0-9.]+)\s*,\s*([0-9.]+)\s*,\s*(true|false)\s*,\s*(true|false)\s*\)'
)
TABLE = re.compile(r'TABLES\.put\(\s*"([a-z_]+)"\s*,\s*new Table\(new Band\[\]\{(.*?)\}\)\);', re.S)

MIN_SHARE = 0.005  # даже самая редкая полоса должна быть вероятна (0.005 %)


def main() -> int:
    text = SRC.read_text(encoding="utf-8")
    tables = TABLE.findall(text)
    if not tables:
        print("[fail] не найдено ни одной таблицы весов")
        return 1

    problems = []
    for name, body in tables:
        bands = BAND.findall(body)
        if not bands:
            problems.append(f"{name}: полосы не распознаны")
            continue
        weights = [float(w) for _, _, w, _, _ in bands]
        total = sum(weights)
        ones = sum(float(w) for lo, hi, w, _, _ in bands if float(lo) == 1.0 and float(hi) == 1.0)
        print(f"{name}: полос {len(bands)}, сумма {total:.4f} %, ровно 1.0 -> {ones:.2f} %")
        if abs(total - 100.0) > 0.001:
            problems.append(f"{name}: сумма весов {total:.4f} % вместо 100 %")
        if ones <= 0.0:
            problems.append(f"{name}: нет полосы «ровно 1.0»")
        for (lo, hi, w, lo_in, hi_in), weight in zip(bands, weights):
            lo_f, hi_f = float(lo), float(hi)
            if weight < MIN_SHARE:
                problems.append(f"{name}: полоса ({lo}, {hi}] вес {weight} % — множитель практически невозможен")
            if hi_f < lo_f:
                problems.append(f"{name}: полоса ({lo}, {hi}] перевёрнута")
            if lo_f == hi_f and lo_in != "true":
                problems.append(f"{name}: точка {lo} не включается")

    if problems:
        for p in problems:
            print(f"[fail] {p}")
        return 1
    print("[ok] таблицы множителей корректны, все полосы достижимы")
    return 0


if __name__ == "__main__":
    sys.exit(main())
