#!/usr/bin/env python3
"""Проверка языка: каждая строка, которую мод показывает игроку, должна быть
в ru_ru.json, иначе игрок увидит сырой ключ вида `solyanka.fall.launch`.

Почему это отдельная проверка. В 1.4.0 уже был случай: на сервере
`Component.getString()` не переводит ключи, и `/solyanka last` показывал
игроку `solyanka.last.header` вместо текста. Глазами такое не поймать —
нужен скрипт.

Проверяется:
  1) все ключи из `Text.translatable("...")` / `.translatable("...")` в коде
     есть в assets/solyanka/lang/ru_ru.json;
  2) в JSON нет ключей, которые никто не использует (предупреждение, не ошибка).

Запуск: python3 tools/check_lang.py
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LANG = ROOT / "core/src/main/resources/assets/solyanka/lang/ru_ru.json"
KEY_PATTERN = re.compile(r'(?:Text\.)?translatable\(\s*"([\w.]+)"')


def main() -> int:
    if not LANG.exists():
        print(f"нет файла {LANG}")
        return 1
    lang = json.loads(LANG.read_text(encoding="utf-8"))
    used: dict[str, list[str]] = {}
    for path in sorted(ROOT.glob("*/src/main/java/com/solyanka/**/*.java")):
        text = path.read_text(encoding="utf-8")
        for match in KEY_PATTERN.finditer(text):
            key = match.group(1)
            used.setdefault(key, []).append(str(path.relative_to(ROOT)))

    # Ключи, склеенные в коде ("solyanka.fail." + ступень), проверяем как префиксы:
    # главное, чтобы в файле был хотя бы один ключ с таким началом.
    missing = {}
    for key, files in used.items():
        # Чужие ключи (ванильные вроде enchantment.level.N) — не наша забота.
        if not key.startswith("solyanka."):
            continue
        if key.endswith("."):
            if not any(existing.startswith(key) for existing in lang):
                missing[key] = files
            continue
        if key not in lang:
            missing[key] = files
    prefixes = [key for key in used if key.endswith(".")]
    unused = [key for key in lang
              if key not in used and not any(key.startswith(prefix) for prefix in prefixes)]

    if missing:
        for key, files in sorted(missing.items()):
            print(f"  [!!] нет перевода: {key} — {files[0]}")
        print(f"язык: {len(missing)} ключей без перевода")
        return 1

    if unused:
        print(f"      не упоминаются в коде напрямую ({len(unused)}): "
              f"{', '.join(sorted(unused)[:8])}{' …' if len(unused) > 8 else ''}")
    # Итог всегда последней строкой: в CI по хвосту лога видно результат.
    print(f"[ok] язык: {len(used)} ключей используются, все есть в ru_ru.json "
          f"(всего в файле {len(lang)})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
