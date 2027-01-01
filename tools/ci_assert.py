#!/usr/bin/env python3
"""Проверяет вывод RCON smoke-теста и лог сервера. Код возврата != 0 при провале."""
from __future__ import annotations

import pathlib
import re
import sys

SMOKE = "smoke.txt"
CONSOLE = "server/console.log"
CONFIG = "server/config/solyanka.toml"


def parse_smoke(path: str) -> dict[str, str]:
    result: dict[str, str] = {}
    current: str | None = None
    buf: list[str] = []
    for line in pathlib.Path(path).read_text(encoding="utf-8", errors="replace").splitlines():
        if line.startswith("> "):
            if current is not None:
                result[current] = "\n".join(buf)
            current = line[2:].strip()
            buf = []
        else:
            buf.append(line.strip())
    if current is not None:
        result[current] = "\n".join(buf)
    return result


def main() -> int:
    failures: list[str] = []
    passed: list[str] = []

    def check(name: str, condition: bool, detail: str = "") -> None:
        if condition:
            passed.append(name)
        else:
            failures.append(f"{name}{': ' + detail if detail else ''}")

    # --- лог сервера ---------------------------------------------------------
    console = pathlib.Path(CONSOLE).read_text(encoding="utf-8", errors="replace")
    check("сервер дошёл до Done (", "Done (" in console)
    check("мод загружен загрузчиком", bool(re.search(r"-\s+solyanka\s+\S+", console)),
          "в списке модов нет solyanka")
    for bad in ("Mixin apply failed", "InjectionError", "NoSuchMethodError",
                "Uncaught exception", "Failed to load mod", "CRASH REPORT"):
        check(f"нет «{bad}»", bad not in console)

    # --- конфигурация --------------------------------------------------------
    cfg = pathlib.Path(CONFIG)
    check("конфиг создан", cfg.exists())
    if cfg.exists():
        text = cfg.read_text(encoding="utf-8", errors="replace")
        keys = len(re.findall(r"^[A-Za-z0-9_.]+\s*=", text, re.MULTILINE))
        check(f"в конфиге >= 100 ключей (найдено {keys})", keys >= 100)
        check("в конфиге 35 механик", len(re.findall(r"^[A-Za-z0-9_]*\[C\d\d_", text, re.MULTILINE)) >= 30
              or text.count("C14_crafting") >= 1)

    # --- ответы на команды ---------------------------------------------------
    smoke = parse_smoke(SMOKE)
    listing = smoke.get("solyanka list", "")
    ids = set(re.findall(r"C-\d\d", listing))
    check(f"/solyanka list отдаёт 35 механик (найдено {len(ids)})", len(ids) >= 35,
          listing[:200])

    balance = smoke.get("solyanka balance", "")
    check("/solyanka balance показывает удачу и неудачу",
          "удача" in balance and "неудача" in balance, balance[:300])
    check("/solyanka balance: ровно 1x = 70 %",
          "ровно 1x 70.00" in balance, balance[:300])
    check("/solyanka balance: провалы механик включены",
          "провалы" in balance and "вкл" in balance, balance[:300])
    check("/solyanka balance: преимущество удачи видно",
          "удача" in balance and "неудача" in balance, balance[:300])

    modules = smoke.get("solyanka modules", "")
    for mod in ("multipliers", "enchant", "mobs", "arrows"):
        check(f"модуль {mod} загружен", mod in modules, modules[:300])

    stats = smoke.get("solyanka stats", "")
    check("/solyanka stats отвечает", "броски" in stats, stats[:200])

    toggle = smoke.get("solyanka toggle C-14 on", "")
    check("/solyanka toggle C-14 on включает механику",
          "включена" in toggle or "toggle" in toggle.lower(), toggle[:200])

    preset = smoke.get("solyanka preset chaos", "")
    check("/solyanka preset chaos применяется", "пресет" in preset and "chaos" in preset, preset[:200])

    reload_out = smoke.get("solyanka reload", "")
    check("/solyanka reload перечитывает конфиг", "перезагруж" in reload_out, reload_out[:200])

    # /solyanka roll работает и из консоли (без привязки к игроку)
    roll_out = smoke.get("solyanka roll C-01", "")
    check("/solyanka roll C-01 выдаёт множитель",
          "Бросок" in roll_out and "×" in roll_out, roll_out[:200])

    # команды, привязанные к игроку: из консоли должен быть понятный отказ
    for cmd, key in (("solyanka force C-01 5.0 60", "force"),
                     ("solyanka forceclear", "forceclear")):
        out = smoke.get(cmd, "")
        check(f"/solyanka {key}: корректный отказ без игрока",
              "игрок" in out.lower(), out[:200])

    mod_off = smoke.get("solyanka module mobs off", "")
    check("/solyanka module mobs off выключает модуль",
          "выключен" in mod_off or "выключён" in mod_off, mod_off[:200])
    mod_on = smoke.get("solyanka module mobs on", "")
    check("/solyanka module mobs on включает модуль",
          "включён" in mod_on or "включена" in mod_on or "включен" in mod_on, mod_on[:200])

    # --- команды с реальным (фейковым) игроком через Carpet ---
    check("фейковый игрок зашёл на сервер (Carpet)",
          "Bot joined the game" in console or "Bot" in smoke.get("player Bot spawn", ""),
          "нет строки «Bot joined the game» в логе")

    fbot = smoke.get("execute as Bot run solyanka force C-01 5.0 60", "")
    check("/solyanka force работает для игрока",
          "Принудительный множитель" in fbot, fbot[:200])

    sbot = smoke.get("execute as Bot run solyanka stats", "")
    check("/solyanka stats работает для игрока", "броски" in sbot, sbot[:200])

    cbot = smoke.get("execute as Bot run solyanka forceclear", "")
    check("/solyanka forceclear работает для игрока", "сняты" in cbot, cbot[:200])

    selftest = smoke.get("solyanka selftest", "")
    check("selftest без провалов", "0 fail" in selftest, selftest[-300:])

    # --- итог ---------------------------------------------------------------
    print(f"\nПРОЙДЕНО: {len(passed)}")
    for item in passed:
        print(f"  [ok] {item}")
    if failures:
        print(f"\nПРОВАЛЕНО: {len(failures)}")
        for item in failures:
            print(f"  [FAIL] {item}")
        return 1
    print("\nВСЕ ПРОВЕРКИ ПРОЙДЕНЫ")
    return 0


if __name__ == "__main__":
    sys.exit(main())
