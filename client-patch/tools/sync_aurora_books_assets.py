#!/usr/bin/env python3
"""Copy tracked Aurora Books assets/default Scholar settings into the local modpack tree."""
from pathlib import Path
import shutil

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "client-patch" / "aurora-books-client" / "src" / "main" / "resources"
PACK = ROOT / "modpack"

for asset_root in [SOURCE / "assets"]:
    for file in asset_root.rglob("*"):
        if not file.is_file():
            continue
        relative = file.relative_to(SOURCE)
        target = PACK / "kubejs" / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(file, target)
        print("copied", target.relative_to(ROOT))

config_source = ROOT / "client-patch" / "aurora-books-client" / "defaults" / "config"
config_target = PACK / "config"
config_target.mkdir(parents=True, exist_ok=True)
for file in config_source.glob("*.toml"):
    target = config_target / file.name
    shutil.copyfile(file, target)
    print("copied", target.relative_to(ROOT))
