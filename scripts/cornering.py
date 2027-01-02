#!/usr/bin/env python3
# Copyright (C) 2026 GenDash contributors.  SPDX-License-Identifier: GPL-3.0-only
"""Finds which car readings change with cornering in an Advanced Logs recording.

    python scripts/cornering.py GenDash-signals.zip

Takes the ZIP, or a folder with messages.bin. Only reads the recording.
"""
import collections
import pathlib
import random
import struct
import sys
import zipfile

STEP_MS = 100
WINDOW = 100  # Steps on each side of the average that is taken out, so slow drift does not count: 10 s.
SHIFTS = 40
KNOWN = {0x09: "turn signals", 0x30: "G-force and yaw", 0x53: "steering angle", 0x5C: "copy of forward G", 0x6E: "wheel speeds"}
WHEELS = (("front left", 0), ("front right", 16), ("rear left", 32), ("rear right", 48))
TIRES = (("front left", 16), ("front right", 24), ("rear left", 32), ("rear right", 40))


def messages(raw):
    """Number -> [(ms, data as one integer, bits)]. Layout in docs/car-messages.md."""
    found, pending, at = collections.defaultdict(list), bytearray(), 0
    while at + 6 <= len(raw):
        ms, size = struct.unpack_from(">IH", raw, at)
        pending += raw[at + 6:at + 6 + size]
        at += 6 + size
        while len(pending) >= 264:
            check = 0
            for b in pending[:264]:
                check ^= b
            if pending[0] != 0xFF or pending[8] != 0xC7 or check:
                del pending[0]
                continue
            bundle = bytes(pending[:264])
            del pending[:264]
            i = 11
            for _ in range(bundle[9] | bundle[10] << 8):
                if i + 2 > 263 or i + 2 + bundle[i + 1] > 263:
                    break
                number, length = bundle[i], bundle[i + 1]
                found[number].append((ms, int.from_bytes(bundle[i + 2:i + 2 + length], "little"), length * 8))
                i += 2 + length
    return found


def steady(rows, steps):
    """The newest message at every step."""
    out, k = [], 0
    for step in range(steps):
        while k + 1 < len(rows) and rows[k + 1][0] <= step * STEP_MS:
            k += 1
        out.append(rows[k][1])
    return out


def level(values, keep):
    """Takes out slow drift, keeps the chosen steps, and scales so that a dot product is the correlation."""
    total = [0]
    for v in values:
        total.append(total[-1] + v)
    out = []
    for i in keep:
        a, b = max(0, i - WINDOW), min(len(values), i + WINDOW + 1)
        out.append(values[i] - (total[b] - total[a]) / (b - a))
    mean = sum(out) / len(out)
    out = [v - mean for v in out]
    size = sum(v * v for v in out) ** 0.5
    return [v / size for v in out] if size > 1e-9 else None


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def analyse(found):
    missing = [f"{n:02X}" for n in (0x30, 0x6E) if not found.get(n)]
    if missing:
        raise SystemExit("The recording has no message " + " or ".join(missing) + ".")
    steps = max(rows[-1][0] for rows in found.values()) // STEP_MS + 1
    grid = {n: steady(rows, steps) for n, rows in found.items()}
    speeds = {name: [(d >> bit & 0x3FFF) * 0.03125 for d in grid[0x6E]] for name, bit in WHEELS}
    side = [((d & 0x7FF) * 0.01 - 10.23) / 9.80665 for d in grid[0x30]]
    keep = [i for i in range(steps) if sum(s[i] for s in speeds.values()) / 4 > 10 and grid[0x30][i] & 0x7FF != 0x7FF]
    if len(keep) < 300:
        raise SystemExit("The recording needs at least 30 seconds of driving.")
    turn = level(side, keep)
    if turn is None:
        raise SystemExit("The recording has no turns.")

    # Every 8 bits in a row, signed and unsigned: a reading can start at any bit.
    fields = {}
    for n, rows in found.items():
        for bit in range(rows[0][2] - 7):
            plain = [d >> bit & 255 for d in grid[n]]
            if len({plain[i] for i in keep}) < 3:
                continue
            signed = [v - 256 if v > 127 else v for v in plain]
            fields[n, bit] = [f for f in (level(plain, keep), level(signed, keep)) if f]

    def strongest(target):
        return {key: max((dot(f, target) for f in forms), key=abs) for key, forms in fields.items() if forms}

    # Chance level: the same search with the turns moved to the wrong time.
    pick = random.Random(1)
    gap = min(100, len(turn) // 4)
    chance = []
    for _ in range(SHIFTS):
        k = pick.randrange(gap, len(turn) - gap)
        moved = strongest(turn[k:] + turn[:k])
        chance.append(max(abs(r) for key, r in moved.items() if key[0] not in KNOWN))
    limit = sorted(chance)[int(SHIFTS * 0.95) - 1]

    best = {}
    for (n, bit), r in strongest(turn).items():
        if n not in best or abs(r) > abs(best[n][1]):
            best[n] = bit, r

    checks = {
        "rear wheels, right minus left": level([r - l for r, l in zip(speeds["rear right"], speeds["rear left"])], keep),
        "front wheels, right minus left": level([r - l for r, l in zip(speeds["front right"], speeds["front left"])], keep),
    }
    if found.get(0x66):
        for name, bit in TIRES:
            checks["tire pressure " + name] = level([d >> bit & 255 for d in grid[0x66]], keep)
    return {
        "driving": len(keep) / 10,
        "left": sum(side[i] > 0.1 for i in keep) / 10,
        "right": sum(side[i] < -0.1 for i in keep) / 10,
        "peak": max(abs(side[i]) for i in keep),
        "limit": limit,
        "best": best,
        "checks": {name: dot(f, turn) if f else None for name, f in checks.items()},
    }


def report(result):
    print(f"Driving {result['driving']:.0f} s. Left turns {result['left']:.0f} s, right turns {result['right']:.0f} s, "
          f"hardest {result['peak']:.2f} G.")
    print(f"1.00 follows cornering exactly. Below {result['limit']:.2f} can be chance.\n")
    for name, r in result["checks"].items():
        print(f"  {name:32}", "never changed" if r is None else f"{r:+.2f}")
    print("\nMessages that follow cornering:")
    new = []
    for n, (bit, r) in sorted(result["best"].items(), key=lambda item: -abs(item[1][1])):
        if abs(r) <= result["limit"]:
            continue
        print(f"  {n:02X} from bit {bit:<3} {r:+.2f}  {KNOWN.get(n, 'UNKNOWN')}")
        if n not in KNOWN:
            new.append(n)
    rest = [(abs(r), n) for n, (_, r) in result["best"].items() if n not in KNOWN]
    if rest and not new:
        r, n = max(rest)
        print(f"  Nothing unknown. The closest was {n:02X} with {r:.2f}.")


def main():
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    path = pathlib.Path(sys.argv[1])
    if path.is_dir():
        raw = (path / "messages.bin").read_bytes()
    else:
        with zipfile.ZipFile(path) as z:
            raw = z.read("messages.bin")
    report(analyse(messages(raw)))


if __name__ == "__main__":
    main()
