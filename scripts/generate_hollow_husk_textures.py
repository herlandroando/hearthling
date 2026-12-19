"""
Generates detailed 1024x1024 sculpted chibi textures for Hollow Husk & Hollow Mystic
matching the concept art reference:
  - src/main/resources/assets/hearthling/textures/entity/hollow_husk.png
  - src/main/resources/assets/hearthling/textures/entity/hollow_husk_glow.png
  - src/main/resources/assets/hearthling/textures/entity/hollow_husk_vine.png
"""
from __future__ import annotations

import math
import random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "src" / "main" / "resources" / "assets" / "hearthling" / "textures" / "entity"
OUT_MAIN = OUT_DIR / "hollow_husk.png"
OUT_GLOW = OUT_DIR / "hollow_husk_glow.png"
OUT_VINE = OUT_DIR / "hollow_husk_vine.png"


def lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * max(0.0, min(1.0, t))


def lerp_rgb(c1, c2, t: float):
    t = max(0.0, min(1.0, t))
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
    )


def make_vertical_gradient(w: int, h: int, stops):
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        t = y / max(1, h - 1)
        c = stops[-1][1]
        for i in range(len(stops) - 1):
            p0, c0 = stops[i]
            p1, c1 = stops[i + 1]
            if p0 <= t <= p1:
                lt = (t - p0) / max(1e-6, p1 - p0)
                rgb = lerp_rgb(c0, c1, lt)
                a0 = c0[3] if len(c0) == 4 else 255
                a1 = c1[3] if len(c1) == 4 else 255
                c = (rgb[0], rgb[1], rgb[2], int(round(lerp(a0, a1, lt))))
                break
        if len(c) == 3:
            c = (c[0], c[1], c[2], 255)
        for x in range(w):
            px[x, y] = c
    return img


def paste_aa(atlas: Image.Image, tile_2x: Image.Image, x: int, y: int, w: int, h: int):
    resized = tile_2x.resize((w, h), Image.Resampling.LANCZOS)
    atlas.paste(resized, (x, y))


def harden_cutout_alpha(img: Image.Image, threshold: int = 110) -> Image.Image:
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            px[x, y] = (r, g, b, 255) if a >= threshold else (0, 0, 0, 0)
    return out


def composite_draw(img: Image.Image, draw_fn) -> Image.Image:
    ov = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(ov)
    draw_fn(d)
    return Image.alpha_composite(img, ov)


def draw_stone_cracks(d: ImageDraw.ImageDraw, polylines, dark_col=(36, 33, 39, 235), hi_col=(148, 146, 154, 150), width=4):
    for pts in polylines:
        d.line([(p[0] + 2, p[1] + 2) for p in pts], fill=hi_col, width=max(1, width // 2))
        d.line(pts, fill=dark_col, width=width)


def draw_stone_skin_base(w=512, h=512, seed=42):
    """Weathered grey stone chibi face base with subtle cracks & moss flecks."""
    rng = random.Random(seed)
    img = make_vertical_gradient(w, h, [
        (0.00, (92, 88, 96, 255)),
        (0.20, (124, 120, 128, 255)),
        (0.55, (132, 128, 136, 255)),
        (0.88, (112, 108, 116, 255)),
        (1.00, (86, 82, 90, 255)),
    ])

    def _stone_detail(d):
        # Side & chin stone bevel shading
        for i in range(54):
            a = int(52 * ((1.0 - i / 54.0) ** 1.7))
            d.line([(i, 0), (i, h)], fill=(48, 44, 52, a))
            d.line([(w - 1 - i, 0), (w - 1 - i, h)], fill=(48, 44, 52, a))
        # Subtle stone speckles
        for _ in range(180):
            sx = rng.randint(10, w - 10)
            sy = rng.randint(10, h - 10)
            sr = rng.randint(2, 6)
            c = rng.choice([(98, 94, 102, 90), (152, 148, 156, 80), (72, 68, 76, 95)])
            d.ellipse([sx - sr, sy - sr, sx + sr, sy + sr], fill=c)

        # Jagged stone fissures across forehead, bridge, and cheeks
        cracks = [
            [(248, 42), (256, 96), (242, 142), (262, 186), (238, 224)],
            [(256, 96), (284, 126), (304, 140)],
            [(242, 142), (210, 168), (192, 184)],
            [(76, 178), (94, 218), (82, 248)],
            [(434, 260), (414, 304), (424, 344)],
            [(102, 376), (126, 426), (118, 472)],
            [(404, 390), (382, 438), (398, 480)],
        ]
        draw_stone_cracks(d, cracks, dark_col=(36, 33, 39, 230), hi_col=(166, 162, 170, 125), width=5)

        # Tiny weathered moss flecks along upper brow & lower jaw corner
        for (mx, my, mr) in [(66, 56, 14), (82, 68, 10), (448, 84, 12), (46, 438, 11)]:
            d.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill=(78, 102, 48, 145))

    return composite_draw(img, _stone_detail)


def draw_husk_eye(img: Image.Image, glow_img: Image.Image,
                  cx: int, cy: int, rx: int, ry: int, side: int,
                  glowing: bool, aggro: bool = False):
    """
    Asymmetric Husk eyes matching reference art:
    - Viewer's left (side=-1, Husk's right eye): hollow dimmed dark violet socket
    - Viewer's right (side=+1, Husk's left eye): intensely glowing violet eye + downward glowing crack!
    """
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow_img, "RGBA")

    # Deep recessed stone eye socket
    d.ellipse([cx - rx - 8, cy - ry - 8, cx + rx + 8, cy + ry + 8], fill=(38, 34, 42, 255))
    d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=(18, 13, 24, 255))

    irx = int(rx * 0.78)
    iry = int(ry * 0.84)
    iris_layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ipx = iris_layer.load()
    gpx = glow_img.load()

    for y in range(max(0, cy - iry), min(img.height, cy + iry + 1)):
        dy = (y - cy) / max(1, iry)
        for x in range(max(0, cx - irx), min(img.width, cx + irx + 1)):
            dx = (x - cx) / max(1, irx)
            r2 = dx * dx + dy * dy
            if r2 <= 1.0:
                r = math.sqrt(r2)
                if glowing:
                    # Intense glowing violet eye with white-lavender core
                    core = max(0.0, 1.0 - r * 1.15)
                    col = lerp_rgb((118, 42, 198), (222, 146, 255), 1.0 - r * 0.65)
                    if r < 0.42:
                        col = lerp_rgb(col, (255, 242, 255), (0.42 - r) / 0.42 * 0.92)
                    ipx[x, y] = (col[0], col[1], col[2], 255)
                    g_val = lerp_rgb((145, 58, 225), (255, 228, 255), core)
                    gpx[x, y] = (g_val[0], g_val[1], g_val[2], 255)
                else:
                    # Hollow dimmed purple ember eye
                    col = lerp_rgb((46, 18, 72), (104, 44, 152), max(0.0, 1.0 - r * 0.95))
                    ipx[x, y] = (col[0], col[1], col[2], 255)
                    gpx[x, y] = (int(col[0] * 0.65), int(col[1] * 0.55), int(col[2] * 0.72), 255)

    img.alpha_composite(iris_layer)
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow_img, "RGBA")

    if glowing:
        # Sharp white-violet star glint
        d.ellipse([cx - 12, cy - 12, cx + 12, cy + 12], fill=(255, 245, 255, 255))
        gd.ellipse([cx - 14, cy - 14, cx + 14, cy + 14], fill=(255, 245, 255, 255))
        # Jagged glowing purple fissure running down below the glowing left eye!
        crack_pts = [(cx + 4, cy + ry - 4), (cx - 10, cy + ry + 34), (cx + 8, cy + ry + 68), (cx - 4, cy + ry + 98)]
        d.line(crack_pts, fill=(192, 92, 255, 255), width=7)
        d.line(crack_pts, fill=(248, 206, 255, 255), width=3)
        gd.line(crack_pts, fill=(215, 118, 255, 255), width=7)
        gd.line(crack_pts, fill=(255, 228, 255, 255), width=3)

    # Heavy weary dark upper lid/lash
    lid_drop = 14 if aggro else 6
    d.arc([cx - rx - 6, cy - ry - 4 + lid_drop, cx + rx + 6, cy + ry], 190, 350, fill=(28, 24, 32, 255), width=16)
    d.arc([cx - rx + 4, cy - ry + 6, cx + rx - 4, cy + ry + 4], 20, 160, fill=(44, 38, 48, 220), width=6)


def draw_husk_face_tile(aggro: bool = False):
    S = 512
    img = draw_stone_skin_base(S, S, seed=108 if aggro else 101)
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))

    lx, rx_c = 148, 364
    ey = 296
    erx, ery = 66, 62

    draw_husk_eye(img, glow, lx, ey, erx, ery, -1, glowing=False, aggro=aggro)
    draw_husk_eye(img, glow, rx_c, ey, erx, ery, +1, glowing=True, aggro=aggro)

    d = ImageDraw.Draw(img, "RGBA")
    # Sad / weary angled stone eyebrows (or fierce when aggro)
    if aggro:
        d.line([(lx - 48, ey - 92), (lx + 42, ey - 70)], fill=(46, 40, 48, 255), width=12)
        d.line([(rx_c - 42, ey - 70), (rx_c + 48, ey - 92)], fill=(46, 40, 48, 255), width=12)
    else:
        d.line([(lx - 48, ey - 72), (lx + 38, ey - 94)], fill=(52, 46, 54, 240), width=11)
        d.line([(rx_c - 38, ey - 94), (rx_c + 48, ey - 72)], fill=(52, 46, 54, 240), width=11)

    # Small downward sad/blank frown mouth
    d.arc([224, 396, 288, 428], 195, 345, fill=(38, 34, 40, 255), width=8)
    return img, glow


def draw_husk_hair_solid(w=128, h=128, with_moss=False):
    img = make_vertical_gradient(w, h, [
        (0.00, (56, 47, 39, 255)),
        (0.32, (74, 62, 50, 255)),
        (0.72, (58, 48, 39, 255)),
        (1.00, (42, 35, 29, 255)),
    ])
    img = composite_draw(img, lambda d: [
        (d.line([(x, 0), (x, h)], fill=(34, 28, 24, 110), width=4),
         d.line([(x + 6, 12), (x + 6, h - 18)], fill=(96, 82, 66, 70), width=2))
        for x in range(6, w, 16)
    ])
    if with_moss:
        moss = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        md = ImageDraw.Draw(moss, "RGBA")
        for (mx, my, mr) in [(22, 34, 16), (38, 42, 13), (92, 68, 17), (104, 56, 12), (60, 22, 11)]:
            md.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill=(74, 98, 42, 235))
            md.ellipse([mx - int(mr * 0.6), my - int(mr * 0.6) - 2,
                        mx + int(mr * 0.6), my + int(mr * 0.6) - 2], fill=(104, 132, 56, 225))
        moss = moss.filter(ImageFilter.GaussianBlur(radius=0.8))
        img = Image.alpha_composite(img, moss)
    return img


def draw_husk_hair_strand(w=128, h=128, style="dark"):
    S = 256
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = img.load()

    for y in range(S):
        vt = y / (S - 1)
        if style == "sprout":
            # Thin woody stem splitting into small leaves near top/middle
            half_w = 0.22 * (1.0 - vt * 0.55)
            center_x = 0.5 + math.sin(vt * math.pi * 1.3) * 0.14
        else:
            if vt < 0.62:
                half_w = 0.46 - vt * 0.08
            else:
                tt = (vt - 0.62) / 0.38
                half_w = 0.41 * ((1.0 - tt) ** 0.72)
            center_x = 0.5

        for x in range(S):
            u = x / (S - 1)
            dist = abs(u - center_x)
            if dist <= half_w:
                edge = dist / max(1e-5, half_w)
                rib = math.sin(u * math.pi * 5.0) * 0.07
                if style == "sprout":
                    base = lerp_rgb((82, 66, 46), (104, 128, 52), vt ** 0.85)
                elif style == "twintail":
                    base = lerp_rgb((74, 62, 50), (54, 46, 38), vt * 0.65)
                    if vt > 0.68:
                        ot = (vt - 0.68) / 0.32
                        base = lerp_rgb(base, (78, 102, 44), ot * 0.72)
                elif style == "inner":
                    base = lerp_rgb((52, 43, 36), (68, 86, 40), vt * 0.55)
                else:
                    base = lerp_rgb((66, 56, 46), (44, 37, 32), vt * 0.55)

                if edge > 0.76:
                    base = lerp_rgb(base, (28, 24, 24), (edge - 0.76) / 0.24 * 0.60)
                if rib > 0:
                    base = lerp_rgb(base, (124, 108, 88), rib * 0.40)
                px[x, y] = (base[0], base[1], base[2], 255)

    if style == "sprout":
        d = ImageDraw.Draw(img, "RGBA")
        d.polygon([(128, 84), (72, 44), (42, 74), (108, 106)], fill=(96, 128, 48, 255), outline=(48, 66, 26, 255))
        d.polygon([(128, 92), (186, 50), (214, 80), (146, 114)], fill=(110, 144, 54, 255), outline=(48, 66, 26, 255))

    return harden_cutout_alpha(img.resize((w, h), Image.Resampling.LANCZOS), 115)


def draw_moss_tuft(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.0, (98, 128, 52, 255)),
        (0.55, (74, 100, 40, 255)),
        (1.0, (50, 68, 28, 255)),
    ])
    img = composite_draw(img, lambda d: (
        [d.ellipse([x - r, y - r, x + r, y + r], fill=(86, 114, 44, 145))
         for (x, y, r) in [(24, 26, 22), (66, 22, 24), (102, 42, 20), (42, 68, 24), (84, 82, 22), (24, 96, 18)]],
        [d.ellipse([x - int(r * 0.5), y - int(r * 0.5) - 3, x + int(r * 0.5), y + int(r * 0.5) - 3],
                   fill=(118, 148, 64, 130))
         for (x, y, r) in [(24, 26, 22), (66, 22, 24), (102, 42, 20), (42, 68, 24), (84, 82, 22), (24, 96, 18)]],
    ))
    return img.filter(ImageFilter.GaussianBlur(radius=0.8))


def draw_husk_apron_bib(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (92, 126, 52, 255)),
        (0.55, (72, 102, 42, 255)),
        (1.00, (52, 76, 32, 255)),
    ])
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    d.rectangle([6, 6, w - 7, h - 7], outline=(40, 60, 24, 255), width=4)
    for bx in (26, w - 26):
        d.ellipse([bx - 8, 14, bx + 8, 30], fill=(166, 114, 64, 255), outline=(74, 48, 26, 255), width=3)
    px0, py0, px1, py1 = 42, 80, w - 42, h - 22
    d.rounded_rectangle([px0, py0, px1, py1], radius=10, fill=(64, 92, 38, 255), outline=(38, 56, 24, 255), width=4)
    # Branching purple corruption veins crawling across the overalls bib!
    veins = [
        [(96, h - 2), (92, h - 38), (112, h - 78), (98, h - 122), (114, 42)],
        [(92, h - 38), (64, h - 66), (48, h - 98)],
        [(112, h - 78), (144, h - 102), (160, h - 124)],
    ]
    for pts in veins:
        d.line(pts, fill=(38, 22, 52, 245), width=6)
        d.line(pts, fill=(138, 64, 204, 215), width=2)
        gd.line(pts, fill=(110, 42, 175, 165), width=2)
    return img, glow


def draw_husk_tattered_skirt(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (84, 116, 48, 255)),
        (0.65, (64, 94, 38, 255)),
        (1.00, (46, 68, 28, 255)),
    ])
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    img = composite_draw(img, lambda d: [
        (d.line([(fx, 0), (fx, h)], fill=(38, 58, 24, 95), width=10),
         d.line([(fx + 10, 0), (fx + 10, h)], fill=(104, 138, 60, 55), width=7))
        for fx in (44, 96, 148)
    ])
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    # Branching dark purple corruption roots spreading down skirt
    roots = [
        [(62, 4), (58, 52), (44, 102), (52, 152)],
        [(58, 52), (82, 86), (92, 134)],
        [(136, 6), (128, 60), (144, 118), (132, 158)],
    ]
    for pts in roots:
        d.line(pts, fill=(36, 20, 48, 245), width=6)
        d.line(pts, fill=(132, 60, 198, 210), width=2)
        gd.line(pts, fill=(108, 42, 172, 160), width=2)

    # Jagged tattered hem (alpha cutout!)
    px = img.load()
    gpx = glow.load()
    for x in range(w):
        tooth = abs(((x * 7) % 32) - 16) + ((x * 13) % 9)
        cut_y = h - 6 - int(tooth * 1.1)
        for y in range(cut_y, h):
            px[x, y] = (0, 0, 0, 0)
            gpx[x, y] = (0, 0, 0, 0)
        if cut_y - 3 >= 0:
            for y in range(cut_y - 3, cut_y):
                px[x, y] = (34, 48, 22, 255)
    return harden_cutout_alpha(img, 128), glow


def draw_husk_pleated_underskirt(w=128, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (56, 46, 64, 255)),
        (0.65, (44, 36, 52, 255)),
        (1.00, (32, 26, 40, 255)),
    ])
    img = composite_draw(img, lambda d: (
        [d.rectangle([x, 0, x + 12, h], fill=(24, 18, 30, 125)) for x in (0, 32, 64, 96)],
        [d.rectangle([x + 12, 0, x + 22, h], fill=(78, 64, 90, 80)) for x in (0, 32, 64, 96)],
    ))
    px = img.load()
    for x in range(w):
        tooth = abs(((x * 9) % 24) - 12)
        cut_y = h - 4 - int(tooth * 1.3)
        for y in range(cut_y, h):
            px[x, y] = (0, 0, 0, 0)
    return harden_cutout_alpha(img, 128)


def draw_amethyst_crystal(w=128, h=128):
    img = Image.new("RGBA", (w, h), (104, 38, 198, 255))
    glow = Image.new("RGBA", (w, h), (156, 76, 248, 255))
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    d.polygon([(64, 4), (122, 64), (64, 124), (6, 64)], fill=(154, 76, 246, 255), outline=(66, 20, 134, 255))
    d.polygon([(64, 16), (104, 64), (64, 112), (24, 64)], fill=(198, 124, 255, 255))
    d.polygon([(64, 16), (64, 64), (24, 64)], fill=(232, 182, 255, 255))
    d.polygon([(64, 34), (82, 54), (64, 74), (46, 54)], fill=(255, 244, 255, 255))
    gd.polygon([(64, 8), (118, 64), (64, 120), (10, 64)], fill=(214, 136, 255, 255))
    gd.polygon([(64, 28), (92, 58), (64, 88), (36, 58)], fill=(255, 238, 255, 255))
    return img, glow


def draw_tarnished_copper_bracer(w=128, h=128):
    """Oxidized copper + verdigris patina cuffs matching the concept image."""
    img = make_vertical_gradient(w, h, [
        (0.00, (148, 92, 56, 255)),
        (0.24, (188, 122, 74, 255)),
        (0.45, (112, 146, 126, 255)),  # verdigris patina band
        (0.75, (142, 86, 50, 255)),
        (1.00, (96, 56, 34, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([3, 3, w - 4, h - 4], outline=(68, 42, 26, 235), width=4)
    d.line([(8, 26), (w - 8, 26)], fill=(228, 172, 122, 185), width=4)
    d.line([(8, 56), (w - 8, 56)], fill=(86, 124, 106, 210), width=6)
    return img


def draw_cracked_stone_limb(w=192, h=192, seed=21):
    rng = random.Random(seed)
    img = make_vertical_gradient(w, h, [
        (0.00, (124, 120, 128, 255)),
        (0.45, (104, 100, 108, 255)),
        (1.00, (78, 74, 82, 255)),
    ])

    def _detail(d):
        for _ in range(90):
            sx, sy = rng.randint(6, w - 6), rng.randint(6, h - 6)
            sr = rng.randint(2, 4)
            d.ellipse([sx - sr, sy - sr, sx + sr, sy + sr], fill=rng.choice([(74, 70, 78, 95), (144, 140, 148, 75)]))
        cracks = [
            [(34, 12), (48, 52), (38, 92), (62, 134), (48, 176)],
            [(138, 24), (122, 68), (142, 114), (126, 158)],
            [(48, 52), (84, 68), (108, 60)],
        ]
        draw_stone_cracks(d, cracks, dark_col=(36, 33, 40, 235), hi_col=(154, 150, 158, 125), width=4)
        d.ellipse([12, 14, 34, 34], fill=(80, 108, 44, 170))
        d.ellipse([142, 138, 170, 162], fill=(74, 102, 40, 165))

    return composite_draw(img, _detail)


def draw_mossy_boot(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (98, 72, 52, 255)),
        (0.48, (78, 56, 40, 255)),
        (1.00, (54, 38, 28, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(0, 32), (w, 32)], fill=(38, 26, 18, 255), width=5)
    for ly in (72, 108, 142):
        d.line([(w // 2 - 22, ly), (w // 2 + 22, ly)], fill=(122, 92, 68, 175), width=6)
    # Moss patches on boots
    for (mx, my, mr) in [(44, 52, 18), (144, 126, 20), (88, 162, 18)]:
        d.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill=(82, 110, 44, 215))
        d.ellipse([mx - mr // 2, my - mr // 2 - 2, mx + mr // 2, my + mr // 2 - 2], fill=(110, 142, 58, 205))
    return img


def draw_mossy_boot_sole(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (90, 68, 50, 255)),
        (0.55, (64, 48, 36, 255)),
        (0.74, (44, 36, 32, 255)),
        (1.00, (30, 24, 22, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.ellipse([24, 18, 68, 54], fill=(82, 110, 44, 200))
    d.line([(0, int(h * 0.74)), (w, int(h * 0.74))], fill=(26, 20, 18, 255), width=6)
    return img


def draw_staff_wood(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (74, 56, 48, 255)),
        (0.50, (58, 44, 40, 255)),
        (1.00, (42, 32, 30, 255)),
    ])
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    pts = [(64, 4), (56, 38), (72, 74), (58, 108), (64, 124)]
    d.line(pts, fill=(32, 18, 44, 255), width=7)
    d.line(pts, fill=(164, 82, 238, 230), width=3)
    gd.line(pts, fill=(182, 92, 255, 220), width=3)
    return img, glow


def draw_corrupted_vine_ribbon(w=128, h=128):
    S = 256
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    pts = []
    for i in range(17):
        t = i / 16.0
        pts.append((S * 0.5 + math.sin(t * math.pi * 2.0) * 26, t * S))
    d.line(pts, fill=(44, 30, 56, 255), width=20)
    d.line(pts, fill=(118, 62, 168, 235), width=7)
    gd.line(pts, fill=(138, 72, 198, 175), width=5)
    for (lx, ly, side) in [(96, 48, -1), (168, 96, 1), (92, 152, -1), (166, 208, 1)]:
        tip_x = lx + side * 38
        tip_y = ly + 16
        d.polygon([(lx - side * 10, ly), (lx + side * 12, ly - 18), (tip_x, tip_y), (lx + side * 8, ly + 18)],
                  fill=(74, 102, 42, 255), outline=(36, 52, 22, 255))
    return harden_cutout_alpha(img.resize((w, h), Image.Resampling.LANCZOS), 115), glow.resize((w, h), Image.Resampling.LANCZOS)


def draw_world_vine_texture():
    """64x64 Shadow-Vine Rope texture used for 3D grapple & yank tendrils."""
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    for y in range(64):
        cx = 32 + int(math.sin(y * 0.25) * 4)
        d.rectangle([cx - 6, y, cx + 6, y], fill=(42, 28, 52, 255))
        d.rectangle([cx - 3, y, cx + 3, y], fill=(74, 98, 44, 255))
        if y % 6 in (1, 2):
            d.rectangle([cx - 1, y, cx + 1, y], fill=(182, 104, 255, 255))
    for ly, side in [(10, -1), (26, 1), (42, -1), (56, 1)]:
        bx = 32 + side * 6
        d.polygon([(bx, ly), (bx + side * 12, ly - 5), (bx + side * 16, ly + 2), (bx + side * 6, ly + 6)],
                  fill=(84, 114, 48, 255), outline=(34, 48, 22, 255))
    return harden_cutout_alpha(img, 115)


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    atlas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    glow = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))

    # Row 0: Base stone skin + Default / Aggro faces
    paste_aa(atlas, draw_stone_skin_base(512, 512, seed=7), 0, 0, 256, 256)
    for aggro, (ux, uy) in [(False, (256, 0)), (True, (512, 0))]:
        e_col, e_glow = draw_husk_face_tile(aggro=aggro)
        paste_aa(atlas, e_col, ux, uy, 256, 256)
        paste_aa(glow, e_glow, ux, uy, 256, 256)

    # Row 1 right half: side stone, hair, moss tuft, twin-tails, sprout
    side_stone = make_vertical_gradient(128, 128, [
        (0.0, (108, 104, 112, 255)),
        (0.5, (92, 88, 96, 255)),
        (1.0, (74, 70, 78, 255)),
    ])
    sd = ImageDraw.Draw(side_stone, "RGBA")
    draw_stone_cracks(sd, [[(28, 14), (42, 54), (32, 98)], [(88, 32), (76, 78), (94, 114)]], width=3)
    atlas.paste(side_stone, (512, 256))
    atlas.paste(draw_husk_hair_solid(128, 128, with_moss=False), (640, 256))
    atlas.paste(draw_husk_hair_solid(128, 128, with_moss=True), (768, 256))
    atlas.paste(draw_moss_tuft(128, 128), (896, 256))

    atlas.paste(draw_husk_hair_strand(128, 128, "dark"), (512, 384))
    atlas.paste(draw_husk_hair_strand(128, 128, "twintail"), (640, 384))
    atlas.paste(draw_husk_hair_strand(128, 128, "inner"), (768, 384))
    atlas.paste(draw_husk_hair_strand(128, 128, "sprout"), (896, 384))

    # Row 2: Apron bib, tattered skirt, pleated dark underskirt, tunic, crystal, copper, belt, staff, vine, hairpin, strap
    bib_col, bib_glow = draw_husk_apron_bib(192, 192)
    atlas.paste(bib_col, (0, 512))
    glow.paste(bib_glow, (0, 512))

    skirt_col, skirt_glow = draw_husk_tattered_skirt(192, 192)
    atlas.paste(skirt_col, (192, 512))
    glow.paste(skirt_glow, (192, 512))

    atlas.paste(draw_husk_pleated_underskirt(128, 192), (384, 512))

    tunic = make_vertical_gradient(128, 128, [
        (0.0, (60, 56, 62, 255)),
        (1.0, (42, 39, 44, 255)),
    ])
    td = ImageDraw.Draw(tunic, "RGBA")
    draw_stone_cracks(td, [[(22, 18), (38, 66), (28, 108)]], width=3)
    atlas.paste(tunic, (512, 512))

    gem_col, gem_glow = draw_amethyst_crystal(128, 128)
    atlas.paste(gem_col, (640, 512))
    glow.paste(gem_glow, (640, 512))

    atlas.paste(draw_tarnished_copper_bracer(128, 128), (768, 512))

    belt = make_vertical_gradient(128, 128, [
        (0.0, (112, 72, 42, 255)),
        (1.0, (74, 46, 26, 255)),
    ])
    bd = ImageDraw.Draw(belt, "RGBA")
    bd.rectangle([4, 4, 123, 123], outline=(52, 32, 18, 240), width=4)
    bd.rounded_rectangle([48, 48, 80, 80], radius=4, outline=(188, 134, 72, 255), width=5)
    atlas.paste(belt, (896, 512))

    staff_col, staff_glow = draw_staff_wood(128, 128)
    atlas.paste(staff_col, (512, 640))
    glow.paste(staff_glow, (512, 640))

    vine_col, vine_glow = draw_corrupted_vine_ribbon(128, 128)
    atlas.paste(vine_col, (640, 640))
    glow.paste(vine_glow, (640, 640))

    atlas.paste(draw_tarnished_copper_bracer(128, 128), (768, 640))

    strap = make_vertical_gradient(128, 128, [
        (0.0, (82, 114, 46, 255)),
        (1.0, (54, 78, 30, 255)),
    ])
    atlas.paste(strap, (896, 640))

    # Row 3: Cracked stone limbs, joint cap, stone hand, mossy boots
    atlas.paste(draw_cracked_stone_limb(192, 192, seed=21), (0, 768))
    atlas.paste(draw_cracked_stone_limb(128, 128, seed=22), (192, 768))
    atlas.paste(draw_cracked_stone_limb(128, 128, seed=23), (320, 768))
    atlas.paste(draw_mossy_boot(192, 192), (448, 768))
    atlas.paste(draw_mossy_boot_sole(192, 192), (640, 768))

    atlas.save(OUT_MAIN)
    glow.save(OUT_GLOW)
    draw_world_vine_texture().save(OUT_VINE)
    print(f"Generated {OUT_MAIN}, {OUT_GLOW}, and {OUT_VINE}")


if __name__ == "__main__":
    main()
