package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * Samples a top-down terrain color grid for the Rune Stone map with strict Bright Aura Fog of War:
 * cells inside Bright Aura render brightly; cells outside Bright Aura render pure black (0xFF000000).
 */
public final class MapSliceSampler {
    public static final int GRID_SIZE = 80;
    public static final int FOG_BLACK = 0xFF000000;

    private MapSliceSampler() {}

    public static int[] sampleSlice(
            ServerLevel level,
            PlayerSettlement settlement,
            int centerX,
            int sliceY,
            int centerZ,
            int step,
            boolean surfaceMode
    ) {
        int clampedStep = Math.max(1, Math.min(4, step));
        int[] pixels = new int[GRID_SIZE * GRID_SIZE];
        if (level == null || settlement == null) {
            java.util.Arrays.fill(pixels, FOG_BLACK);
            return pixels;
        }

        String dim = level.dimension().location().toString();
        java.util.List<BrightAuraService.MobileAuraSource> mobileAuras = BrightAuraService.collectMobileAuraSources(
                level.getServer(), settlement.getOwnerUuid());
        int half = GRID_SIZE / 2;
        int minWx = centerX - half * clampedStep;
        int maxWx = centerX + (GRID_SIZE - 1 - half) * clampedStep;
        int minWz = centerZ - half * clampedStep;
        int maxWz = centerZ + (GRID_SIZE - 1 - half) * clampedStep;

        AuraSliceIndex auraIndex = buildAuraSliceIndex(settlement, dim, mobileAuras, minWx, maxWx, minWz, maxWz);
        if (auraIndex.isEmpty()) {
            java.util.Arrays.fill(pixels, FOG_BLACK);
            return pixels;
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int gz = 0; gz < GRID_SIZE; gz++) {
            int wz = centerZ + (gz - half) * clampedStep;
            for (int gx = 0; gx < GRID_SIZE; gx++) {
                int wx = centerX + (gx - half) * clampedStep;
                int idx = gz * GRID_SIZE + gx;

                if (surfaceMode) {
                    if (!auraIndex.containsXZ(wx, wz)) {
                        pixels[idx] = FOG_BLACK;
                        continue;
                    }
                } else {
                    if (!auraIndex.containsXYZ(wx, sliceY, wz)) {
                        pixels[idx] = FOG_BLACK;
                        continue;
                    }
                }

                cursor.set(wx, sliceY, wz);
                if (!level.isLoaded(cursor)) {
                    pixels[idx] = 0xFF1A1E28;
                    continue;
                }

                int sampleY = sliceY;
                if (surfaceMode) {
                    int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
                    sampleY = Math.max(level.getMinBuildHeight(), Math.min(level.getMaxBuildHeight() - 1, topY));
                    if (!auraIndex.containsXYZ(wx, sampleY, wz)) {
                        pixels[idx] = FOG_BLACK;
                        continue;
                    }
                }
                cursor.set(wx, sampleY, wz);
                BlockState state = level.getBlockState(cursor);
                if (!surfaceMode && state.isAir()) {
                    // Look slightly down for cave floor color so underground mining slices are readable
                    cursor.setY(sampleY - 1);
                    BlockState below = level.getBlockState(cursor);
                    if (!below.isAir()) {
                        pixels[idx] = brightenColor(below.getMapColor(level, cursor).col, 0.78f);
                    } else {
                        pixels[idx] = 0xFF161B26;
                    }
                    continue;
                }

                MapColor mc = state.getMapColor(level, cursor);
                int baseRgb = mc != null && mc.col != 0 ? mc.col : 0x5A6577;
                pixels[idx] = brightenColor(baseRgb, 1.18f);
            }
        }
        return pixels;
    }

    /**
     * Compact primitive-array spatial index of Bright Aura circles intersecting a map slice,
     * eliminating repeated dimension string comparisons and out-of-viewport checks over 6,400 cells.
     */
    public static final class AuraSliceIndex {
        private final int[] xs;
        private final int[] ys;
        private final int[] zs;
        private final long[] rSq;
        private final int[] yRadii;
        private final int count;

        AuraSliceIndex(int[] xs, int[] ys, int[] zs, long[] rSq, int[] yRadii, int count) {
            this.xs = xs;
            this.ys = ys;
            this.zs = zs;
            this.rSq = rSq;
            this.yRadii = yRadii;
            this.count = count;
        }

        public boolean isEmpty() {
            return count == 0;
        }

        public int size() {
            return count;
        }

        public boolean containsXZ(int x, int z) {
            for (int i = 0; i < count; i++) {
                long dx = (long) x - xs[i];
                long dz = (long) z - zs[i];
                if (dx * dx + dz * dz <= rSq[i]) {
                    return true;
                }
            }
            return false;
        }

        public boolean containsXYZ(int x, int y, int z) {
            for (int i = 0; i < count; i++) {
                if (Math.abs(y - ys[i]) > yRadii[i]) continue;
                long dx = (long) x - xs[i];
                long dz = (long) z - zs[i];
                if (dx * dx + dz * dz <= rSq[i]) {
                    return true;
                }
            }
            return false;
        }
    }

    public static AuraSliceIndex buildAuraSliceIndex(
            PlayerSettlement settlement,
            String dimension,
            java.util.Collection<BrightAuraService.MobileAuraSource> mobileSources,
            int minWx,
            int maxWx,
            int minWz,
            int maxWz
    ) {
        if (settlement == null || dimension == null) {
            return new AuraSliceIndex(new int[0], new int[0], new int[0], new long[0], new int[0], 0);
        }
        int cap = 1 + settlement.getBrightTorches().size() + (mobileSources != null ? mobileSources.size() : 0);
        int[] xs = new int[cap];
        int[] ys = new int[cap];
        int[] zs = new int[cap];
        long[] rSq = new long[cap];
        int[] yRadii = new int[cap];
        int count = 0;

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            if (intersectsRect(tp.getX(), tp.getZ(), BrightAuraService.TOTEM_AURA_RADIUS, minWx, maxWx, minWz, maxWz)) {
                xs[count] = tp.getX();
                ys[count] = tp.getY();
                zs[count] = tp.getZ();
                rSq[count] = (long) BrightAuraService.TOTEM_AURA_RADIUS * BrightAuraService.TOTEM_AURA_RADIUS;
                yRadii[count] = BrightAuraService.TOTEM_AURA_Y_RADIUS;
                count++;
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed() || !dimension.equals(torch.getDimension())) continue;
            BlockPos bp = torch.getPos();
            int r = torch.getEffectiveRadius();
            if (intersectsRect(bp.getX(), bp.getZ(), r, minWx, maxWx, minWz, maxWz)) {
                xs[count] = bp.getX();
                ys[count] = bp.getY();
                zs[count] = bp.getZ();
                rSq[count] = (long) r * r;
                yRadii[count] = torch.getEffectiveYRadius();
                count++;
            }
        }

        if (mobileSources != null) {
            for (BrightAuraService.MobileAuraSource source : mobileSources) {
                if (source == null || source.pos() == null || !dimension.equals(source.dimension())) continue;
                int r = source.radius();
                if (intersectsRect(source.pos().getX(), source.pos().getZ(), r, minWx, maxWx, minWz, maxWz)) {
                    xs[count] = source.pos().getX();
                    ys[count] = source.pos().getY();
                    zs[count] = source.pos().getZ();
                    rSq[count] = (long) r * r;
                    yRadii[count] = source.yRadius();
                    count++;
                }
            }
        }
        return new AuraSliceIndex(xs, ys, zs, rSq, yRadii, count);
    }

    private static boolean intersectsRect(int cx, int cz, int radius, int minX, int maxX, int minZ, int maxZ) {
        int clampedX = Math.max(minX, Math.min(cx, maxX));
        int clampedZ = Math.max(minZ, Math.min(cz, maxZ));
        long dx = (long) cx - clampedX;
        long dz = (long) cz - clampedZ;
        return dx * dx + dz * dz <= (long) radius * radius;
    }

    private static int brightenColor(int rgb, float factor) {
        int r = Math.min(255, Math.max(18, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(18, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(18, Math.round((rgb & 0xFF) * factor)));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
