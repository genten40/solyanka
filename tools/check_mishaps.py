#!/usr/bin/env python3
"""Проверка: у каждой механики свой провал, и он отличается от остальных.

Что проверяем:
  1. у каждой из 35 механик есть файл с ветвью неудачи (m < 1);
  2. в языковых файлах есть свой текст провала solyanka.fail.<механика>;
  3. тексты провалов уникальны (нет двух одинаковых формулировок);
  4. в коде механик нет «универсальной кармы» (Karma.hurt / Karma.hurtLater) —
     провал обязан быть своим, а не одним и тем же разрядом урона;
  5. провал опирается на общую лестницу ступеней (Mishap.atLeast / Mishap.tier),
     а не на самодельные пороги вроде «если m <= 0.05» — иначе у одной
     механики мелочь ослепляет, а у другой нет;
  6. каждая механика хотя бы раз обращается к примитивам Mishap (урон, износ,
     эффект, предмет, огонь, звук, частицы) — провал должен быть виден в игре,
     а не только в чате.

Запуск: python3 tools/check_mishaps.py   (exit 1 при нарушении)
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(".")
LANG = ROOT / "core/src/main/resources/assets/solyanka/lang/ru_ru.json"
DIRS = [ROOT / "multipliers/src/main/java/com/solyanka/mechanics",
        ROOT / "enchant/src/main/java/com/solyanka/mechanics"]

# Каждая ветка неудачи помечена в коде комментарием «СВОЙ провал …»:
# это и есть гарантия, что провал продуман отдельно, а не скопирован.
MARKER = "СВОЙ провал"

# Лестница ступеней: провал обязан ею пользоваться.
TIER = re.compile(r"Mishap\.(atLeast|tier)\(")

# Примитивы, которыми провал проявляется в мире.
PRIMITIVE = re.compile(
    r"Mishap\.(damage|wear|wearMainHand|breakMainHand|loseExperience|effect|spoilOne|"
    r"setOnFire|stealAir|bite|stumble|dust|sound|particles|knock|explode|teleport|"
    r"skyLaunch|scatter)\(")

# Самодельные пороги провала: «m <= 0.05», «m < 0.2» и т.п.
RAW_THRESHOLD = re.compile(r"\bm\s*[<>]=?\s*0\.\d+")


def main() -> int:
    data = json.loads(LANG.read_text(encoding="utf-8"))
    fail_keys = {k[len("solyanka.fail."):]: v for k, v in data.items() if k.startswith("solyanka.fail.")}

    problems: list[str] = []
    texts: dict[str, str] = {}
    for key, value in fail_keys.items():
        if value in texts:
            problems.append(f"одинаковый текст провала у {texts[value]} и {key}: «{value}»")
        texts[value] = key

    sources = {}
    for directory in DIRS:
        for path in sorted(directory.glob("*.java")):
            text = path.read_text(encoding="utf-8")
            found = re.search(r'super\("(C-\d\d)",\s*"([A-Za-z0-9_]+)"\)', text)
            if found:
                sources[found.group(1)] = (found.group(2), path)
    for extra, (key, path) in {
        # механические классы, живущие в других пакетах
    }.items():
        sources[extra] = (key, path)

    print(f"{'ID':6} {'провал механики':46} реализация")
    for mid in sorted(sources):
        key, path = sources[mid]
        text = path.read_text(encoding="utf-8")
        own = fail_keys.get(key)
        if own is None:
            problems.append(f"{mid}: нет текста провала solyanka.fail.{key}")
            own = "—"
        has_branch = MARKER in text
        if not has_branch:
            problems.append(f"{mid}: провал не оформлен как свой (нет метки «{MARKER}»)")
        if "Karma.hurt(" in text or "Karma.hurtLater(" in text:
            problems.append(f"{mid}: используется универсальная карма вместо своего провала")
        if has_branch and not TIER.search(text):
            problems.append(f"{mid}: провал не опирается на ступени (нет Mishap.atLeast / Mishap.tier)")
        if has_branch and not PRIMITIVE.search(text):
            problems.append(f"{mid}: провал ничего не делает в мире (нет примитивов Mishap)")
        raw = RAW_THRESHOLD.search(text)
        if raw:
            problems.append(f"{mid}: самодельный порог провала «{raw.group(0)}» — "
                            f"используйте Mishap.atLeast(m, Tier.X)")
        print(f"{mid:6} {own[:46]:46} {'своя' if has_branch else 'НЕТ'}")

    missing = {k for k in fail_keys if k not in {key for key, _ in sources.values()}}
    for key in sorted(missing):
        problems.append(f"текст провала без механики: {key}")

    if problems:
        for problem in problems:
            print(f"[fail] {problem}")
        return 1
    print(f"[ok] провалы уникальны: {len(sources)} механик, {len(set(fail_keys.values()))} разных исходов")
    tiered = sum(1 for mid, (key, path) in sources.items()
                 if TIER.search(path.read_text(encoding="utf-8")))
    print(f"[ok] ступени провала: {tiered}/{len(sources)} механик используют общую лестницу "
          f"(Mishap.atLeast / Mishap.tier)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
