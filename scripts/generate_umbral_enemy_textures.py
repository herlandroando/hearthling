"""
Deterministic pixel-art texture generator for Milestone 2 Umbral Enemies & Eclipse Sigil:
1. umbral_wisp.png + umbral_wisp_glow.png (128x128 detailed stepped-voxel atlas)
2. hollow_husk.png + hollow_husk_glow.png (64x64, Corrupted Earthling)
3. eclipse_warden.png + eclipse_warden_glow.png (128x128)
4. item/eclipse_sigil.png (32x32)
"""
from __future__ import annotations

import random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX_ROOT = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures"

OBSIDIAN_DARK = (18, 16, 26, 255)
OBSIDIAN_MID = (34, 30, 48, 255)
OBSIDIAN_LIGHT = (56, 49, 76, 255)
VIOLET_DIM = (104, 48, 164, 255)
VIOLET_BRIGHT = (184, 110, 255, 255)
VIOLET_CORE = (234, 198, 255, 255)

STONE_DARK = (54, 54, 60, 255)
STONE_MID = (78, 78, 84, 255)
STONE_LIGHT = (104, 104, 112, 255)
DEAD_MOSS_DARK = (56, 72, 40, 255)
DEAD_MOSS_MID = (82, 102, 54, 255)
OXIDIZED_COPPER_DARK = (74, 96, 82, 255)
OXIDIZED_COPPER_MID = (118, 92, 66, 255)
OXIDIZED_COPPER_TRIM = (158, 116, 76, 255)
BROWN_HAIR_DARK = (52, 42, 36, 255)
BROWN_HAIR_MID = (74, 60, 50, 255)


def fill_noisy_box_uv(img: Image.Image, u0: int, v0: int, w: int, h: int, d: int,
                      palette: list[tuple[int, int, int, int]], seed: int) -> None:
    rng = random.Random(seed)
    total_w = 2 * d + 2 * w
    total_h = d + h
    px = img.load()
    for y in range(v0, min(img.height, v0 + total_h)):
        for x in range(u0, min(img.width, u0 + total_w)):
            # Skip unused top corners outside standard Minecraft box UV net
            rel_x = x - u0
            rel_y = y - v0
            if rel_y < d and (rel_x < d or rel_x >= d + 2 * w):
                continue
            c = rng.choice(palette)
            # Subtle border shading
            if rel_x in (0, d, d + w - 1, d + w, total_w - 1) or rel_y in (0, d, total_h - 1):
                c = (max(0, c[0] - 10), max(0, c[1] - 10), max(0, c[2] - 8), 255)
            px[x, y] = c


def fill_beveled_box_uv(img: Image.Image, u0: int, v0: int, w: int, h: int, d: int,
                        fill_c: tuple[int, int, int, int],
                        hi_c: tuple[int, int, int, int],
                        edge_c: tuple[int, int, int, int],
                        shadow_c: tuple[int, int, int, int],
                        seed: int) -> None:
    """Paints a Minecraft box UV net with crisp per-face voxel bevel highlights & crevice shading."""
    rng = random.Random(seed)
    total_w = 2 * d + 2 * w
    total_h = d + h
    px = img.load()

    def paint_rect(rx: int, ry: int, rw: int, rh: int, base: tuple[int, int, int, int], top_bright: bool) -> None:
        for py in range(ry, min(img.height, ry + rh)):
            for px_i in range(rx, min(img.width, rx + rw)):
                c = base
                jitter = rng.randint(-4, 4)
                if py == ry and top_bright:
                    c = hi_c
                elif py == ry + rh - 1 or px_i == rx + rw - 1:
                    c = shadow_c
                elif px_i == rx:
                    c = edge_c
                else:
                    c = (
                        max(0, min(255, c[0] + jitter)),
                        max(0, min(255, c[1] + jitter)),
                        max(0, min(255, c[2] + jitter)),
                        c[3],
                    )
                px[px_i, py] = c

    # Top face (u0 + d, v0, w, d)
    paint_rect(u0 + d, v0, w, d, hi_c if w >= 3 else edge_c, True)
    # Bottom face (u0 + d + w, v0, w, d)
    paint_rect(u0 + d + w, v0, w, d, shadow_c, False)
    # Right (-X) face (u0, v0 + d, d, h)
    paint_rect(u0, v0 + d, d, h, fill_c, True)
    # Front (-Z) face (u0 + d, v0 + d, w, h)
    paint_rect(u0 + d, v0 + d, w, h, fill_c, True)
    # Left (+X) face (u0 + d + w, v0 + d, d, h)
    paint_rect(u0 + d + w, v0 + d, d, h, fill_c, True)
    # Back (+Z) face (u0 + 2*d + w, v0 + d, w, h)
    paint_rect(u0 + 2 * d + w, v0 + d, w, h, shadow_c, False)


def fill_gradient_box_uv(img: Image.Image, u0: int, v0: int, w: int, h: int, d: int,
                         top_c: tuple[int, int, int, int],
                         bot_c: tuple[int, int, int, int]) -> None:
    """Paints a vertical color/alpha gradient across the side/front/back faces of a Minecraft box UV."""
    total_w = 2 * d + 2 * w
    total_h = d + h
    px = img.load()
    for ry in range(total_h):
        t = 0.0 if ry < d else min(1.0, (ry - d) / max(1, h - 1))
        c = tuple(int(round(top_c[i] + (bot_c[i] - top_c[i]) * t)) for i in range(4))
        for rx in range(total_w):
            if ry < d and (rx < d or rx >= d + 2 * w):
                continue
            if u0 + rx < img.width and v0 + ry < img.height:
                px[u0 + rx, v0 + ry] = c


def generate_umbral_wisp() -> None:
    base = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    glow = Image.new("RGBA", (128, 128), (0, 0, 0, 0))

    obsidian_deep = (14, 12, 22, 255)
    obsidian_core = (26, 22, 38, 255)
    obsidian_mid = (38, 33, 54, 255)
    obsidian_edge = (54, 46, 76, 255)
    obsidian_hi = (78, 68, 108, 255)

    # 1. Recessed inner shadow face core (10x10x9 at 0,0)
    fill_beveled_box_uv(base, 0, 0, 10, 10, 9, obsidian_deep, obsidian_core, obsidian_core, (9, 8, 15, 255), 101)

    # 2. Stepped outer shell plates, bezels, crown, crest, ear-flanges, chin
    fill_beveled_box_uv(base, 40, 0, 10, 2, 10, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 102)   # bezel top/bot
    fill_beveled_box_uv(base, 40, 14, 2, 9, 10, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 103)  # cheek pillars
    fill_beveled_box_uv(base, 0, 22, 12, 8, 9, obsidian_core, obsidian_edge, obsidian_mid, obsidian_deep, 104)  # mid-band
    fill_beveled_box_uv(base, 66, 14, 9, 2, 9, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 105)   # crown tier 1
    fill_beveled_box_uv(base, 66, 26, 7, 2, 7, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 106)   # crown tier 2
    fill_beveled_box_uv(base, 82, 0, 4, 3, 4, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 107)    # crest 1
    fill_beveled_box_uv(base, 100, 0, 3, 3, 3, obsidian_edge, obsidian_hi, obsidian_mid, obsidian_core, 108)  # crest 2
    fill_beveled_box_uv(base, 114, 0, 2, 2, 2, obsidian_hi, (108, 90, 148, 255), obsidian_edge, obsidian_mid, 109)  # crest tip
    fill_beveled_box_uv(base, 96, 26, 2, 5, 5, obsidian_mid, obsidian_hi, obsidian_edge, obsidian_deep, 110)   # ear inner
    fill_beveled_box_uv(base, 112, 26, 1, 3, 3, obsidian_edge, obsidian_hi, obsidian_mid, obsidian_core, 111) # ear outer
    fill_beveled_box_uv(base, 0, 42, 8, 2, 8, obsidian_core, obsidian_edge, obsidian_mid, obsidian_deep, 112)   # chin 1
    fill_beveled_box_uv(base, 34, 42, 5, 2, 5, (32, 24, 48, 255), obsidian_edge, obsidian_mid, (22, 16, 36, 255), 113)  # chin 2

    # 3. Tapering wispy lower smoke tendrils (dark obsidian -> vibrant violet fade)
    fill_gradient_box_uv(base, 0, 56, 3, 3, 3, (34, 24, 52, 255), (76, 40, 124, 255))
    fill_gradient_box_uv(base, 14, 56, 2, 3, 2, (74, 38, 122, 255), (124, 62, 186, 255))
    fill_gradient_box_uv(base, 24, 56, 1, 3, 1, (118, 58, 178, 255), (168, 96, 232, 255))

    # Tendril glow fade in emissive texture
    fill_gradient_box_uv(glow, 14, 56, 2, 3, 2, (36, 14, 64, 255), (96, 42, 156, 255))
    fill_gradient_box_uv(glow, 24, 56, 1, 3, 1, (90, 38, 148, 255), (164, 88, 236, 255))

    # 4. Faceted orbiting obsidian cubes & tiny violet motes
    fill_beveled_box_uv(base, 32, 56, 3, 3, 3, obsidian_mid, (94, 80, 128, 255), obsidian_edge, obsidian_deep, 114)
    fill_beveled_box_uv(base, 46, 56, 2, 2, 2, obsidian_edge, (104, 86, 142, 255), obsidian_mid, obsidian_core, 115)
    fill_beveled_box_uv(base, 56, 56, 1, 1, 1, (116, 60, 176, 255), (176, 108, 242, 255), (96, 48, 152, 255), (74, 34, 118, 255), 116)

    # Diagonal violet energy crack & edge shimmer on orbiting cubes (glow layer)
    px_base = base.load()
    px_glow = glow.load()
    for gx, gy in [(36, 60), (37, 61), (35, 59), (41, 60), (49, 59)]:
        px_base[gx, gy] = VIOLET_DIM
        px_glow[gx, gy] = VIOLET_BRIGHT
    px_glow[57, 57] = VIOLET_BRIGHT
    px_glow[58, 57] = VIOLET_CORE

    # 5. Iconic Notched Glowing Amethyst Eyes on recessed face (front face at u: 9..18, v: 9..18)
    # Visible aperture inside bezel is u: 10..17, v: 10..17
    d_base = ImageDraw.Draw(base)
    d_glow = ImageDraw.Draw(glow)

    # Soft violet socket aura around eyes
    for sx, sy in [
        (10, 12), (11, 12), (10, 16), (11, 16), (12, 16), (13, 13), (13, 14), (13, 15),
        (16, 12), (17, 12), (15, 16), (16, 16), (17, 16), (14, 13), (14, 14), (14, 15),
    ]:
        px_base[sx, sy] = (46, 20, 74, 255)
        px_glow[sx, sy] = (96, 38, 158, 255)

    # Right eye (viewer's left: u=10..12, v=13..15) with inner-top notch at (12, 13)
    right_eye = {
        (10, 13): VIOLET_BRIGHT, (11, 13): (212, 152, 255, 255),
        (10, 14): (224, 174, 255, 255), (11, 14): (250, 232, 255, 255), (12, 14): VIOLET_CORE,
        (10, 15): VIOLET_DIM, (11, 15): VIOLET_BRIGHT, (12, 15): VIOLET_BRIGHT,
    }
    # Left eye (viewer's right: u=15..17, v=13..15) with inner-top notch at (15, 13)
    left_eye = {
        (16, 13): (212, 152, 255, 255), (17, 13): VIOLET_BRIGHT,
        (15, 14): VIOLET_CORE, (16, 14): (250, 232, 255, 255), (17, 14): (224, 174, 255, 255),
        (15, 15): VIOLET_BRIGHT, (16, 15): VIOLET_BRIGHT, (17, 15): VIOLET_DIM,
    }
    for pos, col in {**right_eye, **left_eye}.items():
        px_base[pos] = col
        px_glow[pos] = col

    # Subtle amethyst glint on the crest tip
    px_glow[116, 2] = (100, 46, 158, 255)
    px_glow[117, 3] = (84, 38, 136, 255)

    base.save(TEX_ROOT / "entity" / "umbral_wisp.png")
    glow.save(TEX_ROOT / "entity" / "umbral_wisp_glow.png")


def generate_hollow_husk() -> None:
    base = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    stone_pal = [STONE_DARK, STONE_MID, STONE_MID, STONE_LIGHT]
    moss_pal = [DEAD_MOSS_DARK, DEAD_MOSS_MID, DEAD_MOSS_MID]
    hair_pal = [BROWN_HAIR_DARK, BROWN_HAIR_MID, DEAD_MOSS_DARK]
    copper_pal = [OXIDIZED_COPPER_DARK, OXIDIZED_COPPER_MID, OXIDIZED_COPPER_TRIM]
    crystal_pal = [VIOLET_DIM, VIOLET_BRIGHT, VIOLET_CORE]

    fill_noisy_box_uv(base, 0, 0, 8, 8, 8, stone_pal, 201)       # head
    fill_noisy_box_uv(base, 32, 0, 3, 7, 3, hair_pal, 202)       # twin hair tails
    fill_noisy_box_uv(base, 46, 0, 2, 3, 2, moss_pal, 203)       # withered sprout
    fill_noisy_box_uv(base, 54, 0, 3, 4, 2, crystal_pal, 204)    # forehead crystal
    fill_noisy_box_uv(base, 0, 18, 6, 7, 4, moss_pal, 205)       # torso apron
    fill_noisy_box_uv(base, 20, 18, 8, 5, 6, moss_pal, 206)      # tattered skirt
    fill_noisy_box_uv(base, 0, 32, 3, 7, 3, stone_pal, 207)      # arm
    fill_noisy_box_uv(base, 14, 32, 3, 6, 3, stone_pal, 208)     # leg
    fill_noisy_box_uv(base, 28, 32, 1, 12, 1, [BROWN_HAIR_DARK, OBSIDIAN_MID], 209)  # staff
    fill_noisy_box_uv(base, 34, 32, 2, 2, 1, crystal_pal, 210)   # collar gem

    d_base = ImageDraw.Draw(base)
    d_glow = ImageDraw.Draw(glow)

    # Head front face (8..15, 8..15): bangs, cracks, dimmed right eye, flickering left eye, sad frown
    d_base.rectangle([8, 8, 15, 9], fill=BROWN_HAIR_DARK)
    d_base.point((9, 10), fill=BROWN_HAIR_MID)
    d_base.point((14, 10), fill=BROWN_HAIR_MID)
    # Cracks & frown
    d_base.line([(11, 9), (12, 11), (11, 12)], fill=OBSIDIAN_DARK)
    d_base.line([(10, 14), (13, 14)], fill=OBSIDIAN_DARK)
    # Right eye (hollow dim)
    d_base.rectangle([9, 11, 10, 12], fill=(42, 20, 56, 255))
    d_glow.rectangle([9, 11, 10, 12], fill=(80, 35, 110, 255))
    # Left eye (glowing amethyst + crack)
    d_base.rectangle([13, 11, 14, 12], fill=VIOLET_BRIGHT)
    d_glow.rectangle([13, 11, 14, 12], fill=VIOLET_CORE)
    d_glow.point((14, 13), fill=VIOLET_DIM)

    # Corruption veins on torso front (4..9, 22..28) & skirt front (26..33, 24..28)
    d_base.line([(5, 23), (7, 25), (8, 28)], fill=OBSIDIAN_DARK)
    d_base.line([(28, 24), (29, 27)], fill=OBSIDIAN_DARK)
    d_base.line([(31, 25), (32, 28)], fill=VIOLET_DIM)

    # Copper bracer lower half of arm (u=0..11, v=38..41) & boots (u=14..25, v=38..40)
    fill_noisy_box_uv(base, 0, 35, 3, 3, 3, copper_pal, 211)
    # Forehead crystal & collar gem glow
    fill_noisy_box_uv(glow, 54, 0, 3, 4, 2, [VIOLET_BRIGHT, VIOLET_CORE], 212)
    fill_noisy_box_uv(glow, 34, 32, 2, 2, 1, [VIOLET_BRIGHT, VIOLET_CORE], 213)
    d_glow.point((29, 36), fill=VIOLET_DIM)
    d_glow.point((29, 40), fill=VIOLET_DIM)

    base.save(TEX_ROOT / "entity" / "hollow_husk.png")
    glow.save(TEX_ROOT / "entity" / "hollow_husk_glow.png")


def generate_eclipse_warden() -> None:
    base = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    glow = Image.new("RGBA", (128, 128), (0, 0, 0, 0))

    armor_pal = [OBSIDIAN_DARK, OBSIDIAN_MID, OBSIDIAN_LIGHT]
    trim_pal = [OXIDIZED_COPPER_MID, OXIDIZED_COPPER_TRIM]
    cape_pal = [OBSIDIAN_DARK, (28, 22, 38, 255)]

    fill_noisy_box_uv(base, 0, 0, 8, 9, 8, armor_pal, 301)      # head
    fill_noisy_box_uv(base, 34, 0, 2, 4, 2, armor_pal, 302)     # horns
    fill_noisy_box_uv(base, 0, 20, 10, 12, 6, armor_pal, 303)   # torso
    fill_noisy_box_uv(base, 34, 20, 6, 6, 6, armor_pal, 304)    # pauldrons
    fill_noisy_box_uv(base, 0, 42, 4, 12, 4, armor_pal, 305)    # arm
    fill_noisy_box_uv(base, 18, 42, 4, 12, 4, armor_pal, 306)   # leg
    fill_noisy_box_uv(base, 36, 42, 10, 16, 1, cape_pal, 307)   # cape
    fill_noisy_box_uv(base, 60, 0, 4, 4, 2, armor_pal, 308)     # crescent ring seg
    fill_noisy_box_uv(base, 60, 10, 2, 26, 2, trim_pal, 309)    # halberd shaft
    fill_noisy_box_uv(base, 70, 10, 6, 10, 1, [STONE_MID, STONE_LIGHT], 310)  # halberd blade

    d_base = ImageDraw.Draw(base)
    d_glow = ImageDraw.Draw(glow)

    # Copper helmet rim & glowing eyes (front head face: 8..15, 8..16)
    d_base.rectangle([8, 8, 15, 9], fill=OXIDIZED_COPPER_TRIM)
    d_base.rectangle([9, 11, 14, 15], fill=(8, 7, 12, 255))
    for draw in (d_base, d_glow):
        draw.rectangle([10, 12, 10, 12], fill=VIOLET_CORE)
        draw.rectangle([13, 12, 13, 12], fill=VIOLET_CORE)

    # Torso front face (6..15, 26..37): copper trim + glowing square Eclipse Sigil core
    d_base.rectangle([6, 26, 15, 27], fill=OXIDIZED_COPPER_TRIM)
    d_base.rectangle([6, 35, 15, 36], fill=OXIDIZED_COPPER_TRIM)
    for draw in (d_base, d_glow):
        draw.rectangle([9, 29, 12, 32], fill=VIOLET_BRIGHT)
        draw.rectangle([10, 30, 11, 31], fill=VIOLET_CORE)
        draw.point((8, 30), fill=VIOLET_DIM)
        draw.point((13, 30), fill=VIOLET_DIM)

    # Pauldron trims & runes (front: 40..45, 26..31)
    d_base.rectangle([40, 26, 45, 26], fill=OXIDIZED_COPPER_TRIM)
    d_glow.rectangle([41, 28, 44, 29], fill=VIOLET_BRIGHT)

    # Leg & arm rune lines
    d_base.rectangle([4, 51, 7, 52], fill=OXIDIZED_COPPER_TRIM)
    d_glow.line([(5, 48), (6, 49)], fill=VIOLET_BRIGHT)
    d_base.rectangle([22, 51, 25, 52], fill=OXIDIZED_COPPER_TRIM)
    d_glow.line([(23, 49), (24, 53)], fill=VIOLET_BRIGHT)

    # Crescent ring & halberd blade runes
    d_glow.rectangle([63, 3, 64, 4], fill=VIOLET_BRIGHT)
    d_glow.line([(72, 12), (72, 18)], fill=VIOLET_BRIGHT)
    d_glow.point((74, 15), fill=VIOLET_CORE)

    base.save(TEX_ROOT / "entity" / "eclipse_warden.png")
    glow.save(TEX_ROOT / "entity" / "eclipse_warden_glow.png")


def generate_eclipse_sigil_item() -> None:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # Outer obsidian diamond frame
    pts = [(16, 2), (29, 16), (16, 29), (2, 16)]
    d.polygon(pts, fill=OBSIDIAN_MID, outline=OBSIDIAN_DARK)
    # Copper rune corners
    for cx, cy in [(16, 4), (27, 16), (16, 27), (4, 16)]:
        d.rectangle([cx - 1, cy - 1, cx + 1, cy + 1], fill=OXIDIZED_COPPER_TRIM)
    # Inner glowing amethyst crescent & diamond core
    d.ellipse([8, 8, 24, 24], fill=VIOLET_DIM, outline=VIOLET_BRIGHT)
    d.ellipse([11, 9, 24, 22], fill=OBSIDIAN_DARK)
    d.polygon([(16, 11), (20, 16), (16, 21), (12, 16)], fill=VIOLET_BRIGHT)
    d.rectangle([15, 15, 17, 17], fill=VIOLET_CORE)

    img.save(TEX_ROOT / "item" / "eclipse_sigil.png")


def generate_void_crack_catalyst() -> None:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # Outer cracked obsidian ring
    d.ellipse([3, 3, 28, 28], fill=OBSIDIAN_DARK, outline=OXIDIZED_COPPER_TRIM)
    d.ellipse([6, 6, 25, 25], fill=OBSIDIAN_MID, outline=VIOLET_DIM)
    # Jagged void rift lightning slash across the core
    d.line([(8, 23), (14, 17), (12, 13), (22, 8)], fill=VIOLET_BRIGHT, width=2)
    d.line([(10, 21), (15, 16), (14, 13), (20, 9)], fill=VIOLET_CORE, width=1)
    # Four corner sigil sparkles
    for sx, sy in [(16, 4), (27, 16), (16, 27), (4, 16)]:
        d.rectangle([sx - 1, sy - 1, sx + 1, sy + 1], fill=VIOLET_BRIGHT)

    img.save(TEX_ROOT / "item" / "void_crack_catalyst.png")


def generate_void_weaver() -> None:
    base = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    glow = Image.new("RGBA", (128, 128), (0, 0, 0, 0))

    robe_pal = [OBSIDIAN_DARK, OBSIDIAN_MID, (26, 20, 36, 255)]
    armor_pal = [STONE_DARK, STONE_MID, OXIDIZED_COPPER_DARK]
    copper_pal = [OXIDIZED_COPPER_MID, OXIDIZED_COPPER_TRIM, OXIDIZED_COPPER_DARK]
    shard_pal = [VIOLET_DIM, VIOLET_BRIGHT, VIOLET_CORE]

    fill_noisy_box_uv(base, 0, 0, 8, 9, 8, robe_pal, 401)        # hooded head
    fill_noisy_box_uv(base, 0, 20, 12, 14, 8, armor_pal, 402)    # chestplate
    fill_noisy_box_uv(base, 44, 20, 7, 6, 7, copper_pal, 403)    # weathered copper pauldrons
    fill_noisy_box_uv(base, 0, 44, 10, 14, 6, robe_pal, 404)     # tattered void robe tail
    fill_noisy_box_uv(base, 36, 44, 3, 14, 3, robe_pal, 405)     # 4 shadow-stone arms
    fill_noisy_box_uv(base, 52, 0, 3, 5, 2, [OBSIDIAN_DARK, OBSIDIAN_MID], 406)  # halo spokes
    fill_noisy_box_uv(base, 52, 10, 3, 5, 3, shard_pal, 407)     # orbiting amethyst shards

    d_base = ImageDraw.Draw(base)
    d_glow = ImageDraw.Draw(glow)

    # Dark mask & 3 glowing eyes on head front (8..15, 8..16)
    d_base.rectangle([9, 10, 14, 15], fill=(8, 7, 12, 255))
    for draw in (d_base, d_glow):
        draw.point((11, 11), fill=VIOLET_CORE)      # forehead diamond eye
        draw.point((12, 11), fill=VIOLET_CORE)
        draw.point((10, 13), fill=VIOLET_BRIGHT)    # left slanted eye
        draw.point((13, 13), fill=VIOLET_BRIGHT)    # right slanted eye

    # Copper trim & chest core on torso front (8..19, 28..41)
    d_base.rectangle([8, 28, 19, 29], fill=OXIDIZED_COPPER_TRIM)
    d_glow.rectangle([12, 32, 15, 35], fill=VIOLET_BRIGHT)
    d_glow.rectangle([13, 33, 14, 34], fill=VIOLET_CORE)

    # Glowing silk cuffs on lower tips of arms (u=36..47, v=56..60) & orbiting shards
    d_glow.rectangle([39, 58, 44, 60], fill=VIOLET_BRIGHT)
    fill_noisy_box_uv(glow, 52, 10, 3, 5, 3, [VIOLET_BRIGHT, VIOLET_CORE], 408)

    base.save(TEX_ROOT / "entity" / "void_weaver.png")
    glow.save(TEX_ROOT / "entity" / "void_weaver_glow.png")


def generate_hearth_core() -> None:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    amber_rim = (245, 168, 66, 255)
    amber_core = (255, 226, 138, 255)
    d.polygon([(16, 2), (28, 16), (16, 29), (3, 16)], fill=OXIDIZED_COPPER_TRIM, outline=OBSIDIAN_DARK)
    d.polygon([(16, 6), (24, 16), (16, 25), (7, 16)], fill=VIOLET_DIM, outline=amber_rim)
    d.ellipse([11, 11, 21, 21], fill=amber_rim)
    d.ellipse([13, 13, 19, 19], fill=amber_core)

    img.save(TEX_ROOT / "item" / "hearth_core.png")


def main() -> None:
    (TEX_ROOT / "entity").mkdir(parents=True, exist_ok=True)
    (TEX_ROOT / "item").mkdir(parents=True, exist_ok=True)
    generate_umbral_wisp()
    generate_hollow_husk()
    generate_eclipse_warden()
    generate_eclipse_sigil_item()
    generate_void_crack_catalyst()
    generate_void_weaver()
    generate_hearth_core()
    print("Generated all Umbral enemy, Boss & relic textures cleanly.")


if __name__ == "__main__":
    main()
