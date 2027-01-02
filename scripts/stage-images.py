#!/usr/bin/env python3
"""Copy the pictures the app uses from gendash/images into one Android resource folder.

aapt2 skips subfolders, so the pictures in backgrounds/, icons/ and
menu_backgrounds/ are put side by side. Each keeps its file name as the resource
name. When two share a name, the later one gets its folder's name in front.

A missing picture stops the build, because the app would otherwise quietly show
its plain drawing instead.

Usage: stage-images.py <dest-res-dir>
"""
import re
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
IMAGES = ROOT / "gendash/images"
JAVA = ROOT / "gendash/src/main/java/one/gendash"


def wanted():
    """Every picture name the app passes to DashStyle.factoryArt."""
    names = set()
    for file, pattern in (("DashStyle.java", r'factoryArt\(\w+ \? "(\w+)" : "(\w+)"\)'),
                          ("SettingsTiles.java", r'\b[A-Z]+\("(\w+)"\)'),
                          ("GenDashActivity.java", r'(?m)^        [A-Z_]+\("[^"]+", \w+, "[^"]+", "(\w+)"\)[,;]')):
        found = re.findall(pattern, (JAVA / file).read_text(encoding="utf-8"))
        if not found:
            sys.exit(f"stage-images.py no longer recognizes the picture names in {file}.")
        for match in found:
            names.update([match] if isinstance(match, str) else match)
    return names


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    dest = Path(sys.argv[1])
    shutil.rmtree(dest, ignore_errors=True)
    out = dest / "drawable-hdpi"
    out.mkdir(parents=True)
    needed, taken = wanted(), set()
    for f in sorted(IMAGES.rglob("*.png")):
        name = f"{f.parent.name}_{f.stem}" if f.stem in taken else f.stem
        taken.add(name)
        if name in needed:
            shutil.copy2(f, out / f"{name}.png")
        else:
            print(f"Not used by the app, left out: {f.relative_to(IMAGES).as_posix()}")
    if needed - taken:
        sys.exit(f"Missing from {IMAGES}: {', '.join(sorted(needed - taken))}")
    print(f"Pictures: {len(needed)}", flush=True)


if __name__ == "__main__":
    main()
