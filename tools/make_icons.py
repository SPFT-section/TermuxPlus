#!/usr/bin/env python3
"""Generate TermuxPlus launcher icons without any external image library."""
import math
import os
import struct
import zlib

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
RES = os.path.join(ROOT, "app", "src", "main", "res")

BG = (13, 71, 161)
FG = (255, 255, 255)

SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def blend(dst, src, alpha):
    return tuple(int(dst[i] * (1 - alpha) + src[i] * alpha) for i in range(3))


def seg_dist(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    length2 = dx * dx + dy * dy
    if length2 == 0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / length2))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def inside_round_rect(x, y, radius, size):
    # x/y in [0,1]
    r = radius
    cx = min(max(x, r), 1 - r)
    cy = min(max(y, r), 1 - r)
    return math.hypot(x - cx, y - cy) <= r


def render(size, round_icon):
    ss = 4
    out = bytearray(size * size * 4)
    segs = [
        (0.30, 0.30, 0.48, 0.50),
        (0.48, 0.50, 0.30, 0.70),
        (0.62, 0.40, 0.80, 0.40),
        (0.71, 0.31, 0.71, 0.49),
        (0.32, 0.79, 0.50, 0.79),
    ]
    thickness = 0.028
    for y in range(size):
        for x in range(size):
            r = g = b = a = 0.0
            for sy in range(ss):
                for sx in range(ss):
                    nx = (x + (sx + 0.5) / ss) / size
                    ny = (y + (sy + 0.5) / ss) / size
                    if round_icon:
                        inside = (nx - 0.5) ** 2 + (ny - 0.5) ** 2 <= 0.5 ** 2
                    else:
                        inside = inside_round_rect(nx, ny, 0.22, size)
                    if not inside:
                        continue
                    color = BG
                    d = min(seg_dist(nx, ny, *s) for s in segs)
                    if d <= thickness:
                        color = FG
                    r += color[0]
                    g += color[1]
                    b += color[2]
                    a += 255
            n = ss * ss
            if a > 0:
                # premultiplied average over covered subsamples only
                covered = a / 255.0
                r /= covered
                g /= covered
                b /= covered
            i = (y * size + x) * 4
            out[i] = int(r)
            out[i + 1] = int(g)
            out[i + 2] = int(b)
            out[i + 3] = int(a / n)
    return out


def write_png(path, size, rgba):
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        raw.extend(rgba[y * size * 4:(y + 1) * size * 4])

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)))
        f.write(chunk(b"IDAT", zlib.compress(bytes(raw), 9)))
        f.write(chunk(b"IEND", b""))


def main():
    for folder, size in SIZES.items():
        target = os.path.join(RES, folder)
        os.makedirs(target, exist_ok=True)
        write_png(os.path.join(target, "ic_launcher.png"), size, render(size, False))
        write_png(os.path.join(target, "ic_launcher_round.png"), size, render(size, True))
        print("wrote", folder)


if __name__ == "__main__":
    main()
