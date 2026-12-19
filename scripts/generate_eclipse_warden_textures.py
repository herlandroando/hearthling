"""
Generates high-detail 1024x1024 sculpted textures for the Eclipse Warden mini-boss,
plus Amethyst Crystal spires, Exploded Amethyst Shards, and Cracked Rift Stone blocks:
  - src/main/resources/assets/hearthling/textures/entity/eclipse_warden.png
  - src/main/resources/assets/hearthling/textures/entity/eclipse_warden_glow.png
  - src/main/resources/assets/hearthling/textures/entity/amethyst_crystal.png
  - src/main/resources/assets/hearthling/textures/entity/amethyst_crystal_glow.png
  - src/main/resources/assets/hearthling/textures/entity/exploded_amethyst_shard.png
  - src/main/resources/assets/hearthling/textures/block/cracked_rift_stone_0..3.png
"""
from __future__ import annotations

import math
import random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
TEX_ROOT = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures"
ENTITY_DIR = TEX_ROOT / "entity"
BLOCK_DIR = TEX_ROOT / "block"

# Palette matching Eclipse Warden concept art
OBS_DEEP = (14, 12, 22, 255)
OBS_DARK = (24, 20, 35, 255)
OBS_MID = (42, 36, 58, 255)
OBS_LIGHT = (64, 56, 86, 255)
OBS_HI = (94, 84, 122, 255)

COPPER_SHADOW = (78, 48, 36, 255)
COPPER_DARK = (116, 74, 52, 255)
COPPER_MID = (164, 108, 72, 255)
COPPER_HI = (214, 152, 102, 255)

VIOLET_AURA = (96, 36, 156, 255)
VIOLET_MID = (162, 74, 232, 255)
VIOLET_BRIGHT = (212, 132, 255, 255)
VIOLET_CORE = (250, 232, 255, 255)

STEEL_DARK = (72, 70, 88, 255)
STEEL_MID = (128, 124, 150, 255)
STEEL_BRIGHT = (196, 192, 218, 255)

WOOD_DARK = (54, 34, 38, 255)
WOOD_MID = (86, 54, 58, 255)
WOOD_LIGHT = (116, 74, 78, 255)


def make_beveled_plate(w: int, h: int, base: tuple, hi: tuple, shadow: tuple, seed: int, cracks: int = 4) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h), base)
    px = img.load()
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            n = rng.randint(-5, 5)
            # Subtle vertical metallic/stone shading
            shade = int((0.5 - ty) * 14) + n
            r = max(0, min(255, base[0] + shade))
            g = max(0, min(255, base[1] + shade))
            b = max(0, min(255, base[2] + shade))
            px[x, y] = (r, g, b, 255)

    d = ImageDraw.Draw(img)
    border = max(4, w // 28)
    # Top & left highlights, bottom & right shadows
    d.rectangle([0, 0, w - 1, border], fill=hi)
    d.rectangle([0, 0, border, h - 1], fill=hi)
    d.rectangle([0, h - 1 - border, w - 1, h - 1], fill=shadow)
    d.rectangle([w - 1 - border, 0, w - 1, h - 1], fill=shadow)
    # Crisp dark inner outline
    d.rectangle([0, 0, w - 1, h - 1], outline=OBS_DEEP, width=max(2, border // 2))

    # Subtle stone cracks / grain
    for _ in range(cracks):
        cx = rng.randint(w // 6, (5 * w) // 6)
        cy = rng.randint(h // 6, (5 * h) // 6)
        pts = [(cx, cy)]
        for _ in range(3):
            cx += rng.randint(-w // 8, w // 8)
            cy += rng.randint(-h // 8, h // 8)
            pts.append((cx, cy))
        d.line([(p[0] + 2, p[1] + 2) for p in pts], fill=hi, width=2)
        d.line(pts, fill=OBS_DEEP, width=max(2, w // 64))
    return img


def draw_copper_frame(d: ImageDraw.ImageDraw, x0: int, y0: int, x1: int, y1: int, thickness: int) -> None:
    d.rectangle([x0, y0, x1, y1], outline=OBS_DEEP, width=thickness + 4)
    d.rectangle([x0 + 2, y0 + 2, x1 - 2, y1 - 2], outline=COPPER_MID, width=thickness)
    d.line([(x0 + 2, y0 + 2), (x1 - 2, y0 + 2)], fill=COPPER_HI, width=max(2, thickness // 3))
    d.line([(x0 + 2, y0 + 2), (x0 + 2, y1 - 2)], fill=COPPER_HI, width=max(2, thickness // 3))
    d.line([(x0 + 2, y1 - 2), (x1 - 2, y1 - 2)], fill=COPPER_SHADOW, width=max(2, thickness // 3))


def draw_glow_bolt(d_base: ImageDraw.ImageDraw, d_glow: ImageDraw.ImageDraw, pts: list[tuple[int, int]], w_outer: int, w_core: int) -> None:
    for d in (d_base, d_glow):
        d.line(pts, fill=VIOLET_AURA, width=w_outer + 6)
        d.line(pts, fill=VIOLET_MID, width=w_outer)
        d.line(pts, fill=VIOLET_CORE, width=w_core)


def build_helm_front(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=11, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Top copper crown band & vertical nose bridge
    d.rectangle([0, 0, s - 1, 44], fill=COPPER_MID)
    d.rectangle([0, 0, s - 1, 10], fill=COPPER_HI)
    d.rectangle([0, 38, s - 1, 46], fill=COPPER_SHADOW)
    d.rectangle([0, 0, s - 1, 46], outline=OBS_DEEP, width=3)

    # Dark recessed face cavity (T-visor silhouette from concept art)
    visor_poly = [
        (38, 70), (s - 38, 70),
        (s - 38, 136), (s // 2 + 26, 152),
        (s // 2 + 22, s - 14), (s // 2 - 22, s - 14),
        (s // 2 - 26, 152), (38, 136)
    ]
    d.polygon(visor_poly, fill=(8, 6, 14, 255), outline=COPPER_MID)
    # Thick copper brow & cheek trim around visor
    d.polygon([(30, 56), (s - 30, 56), (s - 30, 74), (s // 2 + 18, 74), (s // 2, 94), (s // 2 - 18, 74), (30, 74)],
              fill=COPPER_MID, outline=OBS_DEEP)
    d.line([(34, 58), (s - 34, 58)], fill=COPPER_HI, width=4)
    # Left & right copper cheek guards framing lower visor
    d.polygon([(26, 132), (s // 2 - 26, 148), (s // 2 - 24, s - 10), (26, s - 10)], fill=COPPER_DARK, outline=OBS_DEEP)
    d.polygon([(s - 26, 132), (s // 2 + 26, 148), (s // 2 + 24, s - 10), (s - 26, s - 10)], fill=COPPER_DARK, outline=OBS_DEEP)
    d.rectangle([32, 142, s // 2 - 34, s - 24], fill=OBS_DARK, outline=COPPER_MID, width=4)
    d.rectangle([s // 2 + 34, 142, s - 32, s - 24], fill=OBS_DARK, outline=COPPER_MID, width=4)

    # Fierce slanted glowing violet eyes inside dark visor
    left_eye = [(54, 96), (104, 110), (98, 128), (58, 118)]
    right_eye = [(s - 54, 96), (s - 104, 110), (s - 98, 128), (s - 58, 118)]
    for dr in (d, dg):
        dr.polygon(left_eye, fill=VIOLET_BRIGHT)
        dr.polygon([(62, 102), (96, 112), (92, 122), (64, 114)], fill=VIOLET_CORE)
        dr.polygon(right_eye, fill=VIOLET_BRIGHT)
        dr.polygon([(s - 62, 102), (s - 96, 112), (s - 92, 122), (s - 64, 114)], fill=VIOLET_CORE)

    return base, glow


def build_helm_side(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=12, cracks=5)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 0, s - 1, 44], fill=COPPER_MID, outline=OBS_DEEP, width=3)
    d.rectangle([0, 0, s - 1, 10], fill=COPPER_HI)
    d.rectangle([0, s - 28, s - 1, s - 1], fill=COPPER_DARK, outline=OBS_DEEP, width=3)
    # Recessed ear vent detail
    d.rectangle([66, 94, s - 66, 174], fill=OBS_DARK, outline=COPPER_MID, width=6)
    d.line([(86, 116), (s - 86, 116)], fill=OBS_HI, width=4)
    d.line([(86, 150), (s - 86, 150)], fill=OBS_HI, width=4)
    return base, glow


def build_chest_front(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_DARK, OBS_LIGHT, OBS_DEEP, seed=13, cracks=4)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Copper neck collar + V-shaped chestplate trim
    d.polygon([(0, 0), (s - 1, 0), (s - 1, 34), (s // 2, 66), (0, 34)], fill=COPPER_MID, outline=OBS_DEEP)
    d.line([(4, 6), (s - 5, 6)], fill=COPPER_HI, width=5)

    # Segmented dark chest armor plates
    d.rectangle([16, 62, s // 2 - 12, 168], fill=OBS_MID, outline=OBS_DEEP, width=4)
    d.rectangle([s // 2 + 12, 62, s - 16, 168], fill=OBS_MID, outline=OBS_DEEP, width=4)
    # Lower abdominal ribs
    for ry in (176, 206):
        d.rectangle([38, ry, s - 38, ry + 22], fill=OBS_MID, outline=COPPER_DARK, width=3)

    # Radiating purple lightning-crack energy veins from center core!
    cx, cy = s // 2, 114
    veins = [
        [(cx, cy), (cx - 42, 92), (cx - 78, 102), (cx - 104, 80)],
        [(cx, cy), (cx + 42, 92), (cx + 78, 102), (cx + 104, 80)],
        [(cx, cy), (cx - 34, 140), (cx - 68, 156)],
        [(cx, cy), (cx + 34, 140), (cx + 68, 156)],
        [(cx, cy), (cx, 168), (cx - 16, 198)],
        [(cx, cy), (cx, 168), (cx + 16, 198)],
    ]
    for pts in veins:
        draw_glow_bolt(d, dg, pts, w_outer=8, w_core=3)

    # Glowing Square-Diamond Amethyst Chest Core
    for dr in (d, dg):
        dr.polygon([(cx, cy - 36), (cx + 36, cy), (cx, cy + 36), (cx - 36, cy)], fill=VIOLET_AURA)
        dr.rectangle([cx - 22, cy - 22, cx + 22, cy + 22], fill=VIOLET_MID, outline=VIOLET_BRIGHT, width=3)
        dr.rectangle([cx - 12, cy - 12, cx + 12, cy + 12], fill=VIOLET_CORE)

    return base, glow


def build_chest_back(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_DARK, OBS_MID, OBS_DEEP, seed=14, cracks=5)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    d.rectangle([s // 2 - 18, 10, s // 2 + 18, s - 10], fill=COPPER_DARK, outline=OBS_DEEP, width=3)
    draw_glow_bolt(d, dg, [(s // 2, 34), (s // 2, 110), (s // 2, 198)], w_outer=6, w_core=2)
    return base, glow


def build_pauldron(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=15, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    draw_copper_frame(d, 8, 8, s - 9, s - 9, 18)
    d.rectangle([32, 32, s - 33, s - 33], fill=OBS_DARK, outline=OBS_DEEP, width=4)

    # Stepped geometric purple runes matching concept art shoulder plates
    rune_paths = [
        [(56, 62), (118, 62), (118, 104), (84, 104), (84, 152)],
        [(s - 56, 62), (s - 100, 62), (s - 100, 134), (s - 62, 134)],
        [(62, 188), (132, 188), (132, 148), (178, 148), (178, 194)],
    ]
    for pts in rune_paths:
        draw_glow_bolt(d, dg, pts, w_outer=10, w_core=4)
    return base, glow


def build_belt_front(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_DARK, OBS_MID, OBS_DEEP, seed=16, cracks=2)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    # Horizontal leather/obsidian strap with copper borders & big square copper buckle
    d.rectangle([0, 48, s - 1, s - 48], fill=(38, 28, 42, 255), outline=COPPER_DARK, width=10)
    d.rectangle([s // 2 - 52, 26, s // 2 + 52, s - 26], fill=COPPER_MID, outline=OBS_DEEP, width=6)
    d.rectangle([s // 2 - 30, 52, s // 2 + 30, s - 52], fill=OBS_DEEP, outline=COPPER_HI, width=4)
    return base, glow


def build_tasset(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=17, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    draw_copper_frame(d, 10, 10, s - 11, s - 11, 16)
    d.rectangle([34, 34, s - 35, s - 35], fill=OBS_DARK, outline=OBS_DEEP, width=4)
    draw_glow_bolt(d, dg, [(s // 2, 74), (s // 2, 142), (s // 2 + 26, 174)], w_outer=8, w_core=3)
    return base, glow


def build_gauntlet(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=18, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    d.rectangle([0, 12, s - 1, 52], fill=COPPER_MID, outline=OBS_DEEP, width=4)
    d.rectangle([0, s - 52, s - 1, s - 12], fill=COPPER_MID, outline=OBS_DEEP, width=4)
    d.line([(6, 18), (s - 7, 18)], fill=COPPER_HI, width=4)
    draw_glow_bolt(d, dg, [(s // 2 - 24, 82), (s // 2 + 12, 124), (s // 2 - 12, 168)], w_outer=8, w_core=3)
    return base, glow


def build_greave_shin(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=19, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Copper knee trim top + ankle cuff bottom
    d.rectangle([18, 6, s - 18, 68], fill=COPPER_MID, outline=OBS_DEEP, width=5)
    d.rectangle([38, 22, s - 38, 52], fill=OBS_DARK, outline=COPPER_HI, width=3)
    d.rectangle([0, s - 46, s - 1, s - 6], fill=COPPER_MID, outline=OBS_DEEP, width=4)
    # Glowing shin rune V-crack
    draw_glow_bolt(d, dg, [(s // 2 - 44, 102), (s // 2, 166), (s // 2 + 44, 102)], w_outer=10, w_core=4)
    draw_glow_bolt(d, dg, [(s // 2, 166), (s // 2, 200)], w_outer=8, w_core=3)
    return base, glow


def build_sabaton(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_DARK, OBS_MID, OBS_DEEP, seed=20, cracks=2)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 0, s - 1, 56], fill=COPPER_MID, outline=OBS_DEEP, width=4)
    d.line([(6, 8), (s - 7, 8)], fill=COPPER_HI, width=4)
    d.rectangle([0, s - 48, s - 1, s - 1], fill=OBS_DEEP, outline=COPPER_SHADOW, width=4)
    return base, glow


def build_crescent_seg(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_HI, OBS_DARK, seed=21, cracks=4)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Glowing cracked obsidian fissures across the floating crescent segments
    draw_glow_bolt(d, dg, [(16, 126), (92, 98), (154, 146), (236, 114)], w_outer=14, w_core=6)
    draw_glow_bolt(d, dg, [(92, 98), (112, 32)], w_outer=9, w_core=4)
    draw_glow_bolt(d, dg, [(154, 146), (178, 224)], w_outer=9, w_core=4)
    return base, glow


def build_cape_tattered(s: int = 252) -> tuple[Image.Image, Image.Image]:
    rng = random.Random(22)
    base = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    px = base.load()
    # Weave gradient + jagged tattered alpha cutout along the bottom 30%
    notch_depths = [int(0.70 * s + rng.randint(-12, 54)) for _ in range(14)]
    for y in range(s):
        t = y / max(1, s - 1)
        for x in range(s):
            seg = min(len(notch_depths) - 1, (x * len(notch_depths)) // s)
            # Jagged triangle tooth profile
            local_u = ((x * len(notch_depths)) / s) - seg
            tooth_y = notch_depths[seg] + int(abs(local_u - 0.5) * 32)
            if y > tooth_y:
                continue
            r = int(18 + t * 14 + rng.randint(-3, 3))
            g = int(14 + t * 10 + rng.randint(-3, 3))
            b = int(30 + t * 22 + rng.randint(-3, 3))
            if abs(y - tooth_y) < 5:
                r, g, b = r + 14, g + 10, b + 20
            px[x, y] = (max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, b)), 255)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    return base, glow


def build_halberd_blade(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, STEEL_DARK, STEEL_BRIGHT, OBS_DARK, seed=23, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Sharp bright steel cutting bevel along outer edge
    d.rectangle([0, 0, 34, s - 1], fill=STEEL_MID)
    d.rectangle([0, 0, 14, s - 1], fill=STEEL_BRIGHT)
    # Dark obsidian rune core + square amethyst gem + glowing purple circuit lines
    d.rectangle([52, 24, s - 22, s - 24], fill=OBS_DARK, outline=OBS_DEEP, width=4)
    draw_glow_bolt(d, dg, [(78, 52), (146, 52), (146, 126), (192, 126)], w_outer=10, w_core=4)
    draw_glow_bolt(d, dg, [(78, 198), (156, 198), (156, 148)], w_outer=10, w_core=4)
    for dr in (d, dg):
        dr.rectangle([108, 108, 144, 144], fill=VIOLET_BRIGHT, outline=VIOLET_AURA, width=4)
        dr.rectangle([118, 118, 134, 134], fill=VIOLET_CORE)
    return base, glow


def build_halberd_shaft(w: int = 124, h: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(w, h, WOOD_MID, WOOD_LIGHT, WOOD_DARK, seed=24, cracks=6)
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 26, w - 1, 50], fill=COPPER_MID, outline=OBS_DEEP, width=2)
    d.rectangle([0, h - 50, w - 1, h - 26], fill=COPPER_MID, outline=OBS_DEEP, width=2)
    return base, glow


def build_amethyst_spike(w: int = 124, h: int = 252) -> tuple[Image.Image, Image.Image]:
    base = Image.new("RGBA", (w, h), VIOLET_AURA)
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    for dr in (d, dg):
        dr.polygon([(w // 2, 4), (w - 8, h // 2), (w // 2, h - 4), (8, h // 2)], fill=VIOLET_MID)
        dr.polygon([(w // 2, 24), (w - 24, h // 2), (w // 2, h - 24), (24, h // 2)], fill=VIOLET_BRIGHT)
        dr.line([(w // 2, 16), (w // 2, h - 16)], fill=VIOLET_CORE, width=6)
    return base, glow


def generate_eclipse_warden_atlas() -> None:
    atlas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    glow = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))

    tiles = [
        (2, 2, *build_helm_front(252)),
        (258, 2, *build_helm_side(252)),
        (514, 2, *build_chest_front(252)),
        (770, 2, *build_chest_back(252)),

        (2, 258, *build_pauldron(252)),
        (258, 258, *build_belt_front(252)),
        (514, 258, *build_tasset(252)),
        (770, 258, *build_gauntlet(252)),

        (2, 514, *build_greave_shin(252)),
        (258, 514, *build_sabaton(252)),
        (514, 514, make_beveled_plate(252, 252, OBS_MID, OBS_LIGHT, OBS_DARK, seed=25, cracks=5), Image.new("RGBA", (252, 252), (0, 0, 0, 0))),
        (770, 514, make_beveled_plate(252, 252, COPPER_MID, COPPER_HI, COPPER_SHADOW, seed=26, cracks=2), Image.new("RGBA", (252, 252), (0, 0, 0, 0))),

        (2, 770, *build_crescent_seg(252)),
        (258, 770, *build_cape_tattered(252)),
        (514, 770, *build_halberd_blade(252)),
        (770, 770, *build_halberd_shaft(124, 252)),
        (898, 770, *build_amethyst_spike(124, 252)),
    ]

    for x, y, b_tile, g_tile in tiles:
        atlas.paste(b_tile, (x, y))
        glow.paste(g_tile, (x, y))

    atlas.save(ENTITY_DIR / "eclipse_warden.png")
    glow.save(ENTITY_DIR / "eclipse_warden_glow.png")


def generate_amethyst_crystal_and_shard() -> None:
    # 256x256 faceted crystal texture + glow
    s = 256
    base = Image.new("RGBA", (s, s), (68, 24, 114, 255))
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    px = base.load()
    pxg = glow.load()
    for y in range(s):
        t = 1.0 - (y / (s - 1))  # brighter toward crystal tip (top)
        for x in range(s):
            edge = min(x, s - 1 - x) / (s * 0.5)
            facet = 1.0 - abs((x / (s - 1)) - 0.5) * 0.6
            r = int(min(255, 86 + t * 140 * facet + (1.0 - edge) * 30))
            g = int(min(255, 28 + t * 130 * facet))
            b = int(min(255, 148 + t * 107))
            px[x, y] = (r, g, b, 255)
            if t > 0.35 or edge < 0.14:
                gr = int(min(255, 110 + t * 145))
                gg = int(min(255, 40 + t * 155))
                gb = int(min(255, 180 + t * 75))
                pxg[x, y] = (gr, gg, gb, 255)

    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Crisp facet highlight & energy seam lines
    draw_glow_bolt(d, dg, [(128, 12), (96, 112), (144, 188), (118, 244)], w_outer=8, w_core=3)
    d.line([(28, 18), (28, 238)], fill=VIOLET_CORE, width=4)
    dg.line([(28, 18), (28, 238)], fill=VIOLET_BRIGHT, width=4)

    base.save(ENTITY_DIR / "amethyst_crystal.png")
    glow.save(ENTITY_DIR / "amethyst_crystal_glow.png")

    # 128x128 exploded shard projectile texture
    shard = base.resize((128, 128), Image.Resampling.BILINEAR)
    ds = ImageDraw.Draw(shard)
    ds.rectangle([0, 0, 127, 127], outline=VIOLET_CORE, width=3)
    shard.save(ENTITY_DIR / "exploded_amethyst_shard.png")


def generate_cracked_rift_stone() -> None:
    rng = random.Random(909)
    base_stone = Image.new("RGBA", (16, 16), (34, 30, 44, 255))
    px = base_stone.load()
    for y in range(16):
        for x in range(16):
            v = rng.randint(-8, 10)
            px[x, y] = (max(0, 36 + v), max(0, 32 + v), max(0, 48 + v), 255)

    crack_paths = [
        [(2, 1), (5, 4), (7, 7), (10, 9), (14, 13)],
        [(7, 7), (5, 11), (3, 14)],
        [(10, 9), (12, 5), (14, 2)],
        [(1, 8), (4, 8), (7, 7)],
    ]

    for stage in range(4):
        img = base_stone.copy()
        d = ImageDraw.Draw(img)
        # Progressive fissure glow intensity across stages 0..3
        aura_col = [
            (72, 28, 116, 255),
            (116, 44, 178, 255),
            (172, 74, 236, 255),
            (226, 132, 255, 255),
        ][stage]
        core_col = [
            (112, 46, 168, 255),
            (178, 86, 240, 255),
            (230, 166, 255, 255),
            (254, 238, 255, 255),
        ][stage]
        active_paths = crack_paths[: stage + 1]
        for pts in active_paths:
            if stage >= 2:
                d.line(pts, fill=aura_col, width=2)
            d.line(pts, fill=core_col, width=1)
        if stage == 3:
            # Bright core hot-spots right before detonation/close
            for hx, hy in [(7, 7), (10, 9), (5, 4)]:
                d.point((hx, hy), fill=(255, 250, 255, 255))
        img.save(BLOCK_DIR / f"cracked_rift_stone_{stage}.png")


def main() -> None:
    ENTITY_DIR.mkdir(parents=True, exist_ok=True)
    BLOCK_DIR.mkdir(parents=True, exist_ok=True)
    generate_eclipse_warden_atlas()
    generate_amethyst_crystal_and_shard()
    generate_cracked_rift_stone()
    print("Generated Eclipse Warden 1024x1024 atlas, Amethyst Crystal, Shard & Cracked Rift Stone textures.")


if __name__ == "__main__":
    main()
