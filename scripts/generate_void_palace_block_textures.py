"""
Deterministic 16x16 pixel-art texture generator for Void Palace decorative blocks:
- rift_vein_stone.png: fractured obsidian/deepslate with glowing violet-magenta veins
- void_rune_pillar_side.png: carved dark obsidian/deepslate pillar with glowing amethyst runes
- void_rune_pillar_top.png: carved obsidian/deepslate cap with inlaid amethyst rune ring
"""
from __future__ import annotations

import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures" / "block"

OBS_DARK = (16, 12, 24, 255)
OBS_MID = (26, 20, 38, 255)
OBS_LIGHT = (40, 32, 56, 255)
DEEPSLATE_RIM = (56, 52, 70, 255)

VEIN_DEEP = (118, 36, 196, 255)
VEIN_MID = (176, 78, 248, 255)
VEIN_BRIGHT = (232, 168, 255, 255)
VEIN_CORE = (252, 232, 255, 255)


def clamp_byte(v: int) -> int:
    return max(0, min(255, v))


def jitter(c: tuple[int, int, int, int], rng: random.Random, amt: int = 5) -> tuple[int, int, int, int]:
    return (
        clamp_byte(c[0] + rng.randint(-amt, amt)),
        clamp_byte(c[1] + rng.randint(-amt, amt)),
        clamp_byte(c[2] + rng.randint(-amt, amt)),
        c[3],
    )


def build_rift_vein_stone() -> Image.Image:
    rng = random.Random(4901)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            base = rng.choice([OBS_DARK, OBS_MID, OBS_MID, OBS_LIGHT])
            px[x, y] = jitter(base, rng, 4)

    # Branching glowing purple crack paths (tile-friendly)
    veins = [
        (0, 7), (1, 7), (2, 6), (3, 6), (4, 5), (5, 5), (6, 6), (7, 7),
        (8, 7), (9, 8), (10, 8), (11, 9), (12, 8), (13, 7), (14, 7), (15, 7),
        (6, 5), (6, 4), (7, 3), (7, 2), (8, 1), (8, 0),
        (9, 9), (9, 10), (8, 11), (8, 12), (7, 13), (7, 14), (7, 15),
        (3, 7), (3, 8), (2, 9), (2, 10),
        (11, 7), (12, 6), (13, 5),
    ]
    core_pts = {(4, 5), (7, 7), (8, 7), (9, 8), (7, 3), (8, 11), (12, 8)}

    for vx, vy in veins:
        for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)]:
            nx, ny = (vx + dx) % 16, (vy + dy) % 16
            if (nx, ny) not in veins:
                px[nx, ny] = VEIN_DEEP
    for vx, vy in veins:
        px[vx, vy] = VEIN_CORE if (vx, vy) in core_pts else VEIN_BRIGHT
    return img


def build_void_rune_pillar_side() -> Image.Image:
    rng = random.Random(4902)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            if y in (0, 1, 14, 15):
                c = DEEPSLATE_RIM if (y in (1, 14) and x % 2 == 0) else OBS_LIGHT
            elif x in (0, 15):
                c = OBS_DARK
            elif x in (1, 14):
                c = OBS_LIGHT
            else:
                c = OBS_DARK if (x % 3 == 0) else OBS_MID
            px[x, y] = jitter(c, rng, 3)

    # Central glowing amethyst rune sigils (vertical ancient glyph motif)
    rune_glow = [
        (7, 3), (8, 3),
        (6, 4), (9, 4),
        (7, 5), (8, 5),
        (5, 6), (10, 6),
        (7, 7), (8, 7),
        (7, 8), (8, 8),
        (5, 9), (10, 9),
        (6, 10), (9, 10),
        (7, 11), (8, 11),
        (7, 12), (8, 12),
    ]
    rune_halo = [
        (6, 3), (9, 3), (7, 4), (8, 4), (6, 5), (9, 5),
        (6, 7), (9, 7), (6, 8), (9, 8), (7, 10), (8, 10),
        (6, 12), (9, 12),
    ]
    for rx, ry in rune_halo:
        px[rx, ry] = VEIN_DEEP
    for rx, ry in rune_glow:
        px[rx, ry] = VEIN_CORE if ry in (7, 8) else VEIN_BRIGHT
    return img


def build_void_rune_pillar_top() -> Image.Image:
    rng = random.Random(4903)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            border = x in (0, 15) or y in (0, 15)
            inner_rim = x in (2, 13) or y in (2, 13)
            if border:
                c = DEEPSLATE_RIM
            elif inner_rim:
                c = OBS_LIGHT
            else:
                c = OBS_MID if (x + y) % 2 == 0 else OBS_DARK
            px[x, y] = jitter(c, rng, 3)

    # Inlaid glowing square rune ring + center core
    for i in range(5, 11):
        px[i, 5] = VEIN_MID
        px[i, 10] = VEIN_MID
        px[5, i] = VEIN_MID
        px[10, i] = VEIN_MID
    for cx in (7, 8):
        for cy in (7, 8):
            px[cx, cy] = VEIN_CORE
    return img


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    build_rift_vein_stone().save(OUT_DIR / "rift_vein_stone.png")
    build_void_rune_pillar_side().save(OUT_DIR / "void_rune_pillar_side.png")
    build_void_rune_pillar_top().save(OUT_DIR / "void_rune_pillar_top.png")
    print(f"Generated 3 Void Palace block textures in {OUT_DIR}")


if __name__ == "__main__":
    main()
