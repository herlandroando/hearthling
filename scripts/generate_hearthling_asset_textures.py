"""
Deterministic pixel-art texture generator for Hearthling's 5 hero assets:
1. Hearthling Totem (256x256 entity atlas + emissive glow + 32x32 item icon + 16x16 particle)
2. Bright Torch (modular 16x16 block/portable textures + lit/extinguished variants + 16x16 particle)
3. Mine Shaft Gate (256x256 entity atlas + emissive glow + 32x32 item icon + 16x16 particle)
4. Rune Stone (32x32 handheld item sprite)
5. Mob Capture Orb (32x32 handheld item sprite)

Targets src/main/resources/assets/hearthling/textures/.
"""
from __future__ import annotations

import os
import random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
TEX_ROOT = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures"

# Shared Cozy Woodland-Fantasy + Voxel Palette
DEEPSLATE_DARK = (42, 46, 54, 255)
DEEPSLATE_MID = (58, 64, 74, 255)
DEEPSLATE_LIGHT = (79, 87, 99, 255)
DEEPSLATE_HIGHLIGHT = (102, 111, 124, 255)

MOSS_DARK = (53, 98, 40, 255)
MOSS_MID = (79, 140, 56, 255)
MOSS_LIGHT = (113, 179, 71, 255)

OAK_DARK = (74, 48, 26, 255)
OAK_MID = (108, 72, 40, 255)
OAK_LIGHT = (139, 97, 56, 255)
OAK_RING = (165, 121, 74, 255)

DARK_OAK_DARK = (41, 26, 16, 255)
DARK_OAK_MID = (62, 40, 24, 255)
DARK_OAK_LIGHT = (84, 56, 35, 255)

COPPER_DARK = (138, 69, 41, 255)
COPPER_MID = (191, 105, 62, 255)
COPPER_LIGHT = (229, 148, 96, 255)
COPPER_HIGHLIGHT = (247, 192, 134, 255)
PATINA_MID = (82, 148, 123, 255)

GOLD_DARK = (163, 109, 28, 255)
GOLD_MID = (219, 165, 53, 255)
GOLD_LIGHT = (250, 218, 112, 255)

IRON_DARK = (48, 52, 60, 255)
IRON_MID = (78, 84, 94, 255)

AMETHYST_DARK = (102, 49, 173, 255)
AMETHYST_MID = (159, 94, 240, 255)
AMETHYST_LIGHT = (212, 162, 255, 255)
AMETHYST_CORE = (247, 224, 255, 255)

FLAME_ORANGE = (232, 108, 24, 255)
FLAME_GOLD = (255, 179, 43, 255)
FLAME_BRIGHT = (255, 241, 148, 255)
FLAME_WHITE = (255, 252, 224, 255)

ASH_DARK = (32, 30, 34, 255)
ASH_MID = (54, 51, 56, 255)
ASH_EMBER = (94, 46, 32, 255)

TRANSPARENT = (0, 0, 0, 0)


def ensure_dir(path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)


def save_png(img: Image.Image, rel_path: str) -> Path:
    out = TEX_ROOT / rel_path
    ensure_dir(out)
    img.save(out)
    return out


def clamp_byte(v: int) -> int:
    return max(0, min(255, v))


def jitter_color(c: tuple[int, int, int, int], rng: random.Random, amt: int = 8) -> tuple[int, int, int, int]:
    return (
        clamp_byte(c[0] + rng.randint(-amt, amt)),
        clamp_byte(c[1] + rng.randint(-amt, amt)),
        clamp_byte(c[2] + rng.randint(-amt, amt)),
        c[3],
    )


def paint_stone_brick_rect(img: Image.Image, x0: int, y0: int, w: int, h: int, rng: random.Random,
                           moss_chance: float = 0.22, top_moss: bool = False) -> None:
    px = img.load()
    for dy in range(h):
        for dx in range(w):
            x, y = x0 + dx, y0 + dy
            if not (0 <= x < img.width and 0 <= y < img.height):
                continue
            is_mortar = (dy % 4 == 0) or ((dx + (dy // 4) * 3) % 6 == 0)
            is_edge = (dx == 0 or dy == 0 or dx == w - 1 or dy == h - 1)
            if top_moss and (dy <= 1 or (dy == 2 and rng.random() < 0.55)):
                c = rng.choice([MOSS_DARK, MOSS_MID, MOSS_LIGHT])
            elif is_mortar:
                c = jitter_color(DEEPSLATE_DARK, rng, 5)
            elif is_edge:
                c = DEEPSLATE_LIGHT if (dx == 0 or dy == 0) else DEEPSLATE_DARK
            else:
                c = jitter_color(rng.choice([DEEPSLATE_MID, DEEPSLATE_MID, DEEPSLATE_LIGHT]), rng, 6)
                if rng.random() < moss_chance:
                    c = jitter_color(rng.choice([MOSS_DARK, MOSS_MID, MOSS_LIGHT]), rng, 6)
            px[x, y] = c


def paint_copper_rect(img: Image.Image, x0: int, y0: int, w: int, h: int, rng: random.Random,
                      carved_spiral: bool = False, patina_spots: float = 0.05) -> None:
    px = img.load()
    for dy in range(h):
        for dx in range(w):
            x, y = x0 + dx, y0 + dy
            if not (0 <= x < img.width and 0 <= y < img.height):
                continue
            is_border = (dx == 0 or dy == 0 or dx == w - 1 or dy == h - 1)
            if dx == 0 or dy == 0:
                c = COPPER_HIGHLIGHT if (dx == 0 and dy == 0) else COPPER_LIGHT
            elif dx == w - 1 or dy == h - 1:
                c = COPPER_DARK
            elif carved_spiral and ((dx % 4 == 2 and 1 <= dy <= h - 2) or (dy % 4 == 2 and 1 <= dx <= w - 2)):
                c = COPPER_DARK
            else:
                c = jitter_color(COPPER_MID, rng, 6)
                if rng.random() < patina_spots:
                    c = PATINA_MID
            px[x, y] = c


def paint_wood_rect(img: Image.Image, x0: int, y0: int, w: int, h: int, rng: random.Random,
                    dark_oak: bool = False, horizontal: bool = False, end_grain: bool = False) -> None:
    px = img.load()
    d_col = DARK_OAK_DARK if dark_oak else OAK_DARK
    m_col = DARK_OAK_MID if dark_oak else OAK_MID
    l_col = DARK_OAK_LIGHT if dark_oak else OAK_LIGHT
    for dy in range(h):
        for dx in range(w):
            x, y = x0 + dx, y0 + dy
            if not (0 <= x < img.width and 0 <= y < img.height):
                continue
            if end_grain:
                cx = abs(dx - w / 2.0 + 0.5)
                cy = abs(dy - h / 2.0 + 0.5)
                ring = int(max(cx, cy))
                if dx == 0 or dy == 0 or dx == w - 1 or dy == h - 1:
                    c = d_col
                elif ring % 2 == 0:
                    c = OAK_RING if not dark_oak else l_col
                else:
                    c = m_col
            else:
                coord = dy if horizontal else dx
                if coord % 3 == 0:
                    c = jitter_color(d_col, rng, 5)
                elif coord % 3 == 1:
                    c = jitter_color(l_col, rng, 5)
                else:
                    c = jitter_color(m_col, rng, 6)
            px[x, y] = c


def paint_box_faces(img: Image.Image, u: int, v: int, w: int, h: int, d: int,
                    painter, **kwargs) -> None:
    """Paint all 6 Minecraft box UV regions at (u, v) for box size (w, h, d)."""
    # Top [u+d, v, w, d], Bottom [u+d+w, v, w, d]
    painter(img, u + d, v, w, d, **kwargs)
    painter(img, u + d + w, v, w, d, **kwargs)
    # Right [u, v+d, d, h], Front [u+d, v+d, w, h], Left [u+d+w, v+d, d, h], Back [u+2d+w, v+d, w, h]
    painter(img, u, v + d, d, h, **kwargs)
    painter(img, u + d, v + d, w, h, **kwargs)
    painter(img, u + d + w, v + d, d, h, **kwargs)
    painter(img, u + 2 * d + w, v + d, w, h, **kwargs)


def generate_totem_textures() -> None:
    rng = random.Random(101)
    img = Image.new("RGBA", (256, 256), TRANSPARENT)
    glow = Image.new("RGBA", (256, 256), TRANSPARENT)
    px = img.load()
    gpx = glow.load()

    # 1. base_lower (48x6x48) at (0, 0)
    paint_box_faces(img, 0, 0, 48, 6, 48, paint_stone_brick_rect, rng=rng, moss_chance=0.25)
    # Top of lower base gets lush moss patches along outer trim
    paint_stone_brick_rect(img, 48, 0, 48, 48, rng, moss_chance=0.42)
    # Carved rune accents on base_lower sides
    for face_u in (0, 48, 96, 144):
        for rx in range(6, 42, 12):
            for ry in range(1, 5):
                px[face_u + rx, 48 + ry] = DEEPSLATE_HIGHLIGHT

    # 2. base_upper (36x5x36) at (0, 56)
    paint_box_faces(img, 0, 56, 36, 5, 36, paint_stone_brick_rect, rng=rng, moss_chance=0.30)
    paint_stone_brick_rect(img, 36, 56, 36, 36, rng, moss_chance=0.45)

    # 3. corner pillar stone (6x14x6) at (194, 0)
    paint_box_faces(img, 194, 0, 6, 14, 6, paint_stone_brick_rect, rng=rng, moss_chance=0.14)
    # Carved rune glyph down each pillar side face
    for face_u in (194, 200, 206, 212):
        for py in range(8, 18):
            if py % 2 == 0 or py in (10, 14):
                px[face_u + 2, py] = DEEPSLATE_DARK
                px[face_u + 3, py] = AMETHYST_DARK
                gpx[face_u + 3, py] = (145, 85, 220, 140)
        # Trailing vine on left edge
        for py in range(6, 13):
            px[face_u + 1, py] = MOSS_LIGHT if py % 2 == 0 else MOSS_MID

    # 4. pillar copper base (8x3x8) at (194, 22) & cap (8x2x8) at (194, 34)
    paint_box_faces(img, 194, 22, 8, 3, 8, paint_copper_rect, rng=rng, carved_spiral=True)
    paint_box_faces(img, 194, 34, 8, 2, 8, paint_copper_rect, rng=rng, carved_spiral=False)

    # 5. pillar moss cap (6x2x6) at (194, 46)
    paint_box_faces(img, 194, 46, 6, 2, 6, paint_stone_brick_rect, rng=rng, moss_chance=0.75, top_moss=True)

    # 6. central altar copper base (18x3x18) at (146, 56) & rim (14x3x14) at (146, 78)
    paint_box_faces(img, 146, 56, 18, 3, 18, paint_copper_rect, rng=rng, carved_spiral=True)
    paint_box_faces(img, 146, 78, 14, 3, 14, paint_copper_rect, rng=rng, carved_spiral=True)

    # 7. central altar stone basin (12x3x12) at (146, 96)
    paint_box_faces(img, 146, 96, 12, 3, 12, paint_stone_brick_rect, rng=rng, moss_chance=0.05)

    # 8. hearth fire (8x5x8) at (220, 0)
    def paint_fire(target: Image.Image, x0: int, y0: int, w: int, h: int, d_rng: random.Random) -> None:
        tpx = target.load()
        for dy in range(h):
            for dx in range(w):
                if dy == 0:
                    c = FLAME_WHITE if 1 < dx < w - 2 else FLAME_BRIGHT
                elif dy < h - 1:
                    c = FLAME_BRIGHT if 1 <= dx <= w - 2 else FLAME_GOLD
                else:
                    c = FLAME_ORANGE
                tpx[x0 + dx, y0 + dy] = jitter_color(c, d_rng, 10)

    paint_box_faces(img, 220, 0, 8, 5, 8, paint_fire, d_rng=rng)
    paint_box_faces(glow, 220, 0, 8, 5, 8, paint_fire, d_rng=rng)

    # 9. faceted amethyst crystal: core (8x12x8) at (0, 100), mid (6x4x6) at (34, 100), tip (4x3x4) at (60, 100)
    def paint_crystal(target: Image.Image, x0: int, y0: int, w: int, h: int, d_rng: random.Random) -> None:
        tpx = target.load()
        for dy in range(h):
            for dx in range(w):
                dist_edge = min(dx, w - 1 - dx, dy, h - 1 - dy)
                if dist_edge == 0:
                    c = AMETHYST_MID if (dx == 0 or dy == 0) else AMETHYST_DARK
                elif abs(dx - w // 2) <= 1 and 1 <= dy <= h - 2:
                    c = AMETHYST_CORE if dy < h // 2 else AMETHYST_LIGHT
                else:
                    c = jitter_color(AMETHYST_LIGHT, d_rng, 12)
                tpx[x0 + dx, y0 + dy] = c

    paint_box_faces(img, 0, 100, 8, 12, 8, paint_crystal, d_rng=rng)
    paint_box_faces(glow, 0, 100, 8, 12, 8, paint_crystal, d_rng=rng)
    paint_box_faces(img, 34, 100, 6, 4, 6, paint_crystal, d_rng=rng)
    paint_box_faces(glow, 34, 100, 6, 4, 6, paint_crystal, d_rng=rng)
    paint_box_faces(img, 60, 100, 4, 3, 4, paint_crystal, d_rng=rng)
    paint_box_faces(glow, 60, 100, 4, 3, 4, paint_crystal, d_rng=rng)

    # 10. halo stone seg (5x2x3) at (0, 122) & halo copper node (4x4x4) at (18, 122)
    paint_box_faces(img, 0, 122, 5, 2, 3, paint_stone_brick_rect, rng=rng, moss_chance=0.05)
    paint_box_faces(img, 18, 122, 4, 4, 4, paint_copper_rect, rng=rng, carved_spiral=False, patina_spots=0.0)
    # Glowing center pixel on each copper halo node face
    for fu in (18, 22, 26, 30):
        px[fu + 1, 127] = AMETHYST_LIGHT
        px[fu + 2, 127] = AMETHYST_LIGHT
        gpx[fu + 1, 127] = AMETHYST_MID
        gpx[fu + 2, 127] = AMETHYST_MID

    save_png(img, "entity/hearthling_totem.png")
    save_png(glow, "entity/hearthling_totem_glow.png")

    # Block break particle (16x16 mossy carved stone + copper corner accent)
    p16 = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_stone_brick_rect(p16, 0, 0, 16, 16, rng, moss_chance=0.28, top_moss=True)
    paint_copper_rect(p16, 4, 5, 8, 6, rng, carved_spiral=True)
    p16_px = p16.load()
    p16_px[7, 7] = AMETHYST_LIGHT
    p16_px[8, 7] = AMETHYST_LIGHT
    p16_px[7, 8] = AMETHYST_MID
    p16_px[8, 8] = AMETHYST_MID
    save_png(p16, "block/hearthling_totem.png")

    # 32x32 Item icon matching the 3x3x4 shrine silhouette
    icon = Image.new("RGBA", (32, 32), TRANSPARENT)
    d = ImageDraw.Draw(icon)
    # Stepped mossy base
    d.polygon([(3, 24), (16, 30), (29, 24), (16, 18)], fill=DEEPSLATE_LIGHT)
    d.polygon([(3, 24), (16, 30), (16, 27), (3, 21)], fill=DEEPSLATE_MID)
    d.polygon([(29, 24), (16, 30), (16, 27), (29, 21)], fill=DEEPSLATE_DARK)
    # Moss tufts on base
    for mx, my in [(6, 22), (8, 23), (22, 23), (24, 21), (11, 20), (20, 20)]:
        icon.putpixel((mx, my), MOSS_LIGHT)
        icon.putpixel((mx + 1, my), MOSS_MID)
    # Four corner pillars (back, left, right, front)
    for px_x, px_y in [(15, 13), (6, 16), (24, 16), (15, 20)]:
        d.rectangle([px_x, px_y, px_x + 2, px_y + 5], fill=DEEPSLATE_MID)
        d.rectangle([px_x, px_y + 4, px_x + 2, px_y + 5], fill=COPPER_MID)
        d.rectangle([px_x, px_y, px_x + 2, px_y], fill=MOSS_LIGHT)
    # Central copper hearth & warm spark
    d.rectangle([13, 17, 18, 20], fill=COPPER_MID)
    d.rectangle([14, 16, 17, 17], fill=FLAME_BRIGHT)
    # Copper rune halo
    d.arc([8, 7, 23, 14], start=0, end=360, fill=COPPER_LIGHT, width=1)
    # Floating amethyst crystal
    d.polygon([(16, 2), (19, 6), (19, 12), (16, 15), (13, 12), (13, 6)], fill=AMETHYST_MID)
    d.line([(16, 3), (16, 13)], fill=AMETHYST_CORE)
    d.line([(15, 5), (15, 11)], fill=AMETHYST_LIGHT)
    # Halo front arc overlap
    d.arc([8, 7, 23, 14], start=15, end=165, fill=COPPER_HIGHLIGHT, width=1)
    save_png(icon, "item/hearthling_totem.png")


def generate_bright_torch_textures() -> None:
    rng = random.Random(202)

    # 1. Mossy stone plinth
    stone = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_stone_brick_rect(stone, 0, 0, 16, 16, rng, moss_chance=0.35, top_moss=True)
    save_png(stone, "block/bright_torch_stone.png")

    # 2. Dark oak shaft with subtle moss vine
    wood = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_wood_rect(wood, 0, 0, 16, 16, rng, dark_oak=True, horizontal=False)
    wpx = wood.load()
    for vy in range(2, 11):
        wpx[4, vy] = MOSS_MID if vy % 2 == 0 else MOSS_LIGHT
        if vy % 3 == 0:
            wpx[5, vy] = MOSS_DARK
    save_png(wood, "block/bright_torch_wood.png")

    # 3. Carved deepslate middle shaft
    deep = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_stone_brick_rect(deep, 0, 0, 16, 16, rng, moss_chance=0.10)
    save_png(deep, "block/bright_torch_deepslate.png")

    # 4. Burnished copper cage & collar bands
    copper = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_copper_rect(copper, 0, 0, 16, 16, rng, carved_spiral=False, patina_spots=0.06)
    save_png(copper, "block/bright_torch_copper.png")

    # 5. Cutout golden-amber flame texture (16x16, transparent background)
    flame = Image.new("RGBA", (16, 16), TRANSPARENT)
    fpx = flame.load()
    flame_shape = [
        "................",
        ".......o........",
        "......oGo.......",
        ".....oGBGo......",
        ".....oGBGo......",
        "....oGBWBGo.....",
        "....oGBWBGo.....",
        "...oOGBWBGOo....",
        "...oGBWWWBGo....",
        "...oGBWWWBGo....",
        "...oOGBWBGOo....",
        "....oGBWBGo.....",
        "....oOGBGOo.....",
        ".....oOGOo......",
        "......ooo.......",
        "................",
    ]
    cmap = {"o": FLAME_ORANGE, "O": FLAME_ORANGE, "G": FLAME_GOLD, "B": FLAME_BRIGHT, "W": FLAME_WHITE}
    for y, row in enumerate(flame_shape):
        for x, ch in enumerate(row):
            if ch in cmap:
                fpx[x, y] = cmap[ch]
    save_png(flame, "block/bright_torch_flame.png")

    # 6. Amethyst spark core (16x16)
    spark = Image.new("RGBA", (16, 16), AMETHYST_MID)
    spx = spark.load()
    for y in range(16):
        for x in range(16):
            if 4 <= x <= 11 and 4 <= y <= 11:
                spx[x, y] = AMETHYST_CORE
            elif 2 <= x <= 13 and 2 <= y <= 13:
                spx[x, y] = AMETHYST_LIGHT
    save_png(spark, "block/bright_torch_spark.png")

    # 7. Extinguished charcoal & ash bed (16x16)
    ash = Image.new("RGBA", (16, 16), ASH_DARK)
    apx = ash.load()
    for y in range(16):
        for x in range(16):
            r = rng.random()
            if r < 0.15:
                apx[x, y] = ASH_EMBER
            elif r < 0.55:
                apx[x, y] = ASH_MID
            else:
                apx[x, y] = jitter_color(ASH_DARK, rng, 6)
    save_png(ash, "block/bright_torch_ash.png")

    # 8. Particle texture (bright_torch.png)
    part = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_copper_rect(part, 2, 4, 12, 10, rng)
    ppx = part.load()
    for y in range(6, 12):
        for x in range(5, 11):
            ppx[x, y] = FLAME_BRIGHT if (6 <= x <= 9 and 7 <= y <= 10) else FLAME_GOLD
    save_png(part, "block/bright_torch.png")


def generate_mine_gate_textures() -> None:
    rng = random.Random(303)
    img = Image.new("RGBA", (256, 256), TRANSPARENT)
    glow = Image.new("RGBA", (256, 256), TRANSPARENT)
    px = img.load()
    gpx = glow.load()

    # 1. footing_lower (12x6x12) at (0, 0)
    paint_box_faces(img, 0, 0, 12, 6, 12, paint_stone_brick_rect, rng=rng, moss_chance=0.28)
    paint_stone_brick_rect(img, 12, 0, 12, 12, rng, moss_chance=0.45)

    # 2. footing_upper (10x6x10) at (50, 0)
    paint_box_faces(img, 50, 0, 10, 6, 10, paint_stone_brick_rect, rng=rng, moss_chance=0.24)
    paint_stone_brick_rect(img, 60, 0, 10, 10, rng, moss_chance=0.42)

    # 3. footing_step (8x4x10) at (92, 0)
    paint_box_faces(img, 92, 0, 8, 4, 10, paint_stone_brick_rect, rng=rng, moss_chance=0.30)

    # 4. post_oak (8x26x8) at (0, 20)
    paint_box_faces(img, 0, 20, 8, 26, 8, paint_wood_rect, rng=rng, dark_oak=False, horizontal=False)

    # 5. post_band (9x2x9) at (34, 20)
    paint_box_faces(img, 34, 20, 9, 2, 9, lambda im, x0, y0, w, h, **kw:
                    ImageDraw.Draw(im).rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=IRON_MID))
    for fu in (34, 43, 52, 61):
        px[fu + 2, 29] = IRON_DARK
        px[fu + 6, 29] = IRON_DARK

    # 6. header_main (58x8x8) at (0, 56)
    paint_box_faces(img, 0, 56, 58, 8, 8, paint_wood_rect, rng=rng, dark_oak=False, horizontal=True)
    # End grain on left & right ends of header beam ([0..8, 64..72] and [66..74, 64..72])
    paint_wood_rect(img, 0, 64, 8, 8, rng, dark_oak=False, end_grain=True)
    paint_wood_rect(img, 66, 64, 8, 8, rng, dark_oak=False, end_grain=True)

    # 7. cross_tie (8x8x22) at (0, 74)
    paint_box_faces(img, 0, 74, 8, 8, 22, paint_wood_rect, rng=rng, dark_oak=False, horizontal=True)
    # Front/back end grain of cross_tie at (22, 96) and (52, 96)
    paint_wood_rect(img, 22, 96, 8, 8, rng, dark_oak=False, end_grain=True)
    paint_wood_rect(img, 52, 96, 8, 8, rng, dark_oak=False, end_grain=True)

    # 8. knee_brace (6x6x6) at (62, 74) — oak + copper bracket
    paint_box_faces(img, 62, 74, 6, 6, 6, paint_copper_rect, rng=rng, carved_spiral=False)
    paint_wood_rect(img, 69, 81, 4, 4, rng, dark_oak=False)

    # 9. keystone (10x10x10) at (88, 74) — carved deepslate + glowing purple pick/rune crest
    paint_box_faces(img, 88, 74, 10, 10, 10, paint_stone_brick_rect, rng=rng, moss_chance=0.04)
    rune_pattern = [
        "..........",
        "....pp....",
        "...pPPp...",
        "...pP.p...",
        "...pPPp...",
        "....pp....",
        "....p.....",
        "....p.....",
        "....p.....",
        "..........",
    ]
    # Paint crest on Front (98, 84) and Back (118, 84)
    for face_x in (98, 118):
        for ry, rrow in enumerate(rune_pattern):
            for rx, ch in enumerate(rrow):
                if ch == "p":
                    px[face_x + rx, 84 + ry] = AMETHYST_MID
                    gpx[face_x + rx, 84 + ry] = AMETHYST_MID
                elif ch == "P":
                    px[face_x + rx, 84 + ry] = AMETHYST_CORE
                    gpx[face_x + rx, 84 + ry] = AMETHYST_CORE

    # 10. lantern_bracket (5x2x2) at (130, 74)
    paint_box_faces(img, 130, 74, 5, 2, 2, paint_copper_rect, rng=rng)
    # 11. lantern_chain (2x5x2) at (146, 74)
    paint_box_faces(img, 146, 74, 2, 5, 2, lambda im, x0, y0, w, h, **kw:
                    ImageDraw.Draw(im).rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=IRON_MID))
    # 12. lantern_cap (6x2x6) at (130, 82)
    paint_box_faces(img, 130, 82, 6, 2, 6, paint_copper_rect, rng=rng)
    # 13. lantern_glass (4x5x4) at (156, 82)
    def paint_lantern(target: Image.Image, x0: int, y0: int, w: int, h: int, **kw) -> None:
        tpx = target.load()
        for dy in range(h):
            for dx in range(w):
                if dx in (1, 2) and dy in (1, 2, 3):
                    tpx[x0 + dx, y0 + dy] = FLAME_WHITE if dy == 2 else FLAME_BRIGHT
                else:
                    tpx[x0 + dx, y0 + dy] = FLAME_GOLD

    paint_box_faces(img, 156, 82, 4, 5, 4, paint_lantern)
    paint_box_faces(glow, 156, 82, 4, 5, 4, paint_lantern)

    # 14. threshold_cobble (32x1x18) at (0, 108)
    paint_box_faces(img, 0, 108, 32, 1, 18, paint_stone_brick_rect, rng=rng, moss_chance=0.35)

    save_png(img, "entity/mine_shaft_gate.png")
    save_png(glow, "entity/mine_shaft_gate_glow.png")

    # Particle texture (16x16 weathered oak + mossy stone)
    p16 = Image.new("RGBA", (16, 16), TRANSPARENT)
    paint_wood_rect(p16, 0, 0, 16, 8, rng, dark_oak=False, horizontal=True)
    paint_stone_brick_rect(p16, 0, 8, 16, 8, rng, moss_chance=0.30)
    save_png(p16, "block/mine_shaft_gate.png")

    # 32x32 Item icon matching the 3x3x3 entrance arch
    icon = Image.new("RGBA", (32, 32), TRANSPARENT)
    d = ImageDraw.Draw(icon)
    # Stone footings left & right
    d.rectangle([3, 21, 9, 28], fill=DEEPSLATE_MID)
    d.rectangle([22, 21, 28, 28], fill=DEEPSLATE_MID)
    d.rectangle([4, 19, 8, 21], fill=DEEPSLATE_LIGHT)
    d.rectangle([23, 19, 27, 21], fill=DEEPSLATE_LIGHT)
    # Moss dots
    for mx, my in [(3, 25), (4, 26), (27, 25), (26, 27), (5, 22), (25, 22)]:
        icon.putpixel((mx, my), MOSS_LIGHT)
    # Oak posts
    d.rectangle([5, 8, 8, 19], fill=OAK_MID)
    d.rectangle([6, 8, 7, 19], fill=OAK_LIGHT)
    d.rectangle([23, 8, 26, 19], fill=OAK_MID)
    d.rectangle([24, 8, 25, 19], fill=OAK_LIGHT)
    # Top oak crossbeam
    d.rectangle([2, 4, 29, 8], fill=OAK_MID)
    d.rectangle([2, 4, 29, 5], fill=OAK_LIGHT)
    d.rectangle([3, 5, 5, 7], fill=OAK_RING)
    d.rectangle([26, 5, 28, 7], fill=OAK_RING)
    # Copper knee braces
    d.rectangle([9, 9, 10, 10], fill=COPPER_MID)
    d.rectangle([21, 9, 22, 10], fill=COPPER_MID)
    # Keystone + purple rune
    d.rectangle([13, 3, 18, 9], fill=DEEPSLATE_LIGHT)
    d.rectangle([14, 4, 17, 8], fill=DEEPSLATE_DARK)
    d.point([(15, 5), (16, 5), (15, 6), (16, 6), (15, 7)], fill=AMETHYST_CORE)
    # Hanging lantern
    d.line([(21, 10), (21, 13)], fill=IRON_MID)
    d.rectangle([20, 13, 22, 13], fill=COPPER_MID)
    d.rectangle([20, 14, 22, 16], fill=FLAME_BRIGHT)
    save_png(icon, "item/mine_shaft_gate.png")


def generate_rune_stone_icon() -> None:
    rng = random.Random(404)
    img = Image.new("RGBA", (32, 32), TRANSPARENT)
    px = img.load()

    # Oval-octagonal slate tablet silhouette
    cx, cy = 15.5, 15.5
    for y in range(32):
        for x in range(32):
            nx = abs(x - cx) / 11.5
            ny = abs(y - cy) / 13.5
            dist = nx * nx + ny * ny
            if dist <= 1.0:
                if dist >= 0.84:
                    # Outer stone edge bevel
                    px[x, y] = DEEPSLATE_LIGHT if (x + y < 31) else DEEPSLATE_DARK
                elif dist >= 0.68:
                    # Copper filigree ring with corner curls
                    px[x, y] = COPPER_LIGHT if (x + y < 31) else COPPER_MID
                    if (x in (8, 23) and y in (6, 25)) or (x in (6, 25) and y in (8, 23)):
                        px[x, y] = COPPER_HIGHLIGHT
                else:
                    px[x, y] = jitter_color(DEEPSLATE_DARK if dist > 0.45 else DEEPSLATE_MID, rng, 5)

    # Copper corner spiral accents inside border
    for sx, sy in [(9, 7), (21, 7), (9, 23), (21, 23)]:
        px[sx, sy] = COPPER_LIGHT
        px[sx + 1, sy] = COPPER_DARK
        px[sx, sy + 1] = COPPER_MID

    # Glowing amethyst-violet compass-star sigil in center
    for i in range(-6, 7):
        px[16 + i, 16] = AMETHYST_MID if abs(i) > 2 else AMETHYST_CORE
        px[16, 16 + i] = AMETHYST_MID if abs(i) > 2 else AMETHYST_CORE
    for d in range(-4, 5):
        px[16 + d, 16 + d] = AMETHYST_LIGHT if abs(d) > 1 else AMETHYST_CORE
        px[16 + d, 16 - d] = AMETHYST_LIGHT if abs(d) > 1 else AMETHYST_CORE
    # Diamond ring connecting compass tips
    for a in range(-4, 5):
        b = 4 - abs(a)
        for sx, sy in [(16 + a, 16 - b), (16 + a, 16 + b)]:
            px[sx, sy] = AMETHYST_LIGHT
    px[16, 16] = AMETHYST_CORE
    # Subtle rune sparkles
    for sx, sy in [(11, 10), (21, 11), (20, 21), (11, 21)]:
        px[sx, sy] = AMETHYST_MID

    # Vibrant emerald moss & tiny vine sprig along bottom-left edge
    moss_pixels = [
        (5, 19, MOSS_LIGHT), (5, 20, MOSS_MID), (6, 20, MOSS_LIGHT),
        (6, 21, MOSS_MID), (7, 21, MOSS_LIGHT), (7, 22, MOSS_DARK),
        (8, 22, MOSS_LIGHT), (8, 23, MOSS_MID), (9, 23, MOSS_LIGHT),
        (9, 24, MOSS_MID), (10, 24, MOSS_LIGHT), (10, 25, MOSS_DARK),
        (11, 25, MOSS_MID), (12, 26, MOSS_LIGHT), (7, 23, MOSS_DARK),
    ]
    for mx, my, mc in moss_pixels:
        px[mx, my] = mc

    save_png(img, "item/rune_stone.png")


def generate_mob_capture_orb_icon() -> None:
    rng = random.Random(505)
    img = Image.new("RGBA", (32, 32), TRANSPARENT)
    px = img.load()

    cx, cy = 15.5, 15.5
    for y in range(32):
        for x in range(32):
            dx = x - cx
            dy = y - cy
            r2 = dx * dx + dy * dy
            if r2 <= 12.2 * 12.2:
                # Translucent faceted glass sphere
                if r2 >= 10.6 * 10.6:
                    px[x, y] = (170, 182, 200, 235) if (dx + dy < 0) else (105, 116, 134, 235)
                else:
                    # Glass interior with subtle specular highlight top-left
                    base_a = 175
                    base = (198, 208, 222) if (dx < -3 and dy < -3) else (138, 148, 168)
                    if -7 <= dx <= -2 and -7 <= dy <= -2 and (dx + dy) > -11:
                        base = (242, 247, 255)
                        base_a = 225
                    px[x, y] = (base[0], base[1], base[2], base_a)

    # Swirling violet + warm golden astral wisp inside the crystal
    wisp_pts = [
        (13, 12, AMETHYST_LIGHT), (14, 11, AMETHYST_MID), (15, 11, AMETHYST_CORE),
        (17, 12, AMETHYST_LIGHT), (18, 13, AMETHYST_MID), (14, 13, FLAME_BRIGHT),
        (15, 13, FLAME_WHITE), (16, 14, FLAME_GOLD), (17, 14, AMETHYST_LIGHT),
        (14, 14, AMETHYST_MID), (13, 15, AMETHYST_LIGHT), (18, 15, AMETHYST_CORE),
        (15, 19, AMETHYST_MID), (16, 19, AMETHYST_LIGHT), (17, 20, AMETHYST_MID),
        (12, 10, AMETHYST_CORE), (19, 10, FLAME_BRIGHT),
    ]
    for wx, wy, wc in wisp_pts:
        px[wx, wy] = wc

    # Burnished copper equatorial band + patina accents across y = 15..18
    for y in range(15, 19):
        for x in range(3, 29):
            dx = abs(x - cx)
            if dx <= 12.4:
                if y == 15:
                    c = COPPER_LIGHT
                elif y == 18:
                    c = COPPER_DARK
                else:
                    c = COPPER_MID if x % 4 != 0 else COPPER_DARK
                    if x in (6, 25) and y == 16:
                        c = PATINA_MID
                px[x, y] = c

    # Side brass ring handles
    for sx in (2, 29):
        for sy in (16, 17, 18, 19):
            px[sx, sy] = COPPER_MID if sy < 19 else COPPER_DARK
    px[3, 19] = COPPER_DARK
    px[28, 19] = COPPER_DARK

    # Front golden keyhole padlock clasp at center (x=14..17, y=15..21)
    for y in range(16, 22):
        for x in range(14, 18):
            is_edge = (x == 14 or x == 17 or y == 16 or y == 21)
            px[x, y] = GOLD_DARK if (x == 17 or y == 21) else (GOLD_LIGHT if is_edge else GOLD_MID)
    # Lock shackle + keyhole
    px[15, 14] = GOLD_LIGHT
    px[16, 14] = GOLD_MID
    px[15, 15] = GOLD_LIGHT
    px[16, 15] = GOLD_DARK
    px[15, 18] = DARK_OAK_DARK
    px[15, 19] = DARK_OAK_DARK
    px[16, 18] = DARK_OAK_DARK

    save_png(img, "item/mob_capture_orb.png")


def main() -> None:
    generate_totem_textures()
    generate_bright_torch_textures()
    generate_mine_gate_textures()
    generate_rune_stone_icon()
    generate_mob_capture_orb_icon()
    print("Generated all Hearthling asset textures into:", TEX_ROOT)


if __name__ == "__main__":
    main()
