#!/usr/bin/env python3
"""Resize gendash/packaging/icon.png into the launcher icons. Only needed after changing it."""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SIZES = {"ldpi": 36, "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

with Image.open(ROOT / "gendash/packaging/icon.png") as art:
    art = art.convert("RGBA")
for name, side in SIZES.items():
    path = ROOT / f"gendash/src/main/res/drawable-{name}/gendash.png"
    art.resize((side, side), Image.Resampling.LANCZOS).save(path, optimize=True)
    print(f"{side}x{side}  {path.relative_to(ROOT)}")
