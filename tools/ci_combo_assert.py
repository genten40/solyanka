#!/usr/bin/env python3
"""Проверяет, что сервер поднялся с заданным набором модулей.

Использование: python3 tools/ci_combo_assert.py <ожидаемые модули через запятую>

Смысл проверки — независимость модов: ядро + ЛЮБОЙ набор модулей должно
стартовать без ошибок, а `/solyanka selftest` — проходить без провалов.
"""
from __future__ import annotations

import pathlib
import sys

SMOKE = pathlib.Path("smoke.txt")
CONSOLE = pathlib.Path("server/console.log")


def main() -> int:
    expected = [m.strip() for m in (sys.argv[1] if len(sys.argv) > 1 else "all").split(",") if m.strip()]
    console = CONSOLE.read_text(encoding="utf-8", errors="replace") if CONSOLE.exists() else ""
    smoke = SMOKE.read_text(encoding="utf-8", errors="replace") if SMOKE.exists() else ""

    failures: list[str] = []

    if "Done (" not in console:
        failures.append("сервер не дошёл до готовности (нет 'Done (')")
    for marker in ("Failed to load mod", "Mixin apply failed", "CRASH REPORT", "Incompatible mods"):
        if marker in console:
            failures.append(f"в логе есть «{marker}»")

    # selftest из smoke-вывода
    selftest_line = ""
    for line in smoke.splitlines():
        if "selftest:" in line:
            selftest_line = line.strip()
    if not selftest_line:
        failures.append("нет вывода /solyanka selftest")
    elif "0 fail" not in selftest_line:
        failures.append(f"selftest с провалами: {selftest_line}")

    # какие модули реально загрузились
    modules_line = ""
    for line in console.splitlines():
        if "Модуль «" in line:
            modules_line += line + "\n"
    if expected != ["all"]:
        for module in expected:
            if module == "core":
                continue
            if f"({module})" not in modules_line and f"«{module}»" not in modules_line:
                if module not in modules_line:
                    failures.append(f"модуль {module} не зарегистрировался")

    print(f"Набор: {', '.join(expected)}")
    print(modules_line.strip() or "(нет строк о модулях)")
    if failures:
        print("\nПРОВАЛЕНО:")
        for f in failures:
            print(f"  [FAIL] {f}")
        print("\n--- хвост лога ---")
        print("\n".join(console.splitlines()[-40:]))
        return 1
    print("\nOK: набор работает без сбоев")
    return 0


if __name__ == "__main__":
    sys.exit(main())
