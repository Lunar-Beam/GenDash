"""A made-up drive with a hidden height reading. The cornering test must find it, and nothing else."""
import math
from pathlib import Path
import random
import struct
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'scripts'))
import cornering


def recording(height):
    noise, out, lean = random.Random(7), b'', 0.0
    for step in range(1200):
        t = step / 10
        side = 0.3 * math.sin(t / 3) * (math.sin(t / 11) > 0)
        lean += (side - lean) * 0.4
        wheels = [round((50 + side * k) / 0.03125) for k in (-2, 2, -2, 2)]
        body = round(120 + lean * 40 + noise.gauss(0, 2)) if height else round(120 + noise.gauss(0, 6))
        sent = {
            0x30: round((side * 9.80665 + 10.23) / 0.01),
            0x6E: sum(w << 16 * i for i, w in enumerate(wheels)),
            0x45: body << 20 | noise.getrandbits(8),
        }
        bundle = bytearray(264)
        bundle[0], bundle[7], bundle[8], bundle[9] = 0xFF, 1, 0xC7, len(sent)
        at = 11
        for number, data in sent.items():
            bundle[at:at + 10] = bytes((number, 8)) + data.to_bytes(8, 'little')
            at += 10
        for b in bundle[:263]:
            bundle[263] ^= b
        # Bundles arrive split.
        out += struct.pack('>IH', step * 100, 100) + bundle[:100] + struct.pack('>IH', step * 100, 164) + bundle[100:]
    return out


for height in (True, False):
    result = cornering.analyse(cornering.messages(recording(height)))
    bit, r = result['best'][0x45]
    assert (abs(r) > result['limit']) == height, (height, r, result['limit'])
    assert result['checks']['rear wheels, right minus left'] > 0.9
print('PASS: the cornering test finds a hidden height reading and ignores noise.')
