"""
Deterministic pixel-art texture & 32x32 item sprite generator for Hearthling's
10 Job Working Objects (WorkStationBlock variants).

Design Direction: Cozy Woodland-Fantasy + Voxel (matching Bright Torch & Totem)
with Studio Ghibli-inspired lived-in artisan warmth.

Generates:
- 22 modular 16x16 block textures (ws_*.png) under textures/block/
- 10 representative 16x16 particle textures (<station>.png) under textures/block/
- 10 hand-crafted 32x32 2D item sprites (<station>.png) under textures/item/
"""
from __future__ import annotations

import math
import random
from pathlib import Path
from PIL import Image, ImageDraw

from generate_hearthling_asset_textures import (
    AMETHYST_CORE,
    AMETHYST_DARK,
    AMETHYST_LIGHT,
    AMETHYST_MID,
    ASH_DARK,
    ASH_EMBER,
    ASH_MID,
    COPPER_DARK,
    COPPER_HIGHLIGHT,
    COPPER_LIGHT,
    COPPER_MID,
    DARK_OAK_DARK,
    DARK_OAK_LIGHT,
    DARK_OAK_MID,
    DEEPSLATE_DARK,
    DEEPSLATE_HIGHLIGHT,
    DEEPSLATE_LIGHT,
    DEEPSLATE_MID,
    FLAME_BRIGHT,
    FLAME_GOLD,
    FLAME_ORANGE,
    FLAME_WHITE,
    GOLD_DARK,
    GOLD_LIGHT,
    GOLD_MID,
    IRON_DARK,
    IRON_MID,
    MOSS_DARK,
    MOSS_LIGHT,
    MOSS_MID,
    OAK_DARK,
    OAK_LIGHT,
    OAK_MID,
    OAK_RING,
    PATINA_MID,
    TRANSPARENT,
    jitter_color,
    paint_copper_rect,
    paint_stone_brick_rect,
    paint_wood_rect,
    save_png,
)

# Cozy Ghibli-inspired extended palette
BRICK_DARK = (128, 59, 44, 255)
BRICK_MID = (164, 82, 60, 255)
BRICK_LIGHT = (194, 108, 79, 255)
BRICK_MORTAR = (198, 186, 166, 255)

PARCHMENT_DARK = (194, 169, 126, 255)
PARCHMENT_MID = (227, 206, 165, 255)
PARCHMENT_LIGHT = (245, 232, 198, 255)
INK_BLUE = (56, 98, 148, 255)
INK_BROWN = (92, 62, 42, 255)

HAY_DARK = (168, 124, 42, 255)
HAY_MID = (212, 168, 64, 255)
HAY_LIGHT = (240, 205, 98, 255)
HAY_BRIGHT = (252, 228, 144, 255)

WATER_DEEP = (38, 114, 148, 255)
WATER_MID = (64, 152, 184, 255)
WATER_LIGHT = (114, 198, 219, 255)
WATER_FOAM = (204, 242, 248, 255)

HERB_DARK = (46, 104, 48, 255)
HERB_MID = (78, 148, 62, 255)
HERB_LIGHT = (126, 194, 86, 255)
BLOSSOM_CREAM = (252, 244, 214, 255)
BLOSSOM_CORAL = (232, 112, 92, 255)

STEEL_DARK = (38, 42, 50, 255)
STEEL_MID = (64, 70, 82, 255)
STEEL_LIGHT = (98, 107, 122, 255)
STEEL_HIGHLIGHT = (138, 149, 166, 255)

SOIL_DARK = (58, 39, 24, 255)
SOIL_MID = (84, 57, 35, 255)
SOIL_LIGHT = (110, 76, 48, 255)

ROPE_DARK = (134, 102, 58, 255)
ROPE_MID = (173, 137, 82, 255)
ROPE_LIGHT = (207, 173, 114, 255)

CRIMSON_DARK = (118, 32, 42, 255)
CRIMSON_MID = (168, 48, 58, 255)
CRIMSON_LIGHT = (214, 78, 82, 255)

PLUM_DARK = (66, 36, 86, 255)
PLUM_MID = (104, 58, 132, 255)
PLUM_LIGHT = (148, 92, 176, 255)

STEW_DARK = (178, 98, 28, 255)
STEW_MID = (219, 138, 44, 255)
STEW_LIGHT = (245, 184, 78, 255)


def new_16() -> Image.Image:
    return Image.new("RGBA", (16, 16), TRANSPARENT)


def new_32() -> Image.Image:
    return Image.new("RGBA", (32, 32), TRANSPARENT)


def generate_modular_block_textures() -> dict[str, Image.Image]:
    rng = random.Random(4242)
    out: dict[str, Image.Image] = {}

    # 1. Mossy deepslate
    img = new_16()
    paint_stone_brick_rect(img, 0, 0, 16, 16, rng, moss_chance=0.30, top_moss=True)
    out["ws_moss_deepslate"] = img

    # 2. Warm oak planks (horizontal)
    img = new_16()
    paint_wood_rect(img, 0, 0, 16, 16, rng, dark_oak=False, horizontal=True)
    px = img.load()
    for y in (0, 8):
        for x in range(16):
            px[x, y] = OAK_DARK
    for peg in ((2, 3), (13, 3), (6, 11), (11, 11)):
        px[peg[0], peg[1]] = DARK_OAK_MID
    out["ws_oak_plank"] = img

    # 3. Dark oak beams
    img = new_16()
    paint_wood_rect(img, 0, 0, 16, 16, rng, dark_oak=True, horizontal=False)
    out["ws_dark_oak"] = img

    # 4. Copper trim & rivets
    img = new_16()
    paint_copper_rect(img, 0, 0, 16, 16, rng, carved_spiral=False, patina_spots=0.07)
    px = img.load()
    for rx, ry in ((2, 2), (13, 2), (2, 13), (13, 13)):
        px[rx, ry] = COPPER_HIGHLIGHT
        px[rx + 1 if rx < 8 else rx - 1, ry] = COPPER_DARK
    out["ws_copper_trim"] = img

    # 5. Forged steel/iron
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x == 0 or y == 0:
                c = STEEL_LIGHT
            elif x == 15 or y == 15:
                c = STEEL_DARK
            else:
                c = jitter_color(STEEL_MID, rng, 6)
                if rng.random() < 0.12:
                    c = STEEL_HIGHLIGHT if (x + y) % 3 == 0 else STEEL_DARK
            px[x, y] = c
    out["ws_forged_iron"] = img

    # 6. Cozy terracotta brick
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            row = y // 4
            is_h_mortar = y % 4 == 3
            is_v_mortar = (x + (row % 2) * 4) % 8 == 0
            if is_h_mortar or is_v_mortar:
                px[x, y] = jitter_color(BRICK_MORTAR, rng, 6)
            else:
                base = rng.choice([BRICK_MID, BRICK_MID, BRICK_LIGHT, BRICK_DARK])
                px[x, y] = jitter_color(base, rng, 7)
    out["ws_terracotta_brick"] = img

    # 7. Glowing hearth embers & fire
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            dist = abs(x - 7.5) + abs(y - 9.0) * 0.8
            if dist < 3.2:
                c = FLAME_WHITE if y > 9 else FLAME_BRIGHT
            elif dist < 5.5:
                c = FLAME_GOLD
            elif dist < 7.5:
                c = FLAME_ORANGE
            else:
                c = ASH_EMBER if (x + y) % 3 == 0 else ASH_DARK
            px[x, y] = jitter_color(c, rng, 8)
    out["ws_ember_fire"] = img

    # 8. Simmering stewpot surface
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x <= 1 or x >= 14 or y <= 1 or y >= 14:
                px[x, y] = COPPER_MID if (x + y) % 2 == 0 else COPPER_DARK
            else:
                c = jitter_color(rng.choice([STEW_MID, STEW_LIGHT, STEW_DARK]), rng, 6)
                if (x in (5, 10) and y in (5, 9)) or (x == 8 and y == 7):
                    c = HERB_LIGHT  # floating herb garnish
                elif (x == 6 and y == 6) or (x == 11 and y == 10):
                    c = BLOSSOM_CREAM  # simmer bubble / cream swirl
                px[x, y] = c
    out["ws_stew_pot"] = img

    # 9. Inventory shelf cubbies & stored goods
    img = new_16()
    paint_wood_rect(img, 0, 0, 16, 16, rng, dark_oak=True, horizontal=True)
    px = img.load()
    # Two recessed cubby rows with crates, jars & scroll bundles
    for cy in (2, 9):
        for y in range(cy, cy + 5):
            for x in range(2, 14):
                px[x, y] = DARK_OAK_DARK
        # Left mini crate
        for y in range(cy + 1, cy + 5):
            for x in range(2, 6):
                px[x, y] = OAK_LIGHT if (x == 2 or y == cy + 1) else OAK_MID
        # Center ceramic jar / bottle
        for y in range(cy + 1, cy + 5):
            for x in range(7, 10):
                px[x, y] = BRICK_LIGHT if y == cy + 2 else (PARCHMENT_MID if cy == 2 else WATER_MID)
        # Right bound scroll / sack
        for y in range(cy + 1, cy + 5):
            for x in range(11, 14):
                px[x, y] = PARCHMENT_LIGHT if y % 2 == 0 else ROPE_MID
    out["ws_shelf_cubbies"] = img

    # 10. Tilled potting soil
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            furrow = (y % 4 == 0)
            base = SOIL_DARK if furrow else rng.choice([SOIL_MID, SOIL_MID, SOIL_LIGHT])
            px[x, y] = jitter_color(base, rng, 5)
    out["ws_soil_planter"] = img

    # 11. Cutout herbs & tiny blossoms (for crossed/stepped botanical foliage)
    img = new_16()
    d = ImageDraw.Draw(img)
    # Stems & lush leaves on transparent background
    for sx in (3, 7, 11):
        d.line([(sx, 15), (sx, 7)], fill=HERB_DARK, width=1)
        d.line([(sx, 12), (sx - 2, 9)], fill=HERB_MID, width=1)
        d.line([(sx, 11), (sx + 2, 8)], fill=HERB_LIGHT, width=1)
        d.point((sx - 2, 8), fill=HERB_LIGHT)
        d.point((sx + 2, 7), fill=HERB_LIGHT)
    # Tiny Ghibli blossoms
    d.point((3, 6), fill=BLOSSOM_CREAM)
    d.point((4, 6), fill=BLOSSOM_CREAM)
    d.point((7, 5), fill=BLOSSOM_CORAL)
    d.point((11, 6), fill=BLOSSOM_CREAM)
    out["ws_herb_sprouts"] = img

    # 12. Golden sunlit hay
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if (x + y * 2) % 5 == 0:
                c = HAY_BRIGHT
            elif (x * 2 + y) % 4 == 0:
                c = HAY_DARK
            else:
                c = rng.choice([HAY_MID, HAY_LIGHT])
            px[x, y] = jitter_color(c, rng, 6)
    out["ws_hay_bale"] = img

    # 13. Clear rippling water
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            wave = (x + y * 2) % 7
            if wave == 0:
                c = WATER_FOAM
            elif wave in (1, 2):
                c = WATER_LIGHT
            elif wave in (5, 6):
                c = WATER_DEEP
            else:
                c = WATER_MID
            px[x, y] = jitter_color(c, rng, 5)
    out["ws_water_trough"] = img

    # 14. Tree stump bark with bottom moss
    img = new_16()
    paint_wood_rect(img, 0, 0, 16, 16, rng, dark_oak=True, horizontal=False)
    px = img.load()
    for x in range(16):
        for y in range(12, 16):
            if rng.random() < (0.75 if y >= 14 else 0.38):
                px[x, y] = rng.choice([MOSS_DARK, MOSS_MID, MOSS_LIGHT])
    out["ws_stump_bark"] = img

    # 15. Concentric tree stump rings
    img = new_16()
    paint_wood_rect(img, 0, 0, 16, 16, rng, dark_oak=False, horizontal=False, end_grain=True)
    out["ws_stump_rings"] = img

    # 16. Coiled hemp rope & wicker weave
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            diag = (x + y) % 4
            if y % 3 == 0:
                c = ROPE_DARK
            elif diag == 0:
                c = ROPE_LIGHT
            else:
                c = ROPE_MID
            px[x, y] = jitter_color(c, rng, 5)
    out["ws_rope_wicker"] = img

    # 17. Warm amber dock lantern glass
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 1, 14, 15) or y in (0, 1, 14, 15) or (x in (7, 8) and y % 4 == 0):
                px[x, y] = COPPER_DARK
            elif 5 <= x <= 10 and 5 <= y <= 10:
                px[x, y] = FLAME_WHITE if (6 <= x <= 9 and 6 <= y <= 9) else FLAME_BRIGHT
            else:
                px[x, y] = FLAME_GOLD if (x + y) % 2 == 0 else FLAME_ORANGE
    out["ws_lantern_glow"] = img

    # 18. Guard shield plaque & crimson pennant
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                px[x, y] = GOLD_MID
            elif 5 <= x <= 10 and 4 <= y <= 11:
                px[x, y] = GOLD_LIGHT if (x in (7, 8) or y in (7, 8)) else CRIMSON_LIGHT
            else:
                px[x, y] = CRIMSON_MID if (x + y) % 2 == 0 else CRIMSON_DARK
    out["ws_shield_pennant"] = img

    # 19. Faceted amethyst crystal
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            edge = min(x, 15 - x, y, 15 - y)
            if edge <= 1:
                px[x, y] = AMETHYST_DARK
            elif 5 <= x <= 9 and 3 <= y <= 10:
                px[x, y] = AMETHYST_CORE if (6 <= x <= 8 and 4 <= y <= 8) else AMETHYST_LIGHT
            else:
                px[x, y] = jitter_color(AMETHYST_MID, rng, 10)
    out["ws_amethyst_crystal"] = img

    # 20. Mystic altar carved rune stone & grimoire accent
    img = new_16()
    paint_stone_brick_rect(img, 0, 0, 16, 16, rng, moss_chance=0.14)
    px = img.load()
    for x in range(16):
        px[x, 5] = GOLD_MID
        px[x, 10] = GOLD_DARK
    for rx in (3, 7, 8, 12):
        for ry in (6, 7, 8, 9):
            px[rx, ry] = AMETHYST_LIGHT if ry in (7, 8) else AMETHYST_MID
    out["ws_altar_rune"] = img

    # 21. Architectural parchment blueprint
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x == 0 or y == 0 or x == 15 or y == 15:
                px[x, y] = PARCHMENT_DARK
            elif (x % 4 == 0 or y % 4 == 0) and 2 <= x <= 13 and 2 <= y <= 13:
                px[x, y] = INK_BLUE
            elif (x in (5, 6, 7, 8, 9, 10) and y in (5, 10)) or (y in (6, 7, 8, 9) and x in (5, 10)):
                px[x, y] = INK_BLUE
            else:
                px[x, y] = jitter_color(PARCHMENT_LIGHT if (x + y) % 2 == 0 else PARCHMENT_MID, rng, 4)
    for tx, ty in ((1, 1), (14, 1), (1, 14), (14, 14)):
        px[tx, ty] = COPPER_MID
    out["ws_parchment_blueprint"] = img

    # 22. Hanging ledger / grimoire page tag
    img = new_16()
    px = img.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                px[x, y] = OAK_DARK
            elif y in (4, 7, 10, 12) and 3 <= x <= 12:
                px[x, y] = INK_BROWN
            else:
                px[x, y] = PARCHMENT_LIGHT if y < 8 else PARCHMENT_MID
    px[7, 1] = COPPER_HIGHLIGHT
    px[8, 1] = COPPER_MID
    out["ws_ledger_tag"] = img

    for name, tex in out.items():
        save_png(tex, f"block/{name}.png")
    return out


def generate_particle_textures(mods: dict[str, Image.Image]) -> None:
    """Update textures/block/<station>.png so break/sprint particles match new materials."""
    rng = random.Random(5150)

    def copy_crop(src_name: str) -> Image.Image:
        return mods[src_name].copy()

    # Inventory shelf particle
    p = copy_crop("ws_oak_plank")
    p.paste(mods["ws_copper_trim"].crop((0, 0, 16, 3)), (0, 0))
    save_png(p, "block/inventory_shelf.png")

    # Farmer tool block particle
    p = copy_crop("ws_soil_planter")
    p.alpha_composite(mods["ws_herb_sprouts"])
    save_png(p, "block/farmer_tool_block.png")

    # Earthling anvil particle
    p = copy_crop("ws_forged_iron")
    d = ImageDraw.Draw(p)
    d.rectangle([0, 12, 15, 15], fill=COPPER_MID)
    save_png(p, "block/earthling_anvil.png")

    # Barn trough particle
    p = copy_crop("ws_oak_plank")
    p.paste(mods["ws_hay_bale"].crop((0, 0, 16, 6)), (0, 0))
    save_png(p, "block/barn_trough.png")

    # Kitchen hearth particle
    save_png(copy_crop("ws_terracotta_brick"), "block/kitchen_hearth.png")

    # Lumberjack stump particle
    save_png(copy_crop("ws_stump_bark"), "block/lumberjack_stump.png")

    # Angler dock post particle
    p = copy_crop("ws_oak_plank")
    p.paste(mods["ws_rope_wicker"].crop((0, 0, 16, 5)), (0, 5))
    save_png(p, "block/angler_dock_post.png")

    # Guard watch post particle
    p = copy_crop("ws_moss_deepslate")
    p.paste(mods["ws_shield_pennant"].crop((4, 4, 12, 12)), (4, 4))
    save_png(p, "block/guard_watch_post.png")

    # Mystic altar particle
    save_png(copy_crop("ws_altar_rune"), "block/mystic_altar.png")

    # Builder drafting table particle
    p = copy_crop("ws_oak_plank")
    p.paste(mods["ws_parchment_blueprint"].crop((2, 2, 14, 12)), (2, 2))
    save_png(p, "block/builder_drafting_table.png")
    _ = rng


def draw_iso_base(d: ImageDraw.ImageDraw, top_col, left_col, right_col, y_top=20, h=4, half_w=11):
    cx = 16
    d.polygon([(cx, y_top - 4), (cx + half_w, y_top), (cx, y_top + 4), (cx - half_w, y_top)], fill=top_col)
    d.polygon([(cx - half_w, y_top), (cx, y_top + 4), (cx, y_top + 4 + h), (cx - half_w, y_top + h)], fill=left_col)
    d.polygon([(cx + half_w, y_top), (cx, y_top + 4), (cx, y_top + 4 + h), (cx + half_w, y_top + h)], fill=right_col)


def generate_item_sprites() -> None:
    """Create crisp 32x32 2D handcrafted item icons matching each 3D station silhouette."""

    # 1. Inventory Shelf (cozy wooden cubby bookcase with copper trim & crates)
    img = new_32()
    d = ImageDraw.Draw(img)
    d.rectangle([6, 5, 25, 27], fill=DARK_OAK_DARK)
    d.rectangle([7, 6, 24, 26], fill=OAK_MID)
    # 2 cubby openings
    for ry in (8, 16):
        d.rectangle([9, ry, 22, ry + 5], fill=DARK_OAK_DARK)
        d.rectangle([10, ry + 2, 13, ry + 5], fill=OAK_LIGHT)  # crate
        d.rectangle([15, ry + 1, 17, ry + 5], fill=BRICK_LIGHT)  # jar
        d.rectangle([19, ry + 2, 21, ry + 5], fill=PARCHMENT_LIGHT)  # scroll
    # Copper corner brackets & base plinth
    d.rectangle([6, 25, 25, 28], fill=DEEPSLATE_MID)
    for cx, cy in ((6, 5), (23, 5), (6, 23), (23, 23)):
        d.rectangle([cx, cy, cx + 2, cy + 2], fill=COPPER_LIGHT)
    d.rectangle([14, 14, 17, 17], fill=PARCHMENT_LIGHT)  # front ledger tag
    save_png(img, "item/inventory_shelf.png")

    # 2. Farmer Tool Block (potting bench with green sprouts & resting hoe)
    img = new_32()
    d = ImageDraw.Draw(img)
    draw_iso_base(d, DEEPSLATE_LIGHT, DEEPSLATE_MID, DEEPSLATE_DARK, y_top=24, h=3, half_w=10)
    # Wooden bench & soil planter
    d.rectangle([7, 14, 23, 22], fill=OAK_MID)
    d.rectangle([8, 14, 22, 15], fill=OAK_LIGHT)
    d.rectangle([9, 13, 19, 16], fill=SOIL_MID)
    # Sprouting green herbs & coral blossom
    for sx in (11, 14, 17):
        d.line([(sx, 14), (sx, 9)], fill=HERB_DARK, width=1)
        d.point((sx - 1, 10), fill=HERB_LIGHT)
        d.point((sx + 1, 9), fill=HERB_LIGHT)
    d.point((14, 8), fill=BLOSSOM_CORAL)
    d.point((11, 8), fill=BLOSSOM_CREAM)
    # Leaning hoe on right
    d.line([(23, 22), (26, 7)], fill=OAK_LIGHT, width=1)
    d.line([(22, 7), (27, 8)], fill=STEEL_LIGHT, width=2)
    # Copper watering spout accent
    d.rectangle([19, 18, 22, 21], fill=COPPER_MID)
    save_png(img, "item/farmer_tool_block.png")

    # 3. Earthling Anvil (horned forged-iron anvil + copper rivets + ember glow)
    img = new_32()
    d = ImageDraw.Draw(img)
    draw_iso_base(d, DEEPSLATE_LIGHT, DEEPSLATE_MID, DEEPSLATE_DARK, y_top=23, h=4, half_w=11)
    # Ember quench glow at front-left
    d.rectangle([8, 21, 12, 23], fill=FLAME_ORANGE)
    d.rectangle([9, 21, 11, 22], fill=FLAME_BRIGHT)
    # Anvil body
    d.rectangle([10, 17, 21, 22], fill=STEEL_DARK)
    d.rectangle([12, 13, 19, 17], fill=STEEL_MID)
    # Top face & horn
    d.rectangle([8, 9, 23, 13], fill=STEEL_MID)
    d.rectangle([8, 9, 23, 10], fill=STEEL_HIGHLIGHT)
    d.polygon([(4, 11), (8, 9), (8, 12)], fill=STEEL_LIGHT)
    # Copper rivet band & tiny hammer
    d.line([(9, 12), (22, 12)], fill=COPPER_MID, width=1)
    d.line([(16, 6), (20, 9)], fill=OAK_LIGHT, width=1)
    d.rectangle([14, 5, 17, 7], fill=COPPER_LIGHT)
    save_png(img, "item/earthling_anvil.png")

    # 4. Barn Trough (wooden feed trough with golden hay + teal water + cowbell)
    img = new_32()
    d = ImageDraw.Draw(img)
    # Legs
    d.rectangle([6, 22, 8, 27], fill=DARK_OAK_DARK)
    d.rectangle([23, 22, 25, 27], fill=DARK_OAK_DARK)
    # Trough box
    d.rectangle([4, 13, 27, 23], fill=OAK_DARK)
    d.rectangle([5, 14, 26, 22], fill=OAK_MID)
    # Left half: sunlit hay
    d.rectangle([6, 11, 15, 15], fill=HAY_MID)
    d.rectangle([7, 10, 14, 13], fill=HAY_LIGHT)
    d.point((9, 10), fill=HAY_BRIGHT)
    # Right half: clear water
    d.rectangle([16, 13, 25, 16], fill=WATER_MID)
    d.line([(17, 14), (24, 14)], fill=WATER_LIGHT)
    d.point((20, 14), fill=WATER_FOAM)
    # Copper bands & hanging bell
    d.line([(4, 17), (27, 17)], fill=COPPER_MID, width=1)
    d.rectangle([14, 18, 17, 21], fill=GOLD_MID)
    d.point((15, 18), fill=GOLD_LIGHT)
    save_png(img, "item/barn_trough.png")

    # 5. Kitchen Hearth (cottage brick fireplace + chimney + copper stewpot)
    img = new_32()
    d = ImageDraw.Draw(img)
    # Chimney
    d.rectangle([12, 3, 20, 14], fill=BRICK_MID)
    d.rectangle([11, 3, 21, 5], fill=DEEPSLATE_LIGHT)
    # Hearth body
    d.rectangle([6, 12, 25, 27], fill=BRICK_MID)
    d.rectangle([5, 25, 26, 28], fill=DEEPSLATE_MID)
    d.rectangle([6, 12, 25, 14], fill=OAK_LIGHT)  # wooden mantle
    # Glowing firebox
    d.rectangle([10, 18, 21, 25], fill=ASH_DARK)
    d.rectangle([12, 20, 19, 24], fill=FLAME_ORANGE)
    d.rectangle([13, 21, 18, 24], fill=FLAME_BRIGHT)
    # Simmering copper stewpot on mantle/grate
    d.rectangle([11, 10, 18, 14], fill=COPPER_MID)
    d.rectangle([12, 9, 17, 10], fill=STEW_LIGHT)
    # Tiny smoke puff
    d.point((15, 1), fill=(220, 224, 232, 200))
    d.point((17, 2), fill=(220, 224, 232, 160))
    save_png(img, "item/kitchen_hearth.png")

    # 6. Lumberjack Stump (mossy oak stump + embedded copper/iron axe + logs)
    img = new_32()
    d = ImageDraw.Draw(img)
    # Stump body & flared roots
    d.rectangle([9, 14, 22, 26], fill=DARK_OAK_MID)
    d.rectangle([7, 23, 24, 27], fill=DARK_OAK_DARK)
    d.ellipse([9, 12, 22, 17], fill=OAK_RING, outline=DARK_OAK_DARK)
    d.ellipse([12, 13, 19, 16], fill=OAK_LIGHT)
    # Moss tufts
    for mx, my in ((7, 24), (8, 25), (21, 24), (23, 25)):
        d.rectangle([mx, my, mx + 1, my + 1], fill=MOSS_LIGHT)
    # Stacked mini logs on right
    d.ellipse([21, 20, 26, 25], fill=OAK_RING, outline=DARK_OAK_DARK)
    # Embedded axe
    d.line([(16, 13), (23, 4)], fill=OAK_LIGHT, width=2)
    d.polygon([(12, 10), (17, 9), (17, 14), (13, 14)], fill=STEEL_LIGHT)
    d.point((16, 10), fill=COPPER_LIGHT)
    save_png(img, "item/lumberjack_stump.png")

    # 7. Angler Dock Post (rope-wrapped piling + hanging glowing lantern + rod)
    img = new_32()
    d = ImageDraw.Draw(img)
    # Timber post
    d.rectangle([12, 6, 16, 28], fill=OAK_MID)
    d.rectangle([12, 25, 16, 28], fill=MOSS_MID)
    # Coiled rope bands
    for ry in (15, 17, 19):
        d.line([(11, ry), (17, ry)], fill=ROPE_LIGHT, width=1)
    # Top bracket arm & hanging warm lantern
    d.line([(14, 7), (23, 7)], fill=COPPER_MID, width=2)
    d.line([(22, 7), (22, 10)], fill=STEEL_DARK, width=1)
    d.rectangle([20, 10, 24, 15], fill=FLAME_GOLD, outline=COPPER_DARK)
    d.rectangle([21, 11, 23, 14], fill=FLAME_WHITE)
    # Leaning fishing rod & wicker creel
    d.line([(9, 26), (5, 8)], fill=OAK_LIGHT, width=1)
    d.line([(5, 8), (5, 16)], fill=(210, 230, 240, 220), width=1)
    d.rectangle([17, 22, 23, 27], fill=ROPE_MID, outline=ROPE_DARK)
    save_png(img, "item/angler_dock_post.png")

    # 8. Guard Watch Post (stone pillar + shield plaque + blazing watch brazier)
    img = new_32()
    d = ImageDraw.Draw(img)
    draw_iso_base(d, DEEPSLATE_LIGHT, DEEPSLATE_MID, DEEPSLATE_DARK, y_top=24, h=3, half_w=9)
    # Pillar shaft
    d.rectangle([13, 10, 18, 25], fill=DEEPSLATE_MID)
    d.rectangle([13, 10, 14, 25], fill=DEEPSLATE_LIGHT)
    # Front crimson & gold shield plaque
    d.rectangle([12, 14, 19, 21], fill=CRIMSON_MID, outline=GOLD_MID)
    d.line([(15, 15), (15, 20)], fill=GOLD_LIGHT, width=1)
    d.line([(13, 17), (18, 17)], fill=GOLD_LIGHT, width=1)
    # Copper watch brazier & flame
    d.rectangle([10, 8, 21, 11], fill=COPPER_MID)
    d.polygon([(12, 8), (15, 2), (19, 8)], fill=FLAME_ORANGE)
    d.polygon([(13, 8), (15, 4), (17, 8)], fill=FLAME_BRIGHT)
    save_png(img, "item/guard_watch_post.png")

    # 9. Mystic Altar (stepped rune pedestal + hovering amethyst crystal)
    img = new_32()
    d = ImageDraw.Draw(img)
    draw_iso_base(d, DEEPSLATE_LIGHT, DEEPSLATE_MID, DEEPSLATE_DARK, y_top=23, h=4, half_w=10)
    # Pedestal & rune collar
    d.rectangle([11, 15, 20, 23], fill=DEEPSLATE_MID)
    d.rectangle([10, 14, 21, 16], fill=GOLD_MID)
    d.line([(12, 18), (19, 18)], fill=AMETHYST_LIGHT, width=1)
    # Floating faceted amethyst crystal
    d.polygon([(16, 2), (20, 7), (19, 12), (16, 14), (13, 12), (12, 7)], fill=AMETHYST_MID)
    d.line([(16, 3), (16, 12)], fill=AMETHYST_CORE, width=1)
    d.line([(14, 5), (14, 10)], fill=AMETHYST_LIGHT, width=1)
    save_png(img, "item/mystic_altar.png")

    # 10. Builder Drafting Table (cross-legged desk + tilted parchment blueprint)
    img = new_32()
    d = ImageDraw.Draw(img)
    # Cross-braced dark oak legs
    d.line([(7, 27), (10, 16)], fill=DARK_OAK_DARK, width=2)
    d.line([(24, 27), (21, 16)], fill=DARK_OAK_DARK, width=2)
    d.line([(9, 24), (22, 24)], fill=OAK_MID, width=1)
    # Sloped oak tabletop & blueprint
    d.polygon([(5, 16), (16, 10), (27, 14), (16, 20)], fill=OAK_LIGHT)
    d.polygon([(8, 15), (16, 11), (24, 14), (16, 18)], fill=PARCHMENT_LIGHT)
    d.line([(12, 15), (19, 14)], fill=INK_BLUE, width=1)
    d.line([(14, 13), (18, 16)], fill=INK_BLUE, width=1)
    # Copper tacks
    d.point((16, 12), fill=COPPER_MID)
    d.point((16, 17), fill=COPPER_MID)
    # Supply crate under desk
    d.rectangle([13, 21, 18, 26], fill=OAK_MID, outline=DARK_OAK_DARK)
    save_png(img, "item/builder_drafting_table.png")


def main() -> None:
    mods = generate_modular_block_textures()
    generate_particle_textures(mods)
    generate_item_sprites()
    print("Generated all 10 WorkStation textures, particle icons, and 32x32 item sprites.")


if __name__ == "__main__":
    main()
