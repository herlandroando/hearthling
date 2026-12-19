"""
Generates the 512x512 cel-shaded texture atlas for Earthling automatic 3D role accessories:
  src/main/resources/assets/hearthling/textures/entity/earthling_accessories.png

Atlas grid: 4x4 tiles of 128x128 px each (padded by 2px inside each tile):
  (0,0) CHEF_WHITE   - Soft pleated cream-white chef toque cloth
  (1,0) CHEF_BAND    - Warm terracotta-red & gold chef hat band
  (2,0) STRAW_WEAVE  - Golden woven straw texture for Farmer sun hat
  (3,0) FARM_RIBBON  - Mossy emerald ribbon with subtle stitch
  (0,1) MINER_YELLOW - Cel-shaded golden-yellow miner hard hat shell
  (1,1) MINER_COPPER - Brushed copper trim & lamp housing
  (2,1) MINER_LAMP   - Glowing warm-cyan/amber crystal headlamp lens
  (3,1) GUARD_IRON   - Polished astral-iron knight crest steel
  (0,2) GUARD_PLUME  - Crimson-rose feathered knight plume
  (1,2) GUARD_GEM    - Faceted glowing amethyst emblem
  (2,2) BARN_LEATHER - Warm saddle-brown rancher hat leather
  (3,2) BARN_BAND    - Stitched braided tan & brass hatband
  (0,3) BUILD_AMETH  - Deep astral-amethyst foreman builder cap
  (1,3) FOREST_WOOL  - Cozy knit forest-green lumberjack beanie
  (2,3) STORAGE_NAVY - Deep indigo-slate quartermaster cap
  (3,3) GOLD_TRIM    - Warm brushed gold badge & visor trim
"""
from pathlib import Path
from PIL import Image, ImageDraw

OUT_PATH = Path("src/main/resources/assets/hearthling/textures/entity/earthling_accessories.png")
SIZE = 512
TILE = 128


def lerp(a, b, t):
    return int(a + (b - a) * t)


def fill_grad(img, tx, ty, top_rgb, bot_rgb):
    x0, y0 = tx * TILE, ty * TILE
    px = img.load()
    for dy in range(TILE):
        t = dy / (TILE - 1)
        r = lerp(top_rgb[0], bot_rgb[0], t)
        g = lerp(top_rgb[1], bot_rgb[1], t)
        b = lerp(top_rgb[2], bot_rgb[2], t)
        for dx in range(TILE):
            px[x0 + dx, y0 + dy] = (r, g, b, 255)


def main():
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # (0,0) CHEF_WHITE - pleated cream-white cloth
    fill_grad(img, 0, 0, (252, 250, 245), (224, 220, 212))
    for i in range(8, TILE, 16):
        d.line([(i, 0), (i, TILE)], fill=(208, 203, 195, 255), width=2)
        d.line([(i + 2, 0), (i + 2, TILE)], fill=(255, 255, 255, 255), width=2)

    # (1,0) CHEF_BAND - warm crimson/terracotta band with gold stripe
    fill_grad(img, 1, 0, (198, 62, 58), (154, 40, 42))
    d.rectangle([128, 96, 255, 110], fill=(238, 196, 98, 255))

    # (2,0) STRAW_WEAVE - golden woven straw
    fill_grad(img, 2, 0, (238, 204, 118), (206, 166, 82))
    for y in range(0, TILE, 12):
        d.line([(256, y), (383, y)], fill=(184, 144, 66, 255), width=2)
        offset = 8 if (y // 12) % 2 == 0 else 0
        for x in range(256 + offset, 384, 16):
            d.rectangle([x, y + 2, x + 7, y + 9], fill=(246, 218, 138, 255))

    # (3,0) FARM_RIBBON - mossy emerald ribbon
    fill_grad(img, 3, 0, (78, 168, 96), (52, 128, 70))
    for x in range(384 + 6, 512, 12):
        d.rectangle([x, 58, x + 5, 64], fill=(162, 232, 150, 255))

    # (0,1) MINER_YELLOW - cel-shaded miner hard hat
    fill_grad(img, 0, 1, (248, 206, 68), (212, 158, 34))
    d.rectangle([0, 128 + 14, 127, 128 + 30], fill=(255, 232, 128, 255))
    d.line([(64, 128), (64, 255)], fill=(186, 134, 24, 255), width=3)

    # (1,1) MINER_COPPER - brushed copper trim
    fill_grad(img, 1, 1, (214, 126, 74), (156, 82, 46))
    d.rectangle([128, 128 + 20, 255, 128 + 32], fill=(238, 162, 110, 255))

    # (2,1) MINER_LAMP - bright crystal headlamp lens
    fill_grad(img, 2, 1, (255, 252, 210), (190, 244, 255))
    d.ellipse([256 + 18, 128 + 18, 384 - 18, 256 - 18], fill=(255, 255, 245, 255), outline=(120, 224, 255, 255), width=6)

    # (3,1) GUARD_IRON - polished astral iron
    fill_grad(img, 3, 1, (186, 198, 216), (116, 128, 148))
    d.rectangle([384, 128 + 16, 511, 128 + 28], fill=(224, 234, 248, 255))

    # (0,2) GUARD_PLUME - crimson feathered plume
    fill_grad(img, 0, 2, (238, 64, 84), (162, 28, 48))
    for i in range(10, TILE, 14):
        d.line([(i, 256), (i + 12, 383)], fill=(252, 118, 128, 255), width=2)

    # (1,2) GUARD_GEM - faceted amethyst gem
    fill_grad(img, 1, 2, (206, 134, 255), (126, 58, 196))
    d.polygon([(192, 270), (242, 320), (192, 370), (142, 320)], fill=(232, 184, 255, 255))

    # (2,2) BARN_LEATHER - warm rancher leather
    fill_grad(img, 2, 2, (166, 108, 66), (118, 72, 42))
    for y in range(256 + 8, 384, 18):
        d.line([(256, y), (383, y)], fill=(138, 86, 50, 255), width=1)

    # (3,2) BARN_BAND - braided tan band with brass buckle accent
    fill_grad(img, 3, 2, (108, 66, 38), (82, 48, 26))
    for x in range(384 + 4, 512, 14):
        d.rectangle([x, 256 + 52, x + 8, 256 + 74], fill=(214, 168, 92, 255))

    # (0,3) BUILD_AMETH - astral amethyst foreman cap
    fill_grad(img, 0, 3, (156, 94, 212), (104, 58, 158))
    d.rectangle([0, 384 + 18, 127, 384 + 32], fill=(196, 142, 246, 255))

    # (1,3) FOREST_WOOL - knit forest-green beanie
    fill_grad(img, 1, 3, (74, 148, 88), (46, 102, 60))
    for x in range(128 + 6, 256, 12):
        d.line([(x, 384), (x, 511)], fill=(58, 122, 72, 255), width=3)
    d.rectangle([128, 384 + 92, 255, 511], fill=(186, 76, 58, 255))  # warm lumberjack cuff stripe

    # (2,3) STORAGE_NAVY - quartermaster cap
    fill_grad(img, 2, 3, (64, 88, 134), (40, 56, 92))
    d.rectangle([256, 384 + 14, 383, 384 + 26], fill=(92, 120, 174, 255))

    # (3,3) GOLD_TRIM - brushed gold badge/trim
    fill_grad(img, 3, 3, (250, 212, 98), (196, 150, 48))
    d.rectangle([384 + 24, 384 + 24, 512 - 24, 512 - 24], outline=(255, 240, 176, 255), width=6)

    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    img.save(OUT_PATH)
    print(f"Wrote {OUT_PATH} ({img.size})")


if __name__ == "__main__":
    main()
