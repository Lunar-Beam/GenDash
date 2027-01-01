#!/usr/bin/env python3
"""Flatten gendash/oem/res subfolders into a flat Android resource tree.

aapt2 needs res/drawable-<dpi>/<name>.<ext>; anything in a deeper subfolder is
silently skipped. The car art is kept in subfolders (backgrounds/, icons/,
menu_backgrounds/) to stay organized, so copy each image up to its
drawable-<dpi> root, keeping the file's own name as the resource name. Source
files are never renamed or moved. Only a name used by two files is
disambiguated, by prefixing the later one with its folder.

Only the pictures the app's code asks for are copied. A missing one stops the
build, because the app would otherwise quietly show its plain drawing instead.

Usage: stage_oem.py <oem/res> <dest-res-dir>
"""
import re
import shutil
import sys
from pathlib import Path

IMAGES = {".png", ".webp", ".jpg", ".jpeg", ".gif", ".xml"}


JAVA = Path(__file__).resolve().parents[1] / "gendash/src/main/java/one/gendash"


def wanted():
    """Every picture name the app passes to DashStyle.factoryArt."""
    names = set()
    for file, pattern in (("DashStyle.java", r'factoryArt\(\w+ \? "(\w+)" : "(\w+)"\)'),
                          ("SettingsTiles.java", r'\b[A-Z]+\("(\w+)"\)'),
                          ("GenDashActivity.java", r'(?m)^        [A-Z_]+\("[^"]+", \w+, "[^"]+", "(\w+)"\)[,;]')):
        found = re.findall(pattern, (JAVA / file).read_text(encoding="utf-8"))
        if not found:
            sys.exit(f"stage_oem.py no longer recognizes the picture names in {file}.")
        for match in found:
            names.update([match] if isinstance(match, str) else match)
    return names


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    src, dest = Path(sys.argv[1]), Path(sys.argv[2])
    shutil.rmtree(dest, ignore_errors=True)
    needed, staged = wanted(), set()
    for res_dir in sorted(p for p in src.iterdir() if p.is_dir()):
        out = dest / res_dir.name
        out.mkdir(parents=True)
        taken = set()
        for f in sorted(res_dir.rglob("*")):
            if not f.is_file() or f.suffix.lower() not in IMAGES:
                continue
            name = f.stem
            if name in taken:  # two files share a name: keep the first, fold the folder in
                name = f"{f.parent.name}_{f.stem}"
            taken.add(name)
            if name not in needed:
                print(f"Not used by the app, left out: {f.relative_to(src).as_posix()}")
                continue
            staged.add(name)
            shutil.copy2(f, out / f"{name}{f.suffix.lower()}")
    if needed - staged:
        sys.exit(f"Missing from {src}: {', '.join(sorted(needed - staged))}")
    print(f"Factory pictures: {len(staged)} of {len(needed)}", flush=True)


if __name__ == "__main__":
    main()
