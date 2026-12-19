"""
Generates smooth cel-shaded 1024x1024 anime textures for the sculpted chibi Earthling model:
  - src/main/resources/assets/astralreveal/textures/entity/earthling.png
  - src/main/resources/assets/astralreveal/textures/entity/earthling_glow.png

All 5 facial expression tiles are full opaque 256x256 cel-shaded faces (skin + bangs shadow +
soft rosy blush + anti-aliased anime eyes & mouth) so they render cleanly under Minecraft's
entityCutoutNoCull shader with zero alpha-fringe artifacts. Feathered hair & vine cards use
crisp binary cutout masks for sharp anime tips.
"""

from pathlib import Path
import math
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "src" / "main" / "resources" / "assets" / "astralreveal" / "textures" / "entity"
OUT_MAIN = OUT_DIR / "earthling.png"
OUT_GLOW = OUT_DIR / "earthling_glow.png"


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
    """Ensures crisp alpha-cutout edges for Minecraft entityCutoutNoCull (0 or 255)."""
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


def draw_face_base_skin(w=512, h=512):
    """Smooth warm peach anime face base (2x supersampled 512x512) with soft forehead bangs shadow."""
    img = make_vertical_gradient(w, h, [
        (0.00, (226, 184, 164, 255)),  # soft shadow under bangs
        (0.18, (246, 214, 196, 255)),
        (0.36, (254, 231, 215, 255)),  # bright soft anime skin
        (0.84, (252, 224, 206, 255)),
        (1.00, (238, 202, 184, 255)),  # subtle chin shading
    ])
    def _shade(d):
        for i in range(52):
            a = int(38 * ((1.0 - i / 52.0) ** 1.8))
            d.line([(i, 0), (i, h)], fill=(188, 138, 122, a))
            d.line([(w - 1 - i, 0), (w - 1 - i, h)], fill=(188, 138, 122, a))
        d.ellipse([w // 2 - 4, int(h * 0.69) - 2, w // 2 + 4, int(h * 0.69) + 4], fill=(214, 162, 144, 115))
    return composite_draw(img, _shade)


def draw_blush(img: Image.Image, cx: int, cy: int, rx: int, ry: int, strength: float = 1.0):
    blush = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(blush, "RGBA")
    a = int(125 * strength)
    d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=(255, 132, 134, a))
    blush = blush.filter(ImageFilter.GaussianBlur(radius=16))
    img.alpha_composite(blush)
    d2 = ImageDraw.Draw(img, "RGBA")
    ha = int(95 * strength)
    for dx in (-15, 0, 15):
        d2.line([(cx + dx - 4, cy + 7), (cx + dx + 4, cy - 7)], fill=(242, 108, 116, ha), width=3)


def draw_anime_eye(img: Image.Image, glow_img: Image.Image,
                   cx: int, cy: int, rx: int, ry: int, side: int,
                   sleepy: bool = False, confused_small: bool = False):
    """Luminous purple chibi anime eye (almond-arched upper lash, rich violet gradient iris, bright catchlights)."""
    d = ImageDraw.Draw(img, "RGBA")

    # Sclera (warm white)
    d.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=(252, 248, 255, 255))
    # Soft lavender upper sclera shadow
    d.pieslice([cx - rx, cy - ry, cx + rx, cy + ry], 195, 345, fill=(208, 194, 224, 140))

    # Iris (generous vertical fill like Image 1 & Image 2)
    irx = int(rx * (0.68 if confused_small else 0.80))
    iry = int(ry * (0.76 if confused_small else 0.90))
    icy = cy + int(ry * 0.04)

    iris_layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ipx = iris_layer.load()
    gpx = glow_img.load()

    y0 = max(0, icy - iry)
    y1 = min(img.height - 1, icy + iry)
    x0 = max(0, cx - irx)
    x1 = min(img.width - 1, cx + irx)

    for y in range(y0, y1 + 1):
        dy = (y - icy) / max(1, iry)
        for x in range(x0, x1 + 1):
            dx = (x - cx) / max(1, irx)
            r2 = dx * dx + dy * dy
            if r2 <= 1.0:
                r = math.sqrt(r2)
                vt = (dy + 1.0) * 0.5
                if vt < 0.36:
                    col = lerp_rgb((54, 20, 102), (120, 48, 204), vt / 0.36)
                elif vt < 0.70:
                    col = lerp_rgb((120, 48, 204), (182, 100, 250), (vt - 0.36) / 0.34)
                else:
                    col = lerp_rgb((182, 100, 250), (240, 194, 255), (vt - 0.70) / 0.30)
                if r > 0.82:
                    rim_t = (r - 0.82) / 0.18
                    col = lerp_rgb(col, (42, 16, 76), rim_t * 0.85)
                # Deep violet pupil
                pr2 = (dx / 0.36) ** 2 + ((dy - 0.02) / 0.40) ** 2
                if pr2 < 1.0:
                    col = lerp_rgb(col, (44, 14, 84), min(1.0, (1.0 - pr2) * 1.35))
                # Glowing lower lavender crescent
                c_dy = (dy - 0.45) / 0.34
                if dx * dx * 1.35 + c_dy * c_dy < 0.58:
                    col = lerp_rgb(col, (248, 218, 255), 0.75)
                    if not sleepy or dy > -0.10:
                        g_mul = 0.62 if sleepy else 1.0
                        gpx[x, y] = (int(225 * g_mul), int(155 * g_mul), int(255 * g_mul), 255)
                elif vt > 0.34 and r < 0.84 and (not sleepy or dy > -0.10):
                    g_mul = 0.40 if sleepy else 0.72
                    gpx[x, y] = (int(155 * g_mul), int(85 * g_mul), int(230 * g_mul), 255)

                ipx[x, y] = (col[0], col[1], col[2], 255)

    img.alpha_composite(iris_layer)

    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow_img, "RGBA")

    # Crisp anime white specular catchlights
    hl1_x = cx - int(irx * 0.35)
    hl1_y = icy - int(iry * 0.34)
    hl1_r = max(4, int(irx * 0.27))
    if not sleepy:
        d.ellipse([hl1_x - hl1_r, hl1_y - hl1_r, hl1_x + hl1_r, hl1_y + hl1_r], fill=(255, 255, 255, 255))
        gd.ellipse([hl1_x - hl1_r, hl1_y - hl1_r, hl1_x + hl1_r, hl1_y + hl1_r], fill=(255, 238, 255, 255))
    hl2_x = cx + int(irx * 0.36)
    hl2_y = icy + int(iry * 0.32)
    hl2_r = max(3, int(irx * 0.14))
    d.ellipse([hl2_x - hl2_r, hl2_y - hl2_r, hl2_x + hl2_r, hl2_y + hl2_r], fill=(255, 248, 255, 240))
    gd.ellipse([hl2_x - hl2_r, hl2_y - hl2_r, hl2_x + hl2_r, hl2_y + hl2_r], fill=(242, 214, 255, 255))

    if sleepy:
        lid_y = cy - int(ry * 0.06)
        d.rectangle([cx - rx - 6, cy - ry - 8, cx + rx + 6, lid_y], fill=(250, 224, 207, 255))
        gd.rectangle([cx - rx - 6, cy - ry - 8, cx + rx + 6, lid_y + 2], fill=(0, 0, 0, 0))
        d.line([(cx - rx - 5, lid_y), (cx + rx + 5, lid_y + 2)], fill=(46, 28, 38, 255), width=12)
        d.line([(cx - rx + 4, lid_y - 12), (cx + rx - 4, lid_y - 12)], fill=(182, 134, 118, 160), width=4)
    else:
        # Expressive thick arched anime upper lash + cute outer wing
        lash_pts = []
        for i in range(15):
            t = i / 14.0
            ang = math.pi * (1.05 - t * 1.10)
            px = cx + math.cos(ang) * (rx + 5)
            py = cy - math.sin(ang) * (ry + 2)
            lash_pts.append((px, py))
        d.line(lash_pts, fill=(42, 24, 36, 255), width=15)
        # Cute outer lash wing
        wing_x = cx + side * (rx + 14)
        wing_y = cy - int(ry * 0.28)
        d.line([(cx + side * (rx - 2), cy - int(ry * 0.12)), (wing_x, wing_y)], fill=(42, 24, 36, 255), width=10)
        # Soft double-eyelid crease
        crease_pts = [(p[0], p[1] - 12) for p in lash_pts[2:-2]]
        d.line(crease_pts, fill=(176, 128, 116, 145), width=4)

    # Subtle lower lash arc
    d.arc([cx - rx + 6, cy - ry + 6, cx + rx - 6, cy + ry + 3], 25, 155, fill=(88, 56, 70, 165), width=5)


def draw_expression_tile(expr: str):
    """Returns full opaque (color_2x_512, glow_2x_512) for default, happy, blink, sleepy, confused."""
    S = 512
    img = draw_face_base_skin(S, S)
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))

    lx, rx_c = 148, 364
    ey = 294
    erx, ery = 70, 74

    blush_str = 1.25 if expr == "happy" else 0.92
    draw_blush(img, 102, 378, 48, 22, blush_str)
    draw_blush(img, 410, 378, 48, 22, blush_str)

    d = ImageDraw.Draw(img, "RGBA")

    if expr == "default":
        draw_anime_eye(img, glow, lx, ey, erx, ery, -1)
        draw_anime_eye(img, glow, rx_c, ey, erx, ery, +1)
        d.arc([lx - 48, ey - 114, lx + 42, ey - 68], 200, 340, fill=(76, 54, 46, 220), width=7)
        d.arc([rx_c - 42, ey - 114, rx_c + 48, ey - 68], 200, 340, fill=(76, 54, 46, 220), width=7)
        d.arc([224, 386, 288, 424], 20, 160, fill=(116, 64, 60, 240), width=7)

    elif expr == "happy":
        for cx in (lx, rx_c):
            d.arc([cx - 60, ey - 28, cx + 60, ey + 58], 195, 345, fill=(46, 26, 36, 255), width=15)
            d.arc([cx - 52, ey - 42, cx + 52, ey + 28], 205, 335, fill=(176, 128, 116, 130), width=4)
        d.arc([lx - 48, ey - 106, lx + 42, ey - 62], 205, 335, fill=(76, 54, 46, 220), width=7)
        d.arc([rx_c - 42, ey - 106, rx_c + 48, ey - 62], 205, 335, fill=(76, 54, 46, 220), width=7)
        d.pieslice([220, 378, 292, 436], 0, 180, fill=(236, 118, 128, 255), outline=(114, 58, 56, 255), width=6)
        d.chord([224, 382, 288, 426], 15, 165, fill=(252, 168, 174, 255))

    elif expr == "blink":
        for cx in (lx, rx_c):
            d.arc([cx - 60, ey - 14, cx + 60, ey + 54], 18, 162, fill=(46, 26, 36, 255), width=14)
        d.arc([lx - 48, ey - 104, lx + 42, ey - 60], 200, 340, fill=(76, 54, 46, 210), width=7)
        d.arc([rx_c - 42, ey - 104, rx_c + 48, ey - 60], 200, 340, fill=(76, 54, 46, 210), width=7)
        d.arc([224, 386, 288, 424], 20, 160, fill=(116, 64, 60, 240), width=7)

    elif expr == "sleepy":
        draw_anime_eye(img, glow, lx, ey + 6, erx, ery - 4, -1, sleepy=True)
        draw_anime_eye(img, glow, rx_c, ey + 6, erx, ery - 4, +1, sleepy=True)
        d.line([(lx - 44, ey - 74), (lx + 38, ey - 84)], fill=(76, 54, 46, 210), width=7)
        d.line([(rx_c - 38, ey - 84), (rx_c + 44, ey - 74)], fill=(76, 54, 46, 210), width=7)
        d.arc([234, 396, 278, 418], 15, 165, fill=(120, 72, 66, 225), width=6)

    elif expr == "confused":
        draw_anime_eye(img, glow, lx, ey, erx, ery, -1, confused_small=True)
        draw_anime_eye(img, glow, rx_c, ey, erx, ery, +1, confused_small=True)
        d.line([(lx - 44, ey - 88), (lx + 38, ey - 76)], fill=(76, 54, 46, 225), width=7)
        d.arc([rx_c - 44, ey - 120, rx_c + 48, ey - 76], 200, 335, fill=(76, 54, 46, 225), width=7)
        d.ellipse([240, 390, 272, 422], fill=(230, 124, 134, 255), outline=(114, 62, 58, 255), width=6)

    return img, glow


def draw_hair_solid(w=128, h=128, with_moss=False):
    """Smooth silky cel-shaded dark charcoal-brown hair with soft anime crown sheen."""
    img = make_vertical_gradient(w, h, [
        (0.00, (58, 48, 46, 255)),
        (0.26, (78, 66, 61, 255)),
        (0.44, (98, 84, 77, 255)),  # silky anime halo highlight
        (0.66, (66, 55, 51, 255)),
        (1.00, (48, 40, 37, 255)),
    ])
    img = composite_draw(img, lambda d: [
        (d.line([(x, 0), (x, h)], fill=(38, 30, 28, 70), width=3),
         d.line([(x + 6, int(h * 0.22)), (x + 6, int(h * 0.56))], fill=(138, 118, 108, 75), width=3))
        for x in range(6, w, 16)
    ])
    if with_moss:
        moss = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        md = ImageDraw.Draw(moss, "RGBA")
        clusters = [
            (24, 34, 16), (38, 40, 13), (32, 26, 11),
            (92, 74, 18), (104, 64, 13), (84, 84, 12),
            (62, 24, 11),
        ]
        for (mx, my, mr) in clusters:
            md.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill=(78, 116, 46, 235))
            md.ellipse([mx - int(mr * 0.65), my - int(mr * 0.65) - 2,
                        mx + int(mr * 0.65), my + int(mr * 0.65) - 2], fill=(116, 158, 64, 235))
        moss = moss.filter(ImageFilter.GaussianBlur(radius=1.0))
        img = Image.alpha_composite(img, moss)
    return img


def draw_feathered_hair_strand(w=128, h=128, style="dark"):
    """Crisp binary-cutout feathered anime hair ribbon with pointed tip & silky highlight."""
    S = 256
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = img.load()

    for y in range(S):
        vt = y / (S - 1)
        if style == "ahoge":
            half_w = 0.42 * (1.0 - vt * 0.88)
            center_x = 0.5 + math.sin(vt * math.pi * 1.1) * 0.14
        else:
            if vt < 0.60:
                half_w = 0.48 - vt * 0.08
            else:
                tt = (vt - 0.60) / 0.40
                half_w = 0.43 * ((1.0 - tt) ** 0.78)
            center_x = 0.5

        for x in range(S):
            u = x / (S - 1)
            dist = abs(u - center_x)
            if dist <= half_w:
                edge = dist / max(1e-5, half_w)
                rib = math.sin(u * math.pi * 5.0) * 0.08

                if style == "dark" or style == "ahoge":
                    base = lerp_rgb((54, 45, 42), (86, 72, 66), max(0.0, 1.0 - abs(vt - 0.36) * 2.2))
                    base = lerp_rgb(base, (44, 36, 34), vt * 0.42)
                elif style == "bob_orange":
                    if vt < 0.60:
                        base = lerp_rgb((58, 49, 46), (84, 70, 64), max(0.0, 1.0 - abs(vt - 0.30) * 2.4))
                    else:
                        ot = (vt - 0.60) / 0.40
                        base = lerp_rgb((76, 58, 48), (242, 134, 48), ot ** 0.85)
                        if ot > 0.62:
                            base = lerp_rgb(base, (255, 180, 88), (ot - 0.62) / 0.38)
                elif style == "inner_orange":
                    base = lerp_rgb((182, 86, 34), (254, 162, 72), vt ** 0.8)
                elif style == "amethyst":
                    base = lerp_rgb((120, 58, 214), (196, 132, 255), max(0.0, 1.0 - abs(vt - 0.42) * 1.9))
                    if vt > 0.64:
                        base = lerp_rgb(base, (228, 184, 255), (vt - 0.64) / 0.36)
                else:
                    base = (64, 54, 50)

                if edge > 0.78:
                    base = lerp_rgb(base, (34, 26, 26), (edge - 0.78) / 0.22 * 0.52)
                if rib > 0:
                    base = lerp_rgb(base, (255, 246, 236), rib * 0.42)

                px[x, y] = (base[0], base[1], base[2], 255)

    resized = img.resize((w, h), Image.Resampling.LANCZOS)
    return harden_cutout_alpha(resized, 115)


def draw_moss_tuft(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.0, (118, 164, 66, 255)),
        (0.5, (86, 128, 48, 255)),
        (1.0, (58, 92, 34, 255)),
    ])
    img = composite_draw(img, lambda d: (
        [d.ellipse([x - r, y - r, x + r, y + r], fill=(104, 148, 56, 135))
         for (x, y, r) in [(24, 26, 22), (66, 22, 24), (102, 42, 20), (42, 68, 24), (84, 82, 22), (24, 96, 18)]],
        [d.ellipse([x - int(r * 0.55), y - int(r * 0.55) - 3, x + int(r * 0.55), y + int(r * 0.55) - 3],
                   fill=(144, 190, 82, 130))
         for (x, y, r) in [(24, 26, 22), (66, 22, 24), (102, 42, 20), (42, 68, 24), (84, 82, 22), (24, 96, 18)]],
    ))
    return img.filter(ImageFilter.GaussianBlur(radius=0.8))


def draw_apron_bib(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (108, 152, 68, 255)),
        (0.55, (86, 128, 54, 255)),
        (1.00, (66, 102, 42, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([6, 6, w - 7, h - 7], outline=(52, 82, 34, 255), width=4)
    for bx in (26, w - 26):
        d.ellipse([bx - 9, 14, bx + 9, 32], fill=(214, 148, 72, 255), outline=(104, 62, 28, 255), width=3)
        d.ellipse([bx - 4, 18, bx + 2, 24], fill=(252, 212, 148, 255))
    px0, py0, px1, py1 = 42, 82, w - 42, h - 22
    d.rounded_rectangle([px0, py0, px1, py1], radius=12, fill=(78, 118, 48, 255), outline=(48, 76, 30, 255), width=4)
    d.line([(px0 + 8, py0 + 6), (px1 - 8, py0 + 6)], fill=(124, 168, 78, 220), width=3)
    d.ellipse([px1 - 44, py1 - 36, px1 - 6, py1 - 6], fill=(116, 160, 64, 200))
    d.ellipse([px1 - 32, py1 - 28, px1 - 12, py1 - 12], fill=(142, 186, 82, 210))
    return img


def draw_apron_skirt(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (94, 138, 58, 255)),
        (0.65, (76, 116, 46, 255)),
        (1.00, (60, 94, 36, 255)),
    ])
    img = composite_draw(img, lambda d: [
        (d.line([(fx, 0), (fx, h)], fill=(48, 78, 30, 80), width=10),
         d.line([(fx + 10, 0), (fx + 10, h)], fill=(120, 166, 76, 65), width=8))
        for fx in (44, 96, 148)
    ])
    moss = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    md = ImageDraw.Draw(moss, "RGBA")
    for (mx, my, mr) in [(54, 152, 24), (82, 162, 20), (118, 158, 22), (144, 146, 16)]:
        md.ellipse([mx - mr, my - mr, mx + mr, my + mr], fill=(112, 158, 62, 200))
        md.ellipse([mx - mr // 2, my - mr // 2 - 4, mx + mr // 2, my + mr // 2 - 4], fill=(146, 192, 82, 190))
    moss = moss.filter(ImageFilter.GaussianBlur(radius=1.5))
    img = Image.alpha_composite(img, moss)
    d2 = ImageDraw.Draw(img, "RGBA")
    d2.line([(0, h - 5), (w, h - 5)], fill=(44, 72, 26, 255), width=6)
    return img


def draw_pleated_skirt(w=128, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (64, 60, 66, 255)),
        (0.65, (50, 46, 52, 255)),
        (1.00, (38, 35, 40, 255)),
    ])
    img = composite_draw(img, lambda d: (
        [d.rectangle([x, 0, x + 12, h], fill=(30, 27, 32, 115)) for x in (0, 32, 64, 96)],
        [d.rectangle([x + 12, 0, x + 22, h], fill=(82, 78, 86, 85)) for x in (0, 32, 64, 96)],
        d.line([(0, h - 6), (w, h - 6)], fill=(86, 80, 90, 220), width=4),
    ))
    return img


def draw_dark_shirt(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (68, 64, 70, 255)),
        (0.60, (54, 50, 56, 255)),
        (1.00, (42, 39, 44, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(0, 8), (w, 8)], fill=(88, 84, 90, 180), width=4)
    d.line([(0, h - 6), (w, h - 6)], fill=(34, 31, 36, 220), width=5)
    return img


def draw_amethyst_gem(w=128, h=128):
    img = Image.new("RGBA", (w, h), (110, 48, 206, 255))
    glow = Image.new("RGBA", (w, h), (150, 75, 245, 255))
    d = ImageDraw.Draw(img, "RGBA")
    gd = ImageDraw.Draw(glow, "RGBA")
    d.polygon([(64, 6), (120, 64), (64, 122), (8, 64)], fill=(158, 86, 248, 255), outline=(74, 28, 146, 255))
    d.polygon([(64, 18), (104, 64), (64, 110), (24, 64)], fill=(198, 134, 255, 255))
    d.polygon([(64, 18), (64, 64), (24, 64)], fill=(232, 188, 255, 255))
    d.polygon([(64, 34), (82, 54), (64, 72), (46, 54)], fill=(255, 244, 255, 255))
    gd.polygon([(64, 12), (114, 64), (64, 116), (14, 64)], fill=(210, 145, 255, 255))
    gd.polygon([(64, 32), (88, 56), (64, 80), (40, 56)], fill=(255, 235, 255, 255))
    return img, glow


def draw_copper_metal(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (176, 98, 50, 255)),
        (0.24, (242, 166, 108, 255)),
        (0.45, (214, 124, 64, 255)),
        (0.80, (164, 86, 42, 255)),
        (1.00, (124, 62, 30, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([3, 3, w - 4, h - 4], outline=(104, 52, 24, 220), width=4)
    d.line([(10, 26), (w - 10, 26)], fill=(255, 212, 168, 210), width=5)
    return img


def draw_leather(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (132, 84, 48, 255)),
        (0.50, (112, 68, 38, 255)),
        (1.00, (82, 48, 26, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([4, 4, w - 5, h - 5], outline=(62, 36, 18, 240), width=4)
    d.rounded_rectangle([w // 2 - 14, h // 2 - 14, w // 2 + 14, h // 2 + 14], radius=4,
                        outline=(228, 168, 86, 255), width=5)
    return img


def draw_backpack(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (104, 144, 64, 255)),
        (0.60, (84, 120, 52, 255)),
        (1.00, (62, 92, 38, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([4, 4, w - 5, h - 5], outline=(48, 74, 30, 255), width=4)
    for sx in (26, w - 38):
        d.rectangle([sx, 0, sx + 12, h], fill=(116, 72, 40, 255), outline=(66, 38, 20, 255), width=2)
    return img


def draw_vine_leaf_ribbon(w=128, h=128):
    S = 256
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    pts = []
    for i in range(17):
        t = i / 16.0
        px = S * 0.5 + math.sin(t * math.pi * 2.0) * 24
        py = t * S
        pts.append((px, py))
    d.line(pts, fill=(58, 96, 36, 255), width=22)
    d.line([(p[0] - 3, p[1]) for p in pts], fill=(104, 154, 58, 255), width=8)
    for (lx, ly, side) in [(96, 48, -1), (168, 96, 1), (92, 152, -1), (166, 208, 1)]:
        tip_x = lx + side * 42
        tip_y = ly + 18
        d.polygon([
            (lx - side * 12, ly),
            (lx + side * 14, ly - 22),
            (tip_x, tip_y),
            (lx + side * 10, ly + 22),
        ], fill=(106, 162, 58, 255), outline=(48, 82, 28, 255))
        d.line([(lx, ly), (tip_x - side * 6, tip_y - 2)], fill=(154, 204, 88, 230), width=4)
    return harden_cutout_alpha(img.resize((w, h), Image.Resampling.LANCZOS), 115)


def draw_iron_limb_plate(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (178, 184, 194, 255)),
        (0.32, (152, 158, 168, 255)),
        (0.75, (124, 130, 140, 255)),
        (1.00, (98, 104, 114, 255)),
    ])
    img = composite_draw(img, lambda d: (
        [d.line([(0, sy), (w, sy)], fill=(66, 70, 78, 255), width=5) for sy in (48, 96, 144)],
        [d.line([(0, sy + 5), (w, sy + 5)], fill=(206, 212, 222, 190), width=3) for sy in (48, 96, 144)],
        d.rectangle([0, 0, 14, h], fill=(76, 80, 90, 95)),
        d.rectangle([w - 14, 0, w, h], fill=(76, 80, 90, 95)),
        d.rectangle([30, 0, 52, h], fill=(224, 230, 240, 80)),
    ))
    return img


def draw_joint_cap(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (122, 128, 138, 255)),
        (0.50, (96, 102, 112, 255)),
        (1.00, (72, 76, 86, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rounded_rectangle([14, 14, w - 14, h - 14], radius=18, fill=(154, 160, 170, 255), outline=(60, 64, 72, 255), width=5)
    d.rounded_rectangle([24, 22, w - 24, 48], radius=10, fill=(202, 208, 218, 175))
    return img


def draw_stone_hand(w=128, h=128):
    img = make_vertical_gradient(w, h, [
        (0.00, (178, 184, 194, 255)),
        (0.65, (152, 158, 168, 255)),
        (1.00, (122, 128, 138, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.rectangle([4, 4, w - 5, h - 5], outline=(76, 80, 90, 210), width=4)
    for fx in (36, 64, 92):
        d.line([(fx, 68), (fx, h - 8)], fill=(86, 92, 102, 180), width=3)
    return img


def draw_boot_leather(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (104, 74, 54, 255)),
        (0.45, (86, 60, 44, 255)),
        (1.00, (60, 42, 32, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(0, 34), (w, 34)], fill=(44, 30, 22, 255), width=5)
    d.line([(0, 39), (w, 39)], fill=(128, 94, 70, 180), width=3)
    for ly in (72, 106, 140):
        d.line([(w // 2 - 24, ly), (w // 2 + 24, ly)], fill=(142, 104, 76, 170), width=6)
    return img


def draw_boot_copper_toe(w=192, h=192):
    img = make_vertical_gradient(w, h, [
        (0.00, (238, 160, 102, 255)),
        (0.42, (206, 118, 60, 255)),
        (0.72, (154, 80, 38, 255)),
        (0.76, (56, 46, 42, 255)),
        (1.00, (38, 32, 30, 255)),
    ])
    d = ImageDraw.Draw(img, "RGBA")
    d.line([(16, 28), (w - 16, 28)], fill=(255, 214, 168, 210), width=8)
    d.line([(0, int(h * 0.74)), (w, int(h * 0.74))], fill=(34, 26, 24, 255), width=6)
    return img


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    atlas = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))
    glow = Image.new("RGBA", (1024, 1024), (0, 0, 0, 0))

    # Row 0: Base skin + Default / Happy / Blink full opaque faces
    paste_aa(atlas, draw_face_base_skin(512, 512), 0, 0, 256, 256)

    for expr, (ux, uy) in [
        ("default", (256, 0)),
        ("happy", (512, 0)),
        ("blink", (768, 0)),
        ("sleepy", (0, 256)),
        ("confused", (256, 256)),
    ]:
        e_col, e_glow = draw_expression_tile(expr)
        paste_aa(atlas, e_col, ux, uy, 256, 256)
        paste_aa(glow, e_glow, ux, uy, 256, 256)

    # Row 1 right half: Skin side/neck, hair bases, moss tuft, feathered hair ribbons
    skin_side = make_vertical_gradient(128, 128, [
        (0.0, (232, 194, 174, 255)),
        (0.35, (250, 224, 206, 255)),
        (1.0, (238, 204, 186, 255)),
    ])
    atlas.paste(skin_side, (512, 256))
    atlas.paste(draw_hair_solid(128, 128, with_moss=False), (640, 256))
    atlas.paste(draw_hair_solid(128, 128, with_moss=True), (768, 256))
    atlas.paste(draw_moss_tuft(128, 128), (896, 256))

    atlas.paste(draw_feathered_hair_strand(128, 128, "dark"), (512, 384))
    atlas.paste(draw_feathered_hair_strand(128, 128, "bob_orange"), (640, 384))
    atlas.paste(draw_feathered_hair_strand(128, 128, "inner_orange"), (768, 384))
    amethyst_strand = draw_feathered_hair_strand(128, 128, "amethyst")
    atlas.paste(amethyst_strand, (896, 384))
    am_glow = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    apx = amethyst_strand.load()
    gpx = am_glow.load()
    for y in range(128):
        for x in range(128):
            r, g, b, a = apx[x, y]
            if a > 40:
                gpx[x, y] = (int(r * 0.42), int(g * 0.28), int(b * 0.55), 255)
    glow.paste(am_glow, (896, 384))

    # Row 2: Apron, skirt, shirt, amethyst gem, copper, leather, backpack, vine, ahoge, strap
    atlas.paste(draw_apron_bib(192, 192), (0, 512))
    atlas.paste(draw_apron_skirt(192, 192), (192, 512))
    atlas.paste(draw_pleated_skirt(128, 192), (384, 512))
    atlas.paste(draw_dark_shirt(128, 128), (512, 512))

    gem_col, gem_glow = draw_amethyst_gem(128, 128)
    atlas.paste(gem_col, (640, 512))
    glow.paste(gem_glow, (640, 512))

    atlas.paste(draw_copper_metal(128, 128), (768, 512))
    atlas.paste(draw_leather(128, 128), (896, 512))
    atlas.paste(draw_backpack(128, 128), (512, 640))
    atlas.paste(draw_vine_leaf_ribbon(128, 128), (640, 640))
    atlas.paste(draw_feathered_hair_strand(128, 128, "ahoge"), (768, 640))

    strap = make_vertical_gradient(128, 128, [
        (0.0, (98, 142, 62, 255)),
        (1.0, (70, 108, 42, 255)),
    ])
    sd = ImageDraw.Draw(strap, "RGBA")
    sd.rectangle([6, 0, 122, 128], outline=(52, 82, 32, 255), width=4)
    atlas.paste(strap, (896, 640))

    # Row 3: Iron/stone limbs, joint cap, stone hand, leather boot, copper toe cap
    atlas.paste(draw_iron_limb_plate(192, 192), (0, 768))
    atlas.paste(draw_joint_cap(128, 128), (192, 768))
    atlas.paste(draw_stone_hand(128, 128), (320, 768))
    atlas.paste(draw_boot_leather(192, 192), (448, 768))
    atlas.paste(draw_boot_copper_toe(192, 192), (640, 768))

    atlas.save(OUT_MAIN)
    glow.save(OUT_GLOW)
    print(f"Generated {OUT_MAIN} ({atlas.size}) and {OUT_GLOW} ({glow.size})")


if __name__ == "__main__":
    main()
