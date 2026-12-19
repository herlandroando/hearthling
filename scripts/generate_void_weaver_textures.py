"""
Generates high-detail 1024x1024 sculpted textures for The Void Weaver boss (matching concept art)
and 512x512 textures for the Void Crack Portal:
  - src/main/resources/assets/hearthling/textures/entity/void_weaver.png
  - src/main/resources/assets/hearthling/textures/entity/void_weaver_glow.png
  - src/main/resources/assets/hearthling/textures/entity/void_crack_portal.png
  - src/main/resources/assets/hearthling/textures/entity/void_crack_portal_glow.png
"""
from __future__ import annotations

import math
import random
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ENTITY_DIR = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures" / "entity"

# Void Weaver Concept Art Palette
OBS_DEEP = (14, 12, 20, 255)
OBS_DARK = (24, 21, 34, 255)
OBS_MID = (40, 36, 56, 255)
OBS_LIGHT = (66, 60, 88, 255)
OBS_HI = (94, 86, 122, 255)

SLATE_DARK = (44, 45, 54, 255)
SLATE_MID = (68, 70, 82, 255)
SLATE_HI = (98, 102, 118, 255)

# Weathered verdigris copper & bronze trim from concept art
PATINA_DARK = (46, 84, 74, 255)
PATINA_MID = (74, 128, 112, 255)
PATINA_HI = (114, 174, 152, 255)
BRONZE_DARK = (104, 74, 48, 255)
BRONZE_MID = (154, 114, 74, 255)
BRONZE_HI = (202, 156, 102, 255)

HOOD_DARK = (26, 22, 34, 255)
HOOD_MID = (44, 38, 56, 255)
HOOD_HI = (68, 58, 84, 255)

ROBE_DARK = (20, 14, 28, 255)
ROBE_MID = (38, 28, 54, 255)
ROBE_HI = (62, 46, 86, 255)

VIOLET_AURA = (110, 42, 184, 255)
VIOLET_MID = (178, 84, 246, 255)
VIOLET_BRIGHT = (224, 148, 255, 255)
VIOLET_CORE = (252, 236, 255, 255)


def make_beveled_plate(
    w: int,
    h: int,
    base: tuple[int, int, int, int],
    hi: tuple[int, int, int, int],
    shadow: tuple[int, int, int, int],
    seed: int,
    cracks: int = 4,
) -> Image.Image:
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h), base)
    px = img.load()
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            n = rng.randint(-5, 5)
            shade = int((0.5 - ty) * 14) + n
            px[x, y] = (
                max(0, min(255, base[0] + shade)),
                max(0, min(255, base[1] + shade)),
                max(0, min(255, base[2] + shade)),
                255,
            )

    d = ImageDraw.Draw(img)
    border = max(4, w // 28)
    d.rectangle([0, 0, w - 1, border], fill=hi)
    d.rectangle([0, 0, border, h - 1], fill=hi)
    d.rectangle([0, h - 1 - border, w - 1, h - 1], fill=shadow)
    d.rectangle([w - 1 - border, 0, w - 1, h - 1], fill=shadow)
    d.rectangle([0, 0, w - 1, h - 1], outline=OBS_DEEP, width=max(2, border // 2))

    for _ in range(cracks):
        cx = rng.randint(w // 6, (5 * w) // 6)
        cy = rng.randint(h // 6, (5 * h) // 6)
        pts = [(cx, cy)]
        for _ in range(3):
            cx += rng.randint(-w // 7, w // 7)
            cy += rng.randint(-h // 7, h // 7)
            pts.append((cx, cy))
        d.line([(p[0] + 2, p[1] + 2) for p in pts], fill=hi, width=2)
        d.line(pts, fill=OBS_DEEP, width=max(2, w // 60))
    return img


def draw_verdigris_frame(d: ImageDraw.ImageDraw, x0: int, y0: int, x1: int, y1: int, thickness: int) -> None:
    d.rectangle([x0, y0, x1, y1], outline=OBS_DEEP, width=thickness + 6)
    d.rectangle([x0 + 3, y0 + 3, x1 - 3, y1 - 3], outline=BRONZE_MID, width=thickness)
    d.rectangle([x0 + 7, y0 + 7, x1 - 7, y1 - 7], outline=PATINA_MID, width=max(4, thickness // 2))
    d.line([(x0 + 3, y0 + 3), (x1 - 3, y0 + 3)], fill=BRONZE_HI, width=max(2, thickness // 4))
    d.line([(x0 + 3, y0 + 3), (x0 + 3, y1 - 3)], fill=BRONZE_HI, width=max(2, thickness // 4))


def draw_square_rivet_plate(d: ImageDraw.ImageDraw, cx: int, cy: int, half: int) -> None:
    d.rectangle([cx - half, cy - half, cx + half, cy + half], fill=PATINA_MID, outline=OBS_DEEP, width=4)
    d.rectangle([cx - half + 4, cy - half + 4, cx + half - 4, cy + half - 4], outline=BRONZE_MID, width=4)
    in_h = max(6, half // 2)
    d.rectangle([cx - in_h, cy - in_h, cx + in_h, cy + in_h], fill=PATINA_DARK, outline=PATINA_HI, width=2)


def build_mask_front(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Hooded obsidian mask with slanted purple eyes and diamond third eye."""
    base = make_beveled_plate(s, s, HOOD_DARK, HOOD_MID, OBS_DEEP, seed=401, cracks=2)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Outer hood rim & shadowed recessed mask cavity
    d.polygon([(0, 0), (s - 1, 0), (s - 1, s - 1), (s - 26, s - 1), (s - 16, 48), (s // 2, 16), (16, 48), (26, s - 1), (0, s - 1)],
              fill=HOOD_MID, outline=OBS_DEEP)
    d.polygon([(s // 2, 24), (s - 26, 62), (s - 34, s - 14), (s // 2, s - 4), (34, s - 14), (26, 62)],
              fill=OBS_DARK, outline=OBS_DEEP)
    # Center vertical mask seam & subtle cheekbone bevels
    d.line([(s // 2, 28), (s // 2, s - 10)], fill=OBS_MID, width=4)
    d.line([(48, 146), (s // 2 - 22, 198)], fill=OBS_LIGHT, width=3)
    d.line([(s - 48, 146), (s // 2 + 22, 198)], fill=OBS_LIGHT, width=3)

    # 3 glowing purple eyes: vertical diamond forehead third eye + two fierce slanted almond eyes
    cx = s // 2
    third_eye = [(cx, 54), (cx + 16, 82), (cx, 110), (cx - 16, 82)]
    third_core = [(cx, 66), (cx + 8, 82), (cx, 98), (cx - 8, 82)]

    left_eye = [(54, 116), (104, 134), (96, 156), (60, 142)]
    left_core = [(66, 126), (96, 136), (92, 148), (68, 138)]

    right_eye = [(s - 54, 116), (s - 104, 134), (s - 96, 156), (s - 60, 142)]
    right_core = [(s - 66, 126), (s - 96, 136), (s - 92, 148), (s - 68, 138)]

    for dr in (d, dg):
        dr.polygon(third_eye, fill=VIOLET_MID)
        dr.polygon(third_core, fill=VIOLET_CORE)
        dr.polygon(left_eye, fill=VIOLET_MID)
        dr.polygon(left_core, fill=VIOLET_CORE)
        dr.polygon(right_eye, fill=VIOLET_MID)
        dr.polygon(right_core, fill=VIOLET_CORE)

    return base, glow


def build_hood_fabric(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, HOOD_MID, HOOD_HI, HOOD_DARK, seed=402, cracks=0)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    rng = random.Random(4022)
    for _ in range(9):
        y = rng.randint(18, s - 18)
        d.line([(10, y), (s - 10, y + rng.randint(-12, 12))], fill=HOOD_DARK, width=6)
        d.line([(10, y + 4), (s - 10, y + 4 + rng.randint(-12, 12))], fill=HOOD_HI, width=2)
    return base, glow


def build_chest_front(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Oxidized verdigris-copper chestplate over cracked obsidian ribs with glowing violet core cracks."""
    base = make_beveled_plate(s, s, OBS_DARK, OBS_MID, OBS_DEEP, seed=403, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Top verdigris copper chest armor collar & V-plate
    d.polygon([(8, 6), (s - 9, 6), (s - 14, 96), (s // 2, 128), (14, 96)],
              fill=PATINA_MID, outline=OBS_DEEP)
    d.line([(14, 14), (s - 15, 14)], fill=PATINA_HI, width=8)
    draw_verdigris_frame(d, 10, 8, s - 11, 118, 10)
    # Central chest crease & patina spots
    d.line([(s // 2, 12), (s // 2, 124)], fill=BRONZE_DARK, width=6)
    d.rectangle([42, 34, 84, 68], fill=PATINA_HI)
    d.rectangle([s - 84, 34, s - 42, 68], fill=PATINA_DARK)

    # Segmented shadow-stone rib slats below chestplate with glowing purple seams
    for idx, ry in enumerate((134, 168, 202)):
        w_inset = 22 + idx * 10
        for dr in (d, dg):
            dr.rectangle([w_inset + 12, ry + 8, s - w_inset - 12, ry + 26], fill=VIOLET_AURA)
        d.rectangle([w_inset, ry, s // 2 - 10, ry + 22], fill=SLATE_MID, outline=OBS_DEEP, width=4)
        d.rectangle([s // 2 + 10, ry, s - w_inset, ry + 22], fill=SLATE_MID, outline=OBS_DEEP, width=4)
        d.line([(w_inset + 4, ry + 4), (s // 2 - 14, ry + 4)], fill=SLATE_HI, width=3)
        d.line([(s // 2 + 14, ry + 4), (s - w_inset - 4, ry + 4)], fill=SLATE_HI, width=3)

    # Central glowing violet rift seam down the ribs
    for dr in (d, dg):
        dr.polygon([(s // 2, 134), (s // 2 + 10, 175), (s // 2, 224), (s // 2 - 10, 175)], fill=VIOLET_MID)
        dr.polygon([(s // 2, 148), (s // 2 + 5, 175), (s // 2, 210), (s // 2 - 5, 175)], fill=VIOLET_CORE)

    return base, glow


def build_pauldron(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Cracked slate pauldron framed by oxidized copper trim & square corner plates."""
    base = make_beveled_plate(s, s, SLATE_MID, SLATE_HI, SLATE_DARK, seed=404, cracks=6)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    draw_verdigris_frame(d, 8, 8, s - 9, s - 9, 16)
    draw_square_rivet_plate(d, 44, s - 44, 24)
    draw_square_rivet_plate(d, s - 44, s - 44, 24)
    # Subtle glowing purple crack fissure across center slate
    pts = [(68, 56), (118, 92), (104, 132), (156, 164)]
    for dr in (d, dg):
        dr.line(pts, fill=VIOLET_AURA, width=8)
        dr.line(pts, fill=VIOLET_BRIGHT, width=3)
    return base, glow


def build_belt(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_DARK, OBS_MID, OBS_DEEP, seed=405, cracks=1)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    d.rectangle([0, 44, s - 1, s - 44], fill=HOOD_DARK, outline=BRONZE_DARK, width=10)
    draw_square_rivet_plate(d, s // 2, s // 2, 56)
    return base, glow


def build_tasset(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, PATINA_MID, PATINA_HI, PATINA_DARK, seed=406, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    draw_verdigris_frame(d, 8, 8, s - 9, s - 9, 12)
    d.rectangle([28, 36, s - 29, s - 37], fill=SLATE_MID, outline=OBS_DEEP, width=4)
    d.line([(28, s // 2), (s - 29, s // 2)], fill=OBS_DEEP, width=6)
    return base, glow


def build_arm_segment(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, OBS_MID, OBS_LIGHT, OBS_DARK, seed=407, cracks=3)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Segmented stone blocks along arm
    for y in (64, 128, 192):
        d.line([(4, y), (s - 5, y)], fill=OBS_DEEP, width=8)
        d.line([(4, y + 6), (s - 5, y + 6)], fill=OBS_HI, width=3)
    # Faint violet seam inside forearm joint
    for dr in (d, dg):
        dr.rectangle([s // 2 - 12, 124, s // 2 + 12, 134], fill=VIOLET_MID)
    return base, glow


def build_palm_spark(s: int = 124) -> tuple[Image.Image, Image.Image]:
    base = Image.new("RGBA", (s, s), OBS_MID)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    c = s // 2
    for dr in (d, dg):
        dr.ellipse([c - 34, c - 34, c + 34, c + 34], fill=VIOLET_AURA)
        dr.polygon([(c, c - 42), (c + 12, c - 12), (c + 42, c), (c + 12, c + 12),
                    (c, c + 42), (c - 12, c + 12), (c - 42, c), (c - 12, c - 12)], fill=VIOLET_BRIGHT)
        dr.ellipse([c - 12, c - 12, c + 12, c + 12], fill=VIOLET_CORE)
    return base, glow


def build_halo_iron(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, SLATE_DARK, SLATE_HI, OBS_DEEP, seed=408, cracks=4)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Subtle inner violet aura along one bevel edge
    for dr in (d, dg):
        dr.rectangle([8, s - 28, s - 9, s - 12], fill=VIOLET_AURA)
        dr.rectangle([20, s - 24, s - 21, s - 16], fill=VIOLET_MID)
    return base, glow


def build_tattered_robe(s: int = 252) -> tuple[Image.Image, Image.Image]:
    base = make_beveled_plate(s, s, ROBE_MID, ROBE_HI, ROBE_DARK, seed=409, cracks=0)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    # Vertical cloth folds & purple void wisps
    for x in range(28, s - 20, 42):
        d.line([(x, 8), (x - 8, s - 48)], fill=ROBE_DARK, width=10)
        d.line([(x + 8, 12), (x, s - 56)], fill=ROBE_HI, width=4)
    for dr in (d, dg):
        dr.line([(56, s - 78), (74, s - 38)], fill=VIOLET_AURA, width=5)
        dr.line([(s - 64, s - 90), (s - 82, s - 44)], fill=VIOLET_AURA, width=5)

    # Jagged alpha-cutout tattered hem on bottom 30%
    px = base.load()
    rng = random.Random(4099)
    teeth = 7
    for x in range(s):
        phase = (x / max(1, s - 1)) * teeth
        tri = abs((phase % 1.0) - 0.5) * 2.0
        cutoff = int(s * (0.68 + 0.28 * tri)) + rng.randint(-3, 3)
        for y in range(max(0, cutoff), s):
            px[x, y] = (0, 0, 0, 0)
    return base, glow


def build_amethyst_crystal(s: int = 124) -> tuple[Image.Image, Image.Image]:
    base = Image.new("RGBA", (s, s), VIOLET_AURA)
    glow = Image.new("RGBA", (s, s), VIOLET_AURA)
    for img in (base, glow):
        d = ImageDraw.Draw(img)
        d.polygon([(0, 0), (s - 1, 0), (s // 2, s // 2)], fill=VIOLET_BRIGHT)
        d.polygon([(s // 2, s // 2), (s - 1, 0), (s - 1, s - 1)], fill=VIOLET_MID)
        d.polygon([(0, s - 1), (s // 2, s // 2), (s - 1, s - 1)], fill=VIOLET_AURA)
        d.line([(0, 0), (s - 1, s - 1)], fill=VIOLET_CORE, width=4)
        d.line([(s // 2, 6), (s // 2, s - 7)], fill=VIOLET_CORE, width=3)
    return base, glow


def build_smoke_swirl(s: int = 124) -> tuple[Image.Image, Image.Image]:
    base = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    px = base.load()
    pg = glow.load()
    for y in range(s):
        t = y / max(1, s - 1)
        alpha = int(235 * (1.0 - t * 0.72))
        r = int(20 + 68 * t)
        g = int(14 + 26 * t)
        b = int(32 + 98 * t)
        for x in range(s):
            dx = abs(x - s / 2.0) / (s / 2.0)
            if dx > 1.0 - t * 0.35:
                continue
            px[x, y] = (r, g, b, alpha)
            if t > 0.35:
                pg[x, y] = (int(r * 1.3), int(g * 0.8), int(min(255, b * 1.4)), int(alpha * 0.65))
    return base, glow


def build_void_weaver_textures() -> None:
    atlas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    glow = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))

    def place(x: int, y: int, pair: tuple[Image.Image, Image.Image]) -> None:
        atlas.paste(pair[0], (x, y))
        glow.paste(pair[1], (x, y))

    # Row 0 (y=2..254)
    place(2, 2, build_mask_front(252))
    place(258, 2, build_hood_fabric(252))
    place(514, 2, build_chest_front(252))
    place(770, 2, build_pauldron(252))

    # Row 1 (y=258..510)
    place(2, 258, build_belt(252))
    place(258, 258, build_tasset(252))
    place(514, 258, build_arm_segment(252))
    place(770, 258, build_halo_iron(252))

    # Row 2 (y=514..766)
    place(2, 514, build_tattered_robe(252))
    place(258, 514, (make_beveled_plate(252, 252, OBS_DARK, OBS_LIGHT, OBS_DEEP, 410, 4), Image.new("RGBA", (252, 252), (0, 0, 0, 0))))
    place(514, 514, (make_beveled_plate(252, 252, PATINA_MID, PATINA_HI, PATINA_DARK, 411, 2), Image.new("RGBA", (252, 252), (0, 0, 0, 0))))
    place(770, 514, (make_beveled_plate(252, 252, BRONZE_MID, BRONZE_HI, BRONZE_DARK, 412, 2), Image.new("RGBA", (252, 252), (0, 0, 0, 0))))

    # Row 3 (y=770..1022) — 124x124 utility tiles
    place(2, 770, build_palm_spark(124))
    place(130, 770, build_amethyst_crystal(124))
    place(258, 770, build_smoke_swirl(124))
    place(386, 770, (make_beveled_plate(124, 124, SLATE_MID, SLATE_HI, SLATE_DARK, 413, 3), Image.new("RGBA", (124, 124), (0, 0, 0, 0))))

    atlas.save(ENTITY_DIR / "void_weaver.png")
    glow.save(ENTITY_DIR / "void_weaver_glow.png")


def build_portal_obsidian_shard(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Chiseled dark obsidian fracture stone with bevels, verdigris flecks, and glowing violet veins."""
    base = make_beveled_plate(s, s, OBS_DARK, OBS_LIGHT, OBS_DEEP, seed=511, cracks=5)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    rng = random.Random(5117)

    # Recessed slate fracture facets
    d.polygon([(22, 18), (s - 34, 24), (s - 18, s // 2), (s // 2 + 12, s - 24), (20, s - 40)],
              fill=OBS_MID, outline=OBS_DEEP)
    d.line([(22, 18), (s - 34, 24)], fill=OBS_HI, width=4)
    d.line([(22, 18), (20, s - 40)], fill=OBS_LIGHT, width=3)

    # Subtle verdigris mineral flecks matching Void Weaver armor
    for _ in range(9):
        fx = rng.randint(24, s - 44)
        fy = rng.randint(24, s - 44)
        fw = rng.randint(6, 16)
        fh = rng.randint(4, 12)
        d.rectangle([fx, fy, fx + fw, fy + fh], fill=PATINA_DARK)
        d.rectangle([fx + 1, fy + 1, fx + fw - 2, fy + max(2, fh // 2)], fill=PATINA_MID)

    # Glowing branching amethyst crack veins
    veins = [
        [(36, 52), (88, 92), (118, 146), (178, 174), (218, 212)],
        [(118, 146), (92, 198), (74, 226)],
        [(172, 42), (154, 108), (118, 146)],
    ]
    for pts in veins:
        for dr in (d, dg):
            dr.line(pts, fill=VIOLET_AURA, width=10)
            dr.line(pts, fill=VIOLET_MID, width=5)
            dr.line(pts, fill=VIOLET_BRIGHT, width=2)
    return base, glow


def build_seal_anchor_frame(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Oxidized verdigris-copper & bronze containment frame with carved violet rune channels."""
    base = make_beveled_plate(s, s, PATINA_DARK, PATINA_HI, OBS_DEEP, seed=512, cracks=2)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)

    draw_verdigris_frame(d, 6, 6, s - 7, s - 7, 18)
    d.rectangle([34, 34, s - 35, s - 35], fill=SLATE_DARK, outline=BRONZE_MID, width=8)
    d.rectangle([50, 50, s - 51, s - 51], fill=OBS_DARK, outline=PATINA_HI, width=4)

    # Carved diamond rune channel in center
    c = s // 2
    rune = [(c, 68), (c + 44, c), (c, s - 68), (c - 44, c)]
    inner = [(c, 92), (c + 24, c), (c, s - 92), (c - 24, c)]
    for dr in (d, dg):
        dr.polygon(rune, outline=VIOLET_AURA, width=8)
        dr.polygon(rune, outline=VIOLET_MID, width=4)
        dr.polygon(inner, fill=VIOLET_BRIGHT)
        dr.ellipse([c - 10, c - 10, c + 10, c + 10], fill=VIOLET_CORE)

    draw_square_rivet_plate(d, 38, 38, 16)
    draw_square_rivet_plate(d, s - 38, 38, 16)
    draw_square_rivet_plate(d, 38, s - 38, 16)
    draw_square_rivet_plate(d, s - 38, s - 38, 16)
    return base, glow


def build_smooth_amethyst_core(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Smooth faceted amethyst crystal core with rich internal refraction (no white stripe seams)."""
    base = Image.new("RGBA", (s, s), (0, 0, 0, 255))
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 255))
    px = base.load()
    pg = glow.load()
    c = (s - 1) / 2.0
    for y in range(s):
        ny = (y - c) / c
        for x in range(s):
            nx = (x - c) / c
            # Subtle diamond-faceted internal luminance without harsh polygon lines
            dist = math.hypot(nx * 0.95, ny * 0.72)
            facet = abs(nx) * 0.55 + abs(ny) * 0.45
            core = max(0.0, 1.0 - dist * 1.15)
            rim = max(0.0, min(1.0, (facet - 0.15) * 0.85))
            # Soft directional sheen across upper-left facet
            sheen = max(0.0, (0.35 - (nx + ny) * 0.45)) * 0.28
            t = max(0.0, min(1.0, core * 0.85 + sheen))

            r = int(58 + 168 * t + 30 * (t * t))
            g = int(18 + 94 * t + 118 * (t * t * t))
            b = int(112 + 132 * t + 11 * (1.0 - rim))
            r = max(0, min(255, r))
            g = max(0, min(255, g))
            b = max(0, min(255, b))
            px[x, y] = (r, g, b, 255)

            gt = max(0.0, min(1.0, core * 0.95 + sheen * 0.8))
            pg[x, y] = (
                int(min(255, 88 + 164 * gt)),
                int(min(255, 24 + 188 * (gt * gt))),
                int(min(255, 160 + 95 * gt)),
                int(max(80, min(255, 115 + 140 * gt))),
            )

    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    # Soft bevel ridge highlight along top-center diamond edge
    ridge = [(s // 2, 16), (s // 2 + 52, s // 2), (s // 2, s - 16), (s // 2 - 52, s // 2)]
    d.polygon(ridge, outline=VIOLET_BRIGHT, width=3)
    dg.polygon(ridge, outline=VIOLET_BRIGHT, width=2)
    return base, glow


def build_ground_fracture_sigil(s: int = 252) -> tuple[Image.Image, Image.Image]:
    """Soft radial ground fracture ring & violet void cracks (transparent exterior)."""
    base = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    px = base.load()
    pg = glow.load()
    c = (s - 1) / 2.0

    for y in range(s):
        dy = (y - c) / c
        for x in range(s):
            dx = (x - c) / c
            r = math.hypot(dx, dy)
            if r >= 0.99:
                continue
            ang = math.atan2(dy, dx)
            # Outer soft void pool + crisp thin inner rune ring
            pool = max(0.0, 1.0 - r * 1.04) ** 2.1
            ring1 = math.exp(-((r - 0.62) / 0.045) ** 2) * (0.72 + 0.28 * math.sin(ang * 6.0))
            ring2 = math.exp(-((r - 0.34) / 0.05) ** 2)
            val = max(0.0, min(1.0, pool * 0.58 + ring1 * 0.85 + ring2 * 0.92))
            if val <= 0.02:
                continue
            col_r = int(min(255, 84 + 150 * val))
            col_g = int(min(255, 20 + 115 * (val ** 1.6)))
            col_b = int(min(255, 160 + 95 * val))
            a = int(min(255, val * 235))
            px[x, y] = (col_r, col_g, col_b, a)
            pg[x, y] = (col_r, col_g, col_b, a)

    d = ImageDraw.Draw(base)
    dg = ImageDraw.Draw(glow)
    rng = random.Random(5149)
    for i in range(10):
        ang = (math.pi * 2.0 * i) / 10.0 + rng.uniform(-0.18, 0.18)
        pts = []
        rad = 18.0
        cur_ang = ang
        for step in range(5):
            pts.append((c + math.cos(cur_ang) * rad, c + math.sin(cur_ang) * rad))
            rad += rng.uniform(16.0, 23.0)
            cur_ang += rng.uniform(-0.22, 0.22)
        for step in range(len(pts) - 1):
            t = step / max(1, len(pts) - 1)
            alpha = int(225 * ((1.0 - t) ** 1.35))
            w_out = max(1, int(round(5 * (1.0 - t))))
            w_in = max(1, int(round(2 * (1.0 - t))))
            for dr in (d, dg):
                dr.line([pts[step], pts[step + 1]], fill=(192, 92, 255, alpha), width=w_out)
                if step < 3:
                    dr.line([pts[step], pts[step + 1]], fill=(248, 224, 255, alpha), width=w_in)
    return base, glow


def build_void_crack_portal_textures() -> None:
    """512x512 Void Crack Portal atlas matching Void Weaver's obsidian/verdigris/amethyst palette."""
    base = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
    glow = Image.new("RGBA", (512, 512), (0, 0, 0, 0))

    def place(x: int, y: int, pair: tuple[Image.Image, Image.Image]) -> None:
        base.paste(pair[0], (x, y))
        glow.paste(pair[1], (x, y))

    # Top-left (2..254, 2..254): obsidian fracture shards with violet veins & patina flecks
    place(2, 2, build_portal_obsidian_shard(252))
    # Top-right (258..510, 2..254): verdigris-copper & bronze seal anchor frame
    place(258, 2, build_seal_anchor_frame(252))
    # Bottom-left (2..254, 258..510): smooth faceted amethyst seal core
    place(2, 258, build_smooth_amethyst_core(252))
    # Bottom-right (258..510, 258..510): radial ground fracture energy sigil
    place(258, 258, build_ground_fracture_sigil(252))

    base.save(ENTITY_DIR / "void_crack_portal.png")
    glow.save(ENTITY_DIR / "void_crack_portal_glow.png")


if __name__ == "__main__":
    ENTITY_DIR.mkdir(parents=True, exist_ok=True)
    build_void_weaver_textures()
    build_void_crack_portal_textures()
    print("Generated Void Weaver (1024x1024) and Void Crack Portal (512x512) textures.")
