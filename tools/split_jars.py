#!/usr/bin/env python3
"""Нарезает общий (уже отремапленный) jar Solyanka на самостоятельные моды.

Использование:
    python3 tools/split_jars.py <общий.jar> <каталог_вывода> <версия>

На выходе — пять файлов:

    solyanka-core-<v>.jar         ядро (обязательно)
    solyanka-multipliers-<v>.jar  множители (механики C)
    solyanka-enchant-<v>.jar      зачарования (модуль A)
    solyanka-mobs-<v>.jar         умные мобы (модуль E)
    solyanka-arrows-<v>.jar       особые стрелы (модуль F)

Каждый модуль получает только свои классы, свой fabric.mod.json и свой
mixin-конфиг — в игре можно ставить любой набор (ядро обязательно).
"""
from __future__ import annotations

import json
import shutil
import sys
import zipfile
from pathlib import Path

CORE_MIXINS = {"AbstractFurnaceBlockEntityAccessor", "BrewingStandBlockEntityAccessor", "EntityMixin"}
ENCHANT_MIXINS = {
    "AnvilScreenHandlerMixin", "CrossbowItemMixin", "EnchantmentHelperMixin", "EnchantmentMixin",
    "EnchantmentScreenHandlerMixin", "ExperienceOrbSpawnMixin", "ForgingScreenHandlerAccessor",
    "GrindstoneSlotMixin", "ItemStackMixin", "QuickChargeEnchantmentMixin", "AnvilScreenMixin",
}
MOB_MIXINS = {"AbstractSkeletonEntityMixin", "ZombieEntityMixin", "MeleeAttackGoalMixin", "MobEntityAccessor"}
ARROW_MIXINS = {"ArrowEntityMixin", "ArrowEntitySpawnMixin"}

ENCHANT_MECHANICS = {"AnvilRepairMechanic", "EnchantingMechanic", "GrindstoneMechanic"}
ARROW_MECHANICS = {"ShootingMechanic"}

CORE_PACKAGES = ("api/", "command/", "config/", "core/", "events/", "net/", "registry/", "util/")
CORE_TOP_CLASSES = {"SolyankaMod"}


def classify(name: str) -> str:
    """Куда положить файл из общего jar: core | multipliers | enchant | mobs | arrows | all."""
    if name == "META-INF/MANIFEST.MF" or name.startswith("solyanka-modules/"):
        return "all"
    if name == "solyanka-refmap.json":
        return "all"          # refmap общий: копируется в каждый модуль
    if name == "solyanka.mixins.json":
        return "core"
    if name.startswith("solyanka_") and name.endswith(".mixins.json"):
        return name[len("solyanka_"):-len(".mixins.json")]
    if name.startswith("assets/") or "/" not in name:
        return "core"
    if not name.startswith("com/solyanka/"):
        return "core"
    rest = name[len("com/solyanka/"):]

    if rest.startswith("mixin/"):
        stem = rest[len("mixin/"):].removesuffix(".class")
        if "$" in stem:
            stem = stem.split("$")[0]
        if "/" in stem:                      # client/AnvilScreenMixin
            return "enchant"
        if stem in ENCHANT_MIXINS:
            return "enchant"
        if stem in MOB_MIXINS:
            return "mobs"
        if stem in ARROW_MIXINS:
            return "arrows"
        if stem in CORE_MIXINS:
            return "core"
        return "multipliers"

    if rest.startswith("mechanics/"):
        stem = rest[len("mechanics/"):].removesuffix(".class")
        if "$" in stem:
            stem = stem.split("$")[0]
        if stem in ENCHANT_MECHANICS:
            return "enchant"
        if stem in ARROW_MECHANICS:
            return "arrows"
        return "multipliers"

    for prefix, module in (("smart/", "mobs"), ("mobs/", "mobs"), ("enchant/", "enchant"),
                           ("arrows/", "arrows"), ("multipliers/", "multipliers")):
        if rest.startswith(prefix):
            return module

    return "core"


def main() -> int:
    if len(sys.argv) != 4:
        print(__doc__)
        return 2
    source, out_dir, version = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3]
    if not source.exists():
        print(f"НЕ НАЙДЕН общий jar: {source}")
        return 1

    out_dir.mkdir(parents=True, exist_ok=True)
    for old in out_dir.glob("solyanka-*.jar"):
        old.unlink()

    buckets: dict[str, list[tuple[zipfile.ZipInfo, bytes]]] = {
        m: [] for m in ("core", "multipliers", "enchant", "mobs", "arrows")
    }
    descriptors: dict[str, dict] = {}
    shared: list[tuple[zipfile.ZipInfo, bytes]] = []

    with zipfile.ZipFile(source) as jar:
        for info in jar.infolist():
            if info.is_dir():
                continue
            data = jar.read(info.filename)
            target = classify(info.filename)
            if info.filename.startswith("solyanka-modules/"):
                key = Path(info.filename).stem
                descriptors[key] = json.loads(data.decode("utf-8"))
                continue
            if target == "all":
                shared.append((info, data))
                continue
            if target is None:
                continue
            buckets[target].append((info, data))

    for module, files in buckets.items():
        descriptor = descriptors.get(module)
        if descriptor is None:
            print(f"НЕТ описателя для модуля {module}")
            return 1
        archive = out_dir / f"solyanka-{module}-{version}.jar"
        with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as out:
            for info, data in files + shared:
                out.writestr(info, data)
            out.writestr("fabric.mod.json", json.dumps(descriptor, ensure_ascii=False, indent=2))
            out.writestr("LICENSE_solyanka", b"MIT License\n\nCopyright (c) 2026 Solyanka contributors\n")
        classes = sum(1 for i, _ in files if i.filename.endswith(".class"))
        print(f"  {archive.name}: {len(files)} записей, классов {classes}")

    # контроль: все классы из исходного jar должны попасть ровно в один модуль
    assigned = {i.filename for files in buckets.values() for i, _ in files}
    with zipfile.ZipFile(source) as jar:
        skipped = [n for n in jar.namelist()
                   if n.endswith(".class") and n not in assigned]
    if skipped:
        print(f"ВНИМАНИЕ: не распределены классы: {skipped[:5]}")
        return 1
    print(f"Готово: 5 модов в {out_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
