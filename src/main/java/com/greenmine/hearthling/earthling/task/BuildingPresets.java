package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates deterministic building blueprints (Small Shelter, Mining Outpost, Watchtower, Wall, Platform, Custom Room).
 */
public final class BuildingPresets {
    public record Bounds(BlockPos min, BlockPos max) {}

    private BuildingPresets() {}

    public static Bounds computeBounds(BlockPos origin, Direction forward, TaskSettings settings) {
        if (origin == null) return new Bounds(BlockPos.ZERO, BlockPos.ZERO);
        if (settings != null && settings.getBuildingPreset() == TaskSettings.BuildingPreset.WALL && settings.hasWallEnd()) {
            BlockPos end = settings.getWallEndPos();
            int h = Math.max(1, settings.getBuildHeight());
            return new Bounds(
                    new BlockPos(
                            Math.min(origin.getX(), end.getX()),
                            Math.min(origin.getY(), end.getY()),
                            Math.min(origin.getZ(), end.getZ())
                    ),
                    new BlockPos(
                            Math.max(origin.getX(), end.getX()),
                            Math.max(origin.getY(), end.getY()) + h - 1,
                            Math.max(origin.getZ(), end.getZ())
                    )
            );
        }
        int[] dims = resolveDimensions(settings);
        int w = dims[0];
        int h = dims[1];
        int d = dims[2];
        Direction dir = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;
        Direction right = dir.getClockWise();
        int minRight = -(w - 1) / 2;
        int maxRight = minRight + w - 1;

        BlockPos c1 = origin.relative(right, minRight);
        BlockPos c2 = origin.relative(right, maxRight).relative(dir, d - 1).above(h - 1);
        return new Bounds(
                new BlockPos(Math.min(c1.getX(), c2.getX()), Math.min(c1.getY(), c2.getY()), Math.min(c1.getZ(), c2.getZ())),
                new BlockPos(Math.max(c1.getX(), c2.getX()), Math.max(c1.getY(), c2.getY()), Math.max(c1.getZ(), c2.getZ()))
        );
    }

    public static int[] resolveDimensions(TaskSettings settings) {
        if (settings == null) return new int[]{5, 4, 5};
        return switch (settings.getBuildingPreset()) {
            case SMALL_SHELTER -> new int[]{5, 4, 5};
            case MINING_OUTPOST -> new int[]{7, 5, 7};
            case WATCHTOWER -> new int[]{5, 9, 5};
            case WALL -> new int[]{Math.max(2, settings.getBuildWidth()), Math.max(1, settings.getBuildHeight()), 1};
            case PLATFORM -> new int[]{Math.max(2, settings.getBuildWidth()), 1, Math.max(2, settings.getBuildDepth())};
            case CUSTOM_ROOM -> settings.isBuildRoomSolid()
                    ? new int[]{
                            Math.max(2, settings.getBuildWidth()),
                            Math.max(1, settings.getBuildHeight()),
                            Math.max(2, settings.getBuildDepth())
                    }
                    : new int[]{
                            Math.max(3, settings.getBuildWidth()),
                            Math.max(3, settings.getBuildHeight()),
                            Math.max(3, settings.getBuildDepth())
                    };
        };
    }

    public static List<PlanStep> generatePlacementSteps(BlockPos origin, Direction forward, TaskSettings settings) {
        if (origin == null || settings == null) return List.of();
        Direction dir = (forward != null && forward.getAxis().isHorizontal()) ? forward : Direction.NORTH;
        Direction right = dir.getClockWise();
        int[] dims = resolveDimensions(settings);
        int w = dims[0];
        int h = dims[1];
        int d = dims[2];
        int minRight = -(w - 1) / 2;

        return switch (settings.getBuildingPreset()) {
            case SMALL_SHELTER -> buildEnclosedRoom(origin, dir, right, minRight, w, h, d, true, true);
            case MINING_OUTPOST -> buildEnclosedRoom(origin, dir, right, minRight, w, h, d, true, true);
            case WATCHTOWER -> buildWatchtower(origin, dir, right, minRight, w, h, d);
            case WALL -> settings.hasWallEnd()
                    ? buildWallLine(origin, settings.getWallEndPos(), dir, h)
                    : buildSolidWall(origin, dir, right, minRight, w, h);
            case PLATFORM -> buildPlatform(origin, dir, right, minRight, w, d);
            case CUSTOM_ROOM -> settings.isBuildRoomSolid()
                    ? buildSolidBox(origin, dir, right, minRight, w, h, d)
                    : buildEnclosedRoom(origin, dir, right, minRight, w, h, d, true, false);
        };
    }

    private static BlockPos toWorld(BlockPos origin, Direction dir, Direction right, int minRight, int lx, int ly, int lz) {
        return origin.relative(right, minRight + lx).relative(dir, lz).above(ly);
    }

    private static List<PlanStep> buildSolidBox(
            BlockPos origin, Direction dir, Direction right, int minRight, int w, int h, int d
    ) {
        List<PlanStep> steps = new ArrayList<>(w * h * d);
        for (int ly = 0; ly < h; ly++) {
            for (int lz = d - 1; lz >= 0; lz--) {
                for (int lx = 0; lx < w; lx++) {
                    steps.add(PlanStep.placeBuilding(
                            toWorld(origin, dir, right, minRight, lx, ly, lz),
                            dir,
                            PlanStep.MaterialHint.ANY_SOLID
                    ));
                }
            }
        }
        return steps;
    }

    private static List<PlanStep> buildPlatform(BlockPos origin, Direction dir, Direction right, int minRight, int w, int d) {
        List<PlanStep> steps = new ArrayList<>(w * d);
        for (int lz = d - 1; lz >= 0; lz--) {
            for (int lx = 0; lx < w; lx++) {
                steps.add(PlanStep.placeBuilding(
                        toWorld(origin, dir, right, minRight, lx, 0, lz),
                        dir,
                        PlanStep.MaterialHint.STONE_OR_COBBLESTONE
                ));
            }
        }
        return steps;
    }

    public static List<BlockPos> generateWallLineColumns(BlockPos start, BlockPos end) {
        if (start == null && end == null) return List.of();
        if (start == null) return List.of(end.immutable());
        if (end == null) return List.of(start.immutable());

        int x0 = start.getX();
        int z0 = start.getZ();
        int x1 = end.getX();
        int z1 = end.getZ();

        int dx = Math.abs(x1 - x0);
        int dz = Math.abs(z1 - z0);
        int sx = x0 < x1 ? 1 : -1;
        int sz = z0 < z1 ? 1 : -1;
        int err = dx - dz;

        List<int[]> xzPoints = new ArrayList<>(Math.max(dx, dz) + 1);
        int cx = x0;
        int cz = z0;
        while (true) {
            xzPoints.add(new int[]{cx, cz});
            if (cx == x1 && cz == z1) break;
            int e2 = 2 * err;
            if (e2 > -dz) {
                err -= dz;
                cx += sx;
            }
            if (e2 < dx) {
                err += dx;
                cz += sz;
            }
        }

        int totalSteps = Math.max(1, xzPoints.size() - 1);
        List<BlockPos> cols = new ArrayList<>(xzPoints.size());
        for (int i = 0; i < xzPoints.size(); i++) {
            int[] pt = xzPoints.get(i);
            int y = start.getY() == end.getY()
                    ? start.getY()
                    : (int) Math.round(start.getY() + ((double) (end.getY() - start.getY()) * i) / totalSteps);
            cols.add(new BlockPos(pt[0], y, pt[1]));
        }
        return cols;
    }

    private static List<PlanStep> buildWallLine(BlockPos start, BlockPos end, Direction dir, int h) {
        List<BlockPos> columns = generateWallLineColumns(start, end);
        List<PlanStep> steps = new ArrayList<>(columns.size() * h);
        for (int ly = 0; ly < h; ly++) {
            for (BlockPos col : columns) {
                steps.add(PlanStep.placeBuilding(
                        col.above(ly),
                        dir,
                        PlanStep.MaterialHint.STONE_OR_COBBLESTONE
                ));
            }
        }
        return steps;
    }

    private static List<PlanStep> buildSolidWall(BlockPos origin, Direction dir, Direction right, int minRight, int w, int h) {
        List<PlanStep> steps = new ArrayList<>(w * h);
        for (int ly = 0; ly < h; ly++) {
            for (int lx = 0; lx < w; lx++) {
                steps.add(PlanStep.placeBuilding(
                        toWorld(origin, dir, right, minRight, lx, ly, 0),
                        dir,
                        PlanStep.MaterialHint.STONE_OR_COBBLESTONE
                ));
            }
        }
        return steps;
    }

    private static List<PlanStep> buildEnclosedRoom(
            BlockPos origin, Direction dir, Direction right, int minRight,
            int w, int h, int d, boolean withWindows, boolean withInteriorTorches
    ) {
        List<PlanStep> steps = new ArrayList<>();
        int doorX = w / 2;

        for (int ly = 0; ly < h; ly++) {
            for (int lz = 0; lz < d; lz++) {
                for (int lx = 0; lx < w; lx++) {
                    boolean isFloor = (ly == 0);
                    boolean isRoof = (ly == h - 1);
                    boolean isPerimeter = (lx == 0 || lx == w - 1 || lz == 0 || lz == d - 1);

                    if (!isFloor && !isRoof && !isPerimeter) {
                        continue;
                    }

                    // Front doorway opening (2 blocks tall at y=1..2)
                    if (lz == 0 && lx == doorX && (ly == 1 || ly == 2) && h >= 4) {
                        continue;
                    }
                    if (lz == 0 && lx == doorX && ly == 1 && h == 3) {
                        continue;
                    }

                    // Side windows at y=2 when enabled
                    if (withWindows && h >= 4 && ly == 2 && (lx == 0 || lx == w - 1) && lz == d / 2) {
                        steps.add(PlanStep.placeBuilding(
                                toWorld(origin, dir, right, minRight, lx, ly, lz),
                                dir,
                                PlanStep.MaterialHint.GLASS
                        ));
                        continue;
                    }

                    PlanStep.MaterialHint hint = isFloor
                            ? PlanStep.MaterialHint.STONE_OR_COBBLESTONE
                            : (isRoof ? PlanStep.MaterialHint.WOOD_OR_PLANK : PlanStep.MaterialHint.STONE_OR_COBBLESTONE);
                    steps.add(PlanStep.placeBuilding(toWorld(origin, dir, right, minRight, lx, ly, lz), dir, hint));
                }
            }
        }

        if (withInteriorTorches && w >= 4 && d >= 4 && h >= 3) {
            steps.add(PlanStep.placeTorch(toWorld(origin, dir, right, minRight, 1, 1, 1)));
            steps.add(PlanStep.placeTorch(toWorld(origin, dir, right, minRight, w - 2, 1, d - 2)));
        }
        return steps;
    }

    private static List<PlanStep> buildWatchtower(
            BlockPos origin, Direction dir, Direction right, int minRight, int w, int h, int d
    ) {
        List<PlanStep> steps = new ArrayList<>();
        int doorX = w / 2;
        int lookoutFloorY = Math.max(4, h - 3);

        for (int ly = 0; ly < h; ly++) {
            for (int lz = 0; lz < d; lz++) {
                for (int lx = 0; lx < w; lx++) {
                    boolean isPerimeter = (lx == 0 || lx == w - 1 || lz == 0 || lz == d - 1);
                    boolean isBaseFloor = (ly == 0);
                    boolean isLookoutFloor = (ly == lookoutFloorY);
                    boolean isTopRim = (ly == h - 1);

                    if (isTopRim) {
                        // Crenellations on outer perimeter corners & midpoints
                        if (isPerimeter && ((lx + lz) % 2 == 0)) {
                            steps.add(PlanStep.placeBuilding(
                                    toWorld(origin, dir, right, minRight, lx, ly, lz),
                                    dir,
                                    PlanStep.MaterialHint.STONE_OR_COBBLESTONE
                            ));
                        }
                        continue;
                    }

                    if (!isBaseFloor && !isLookoutFloor && !isPerimeter) {
                        // Interior corner stepping blocks up to lookout floor
                        if (ly > 0 && ly < lookoutFloorY) {
                            int corner = ly % 4;
                            boolean stepBlock = (corner == 1 && lx == 1 && lz == d - 2)
                                    || (corner == 2 && lx == w - 2 && lz == d - 2)
                                    || (corner == 3 && lx == w - 2 && lz == 1)
                                    || (corner == 0 && lx == 1 && lz == 1);
                            if (stepBlock) {
                                steps.add(PlanStep.placeBuilding(
                                        toWorld(origin, dir, right, minRight, lx, ly, lz),
                                        dir,
                                        PlanStep.MaterialHint.WOOD_OR_PLANK
                                ));
                            }
                        }
                        continue;
                    }

                    // Leave ladder/stair shaft opening on lookout floor corner
                    if (isLookoutFloor && lx == 1 && lz == 1) {
                        continue;
                    }
                    // Ground doorway
                    if (lz == 0 && lx == doorX && (ly == 1 || ly == 2)) {
                        continue;
                    }
                    // Lookout windows
                    if (ly == lookoutFloorY + 1 && isPerimeter && (lx == w / 2 || lz == d / 2)) {
                        continue;
                    }

                    PlanStep.MaterialHint hint = (isLookoutFloor)
                            ? PlanStep.MaterialHint.WOOD_OR_PLANK
                            : PlanStep.MaterialHint.STONE_OR_COBBLESTONE;
                    steps.add(PlanStep.placeBuilding(toWorld(origin, dir, right, minRight, lx, ly, lz), dir, hint));
                }
            }
        }

        steps.add(PlanStep.placeTorch(toWorld(origin, dir, right, minRight, w / 2, 1, d / 2)));
        steps.add(PlanStep.placeTorch(toWorld(origin, dir, right, minRight, w / 2, lookoutFloorY + 1, d / 2)));
        return steps;
    }
}
