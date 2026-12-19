package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure deterministic blueprint generator for the fractured Void Crack ground crater,
 * Earthling-navigable 6-wide Ascending Staircase with gothic support piers and Rune Pillars,
 * jagged floating island underbelly, and Grand Citadel of The Void Weaver.
 */
public final class VoidPalaceBlueprint {
    public static final int STAIR_RISE = 32;
    public static final int STAIR_HALF_WIDTH_LEFT = -3;
    public static final int STAIR_HALF_WIDTH_RIGHT = 2; // 6-wide: -3, -2, -1, 0, 1, 2
    public static final int PALACE_HALF_WIDTH = 13;
    public static final int PALACE_DEPTH = 31;
    public static final int WALL_HEIGHT = 12;
    public static final int CENTRAL_SPIRE_HEIGHT = 38;

    public enum BlockRole {
        AIR,
        OBSIDIAN,
        CRYING_OBSIDIAN,
        DEEPSLATE_BRICKS,
        DEEPSLATE_BRICK_STAIRS,
        DEEPSLATE_TILES,
        DEEPSLATE_TILE_STAIRS,
        DEEPSLATE_TILE_WALL,
        COBBLED_DEEPSLATE,
        POLISHED_BLACKSTONE_BRICKS,
        POLISHED_BLACKSTONE_BRICK_STAIRS,
        POLISHED_BLACKSTONE_BRICK_WALL,
        POLISHED_BLACKSTONE_BRICK_SLAB,
        AMETHYST_BLOCK,
        AMETHYST_CLUSTER,
        PURPLE_STAINED_GLASS,
        MAGENTA_STAINED_GLASS,
        SOUL_LANTERN,
        CHAIN,
        END_ROD,
        RIFT_VEIN_STONE,
        VOID_RUNE_PILLAR
    }

    public enum RitualStage {
        CRATER,
        STAIRCASE,
        CITADEL
    }

    public record Placement(BlockPos pos, BlockRole role) {}

    public record PalacePlan(
            BlockPos riftBase,
            BlockPos palaceCenter,
            BlockPos bossSpawnPos,
            BlockPos skyRiftAnchor,
            BlockPos palaceMin,
            BlockPos palaceMax,
            int palaceStartDist,
            Direction forward,
            List<Placement> placements
    ) {}

    private VoidPalaceBlueprint() {}

    public static PalacePlan generate(BlockPos riftBase, Direction rawForward) {
        BlockPos origin = riftBase != null ? riftBase.immutable() : BlockPos.ZERO;
        Direction forward = (rawForward != null && rawForward.getAxis().isHorizontal())
                ? rawForward : Direction.NORTH;
        Direction right = forward.getClockWise();

        Map<BlockPos, BlockRole> grid = new LinkedHashMap<>();

        // 1. Fractured Ground Void Crater (radius 9) + diagonal obsidian rift spikes
        buildCrater(grid, origin, forward, right);

        // 2. 6-Wide Earthling-Navigable Ascending Staircase + Rune Pillars + Under-Bridge Support Piers
        int dist = 4;
        for (int rise = 1; rise <= STAIR_RISE; rise++) {
            boolean isRunePillarRow = (rise == 1 || rise == 5 || rise == 10 || rise == 15 || rise == 21 || rise == 26 || rise == 31);
            boolean hasSupportColumn = (rise >= 12 && rise % 6 == 0);
            placeStairRow(grid, origin, forward, right, dist, rise, true, isRunePillarRow, hasSupportColumn);
            dist++;
            if (rise == 10 || rise == 21) {
                for (int landing = 0; landing < 2; landing++) {
                    placeStairRow(grid, origin, forward, right, dist, rise, false, false, false);
                    dist++;
                }
            }
        }

        // Top grand threshold bridge landing leading into the Citadel gatehouse
        for (int landing = 0; landing < 4; landing++) {
            placeStairRow(grid, origin, forward, right, dist, STAIR_RISE, false, landing == 2, landing == 1);
            dist++;
        }

        int palaceStartDist = dist;
        BlockPos palaceCenter = origin.relative(forward, palaceStartDist + 14).above(STAIR_RISE);
        BlockPos skyRiftAnchor = palaceCenter.relative(forward, 24).above(26);

        // 3. Jagged Floating Island Underbelly + Detached Sub-Islands
        buildFloatingIsland(grid, origin, forward, right, palaceStartDist);

        // 4. Grand Citadel Courtyard, Gatehouse, Curtain Walls, Buttresses, Towers & Central Spire
        buildCitadel(grid, origin, forward, right, palaceStartDist, palaceCenter);

        // 5. Twin Floating Satellite Side-Turrets & Arched Bridges
        buildFloatingSideTurrets(grid, origin, forward, right, palaceStartDist);

        // Compute bounds across all placements
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        List<Placement> placements = new ArrayList<>(grid.size());
        for (Map.Entry<BlockPos, BlockRole> entry : grid.entrySet()) {
            BlockPos p = entry.getKey().immutable();
            placements.add(new Placement(p, entry.getValue()));
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }

        return new PalacePlan(
                origin,
                palaceCenter.immutable(),
                palaceCenter.above(2).immutable(),
                skyRiftAnchor.immutable(),
                new BlockPos(minX, minY, minZ),
                new BlockPos(maxX, maxY, maxZ),
                palaceStartDist,
                forward,
                List.copyOf(placements)
        );
    }

    /**
     * Classifies a blueprint placement into its 10-second ritual emergence phase.
     */
    public static RitualStage classifyRitualStage(Placement placement, PalacePlan plan) {
        BlockPos pos = placement.pos();
        BlockPos origin = plan.riftBase();
        Direction f = plan.forward();
        int forwardDist = (pos.getX() - origin.getX()) * f.getStepX()
                + (pos.getZ() - origin.getZ()) * f.getStepZ();
        if (forwardDist >= plan.palaceStartDist() - 1) {
            return RitualStage.CITADEL;
        }
        if (forwardDist <= 9 && pos.getY() <= origin.getY() + 7) {
            return RitualStage.CRATER;
        }
        return RitualStage.STAIRCASE;
    }

    private static void buildCrater(Map<BlockPos, BlockRole> grid, BlockPos origin, Direction forward, Direction right) {
        for (int z = -9; z <= 9; z++) {
            for (int w = -9; w <= 9; w++) {
                int distSq = z * z + w * w;
                if (distSq > 84) continue;
                BlockPos base = origin.relative(forward, z).relative(right, w);

                // Radial branching glowing void veins
                boolean isVein = (Math.abs(w) <= 1 && z >= 0 && z <= 5)
                        || (Math.abs(z) == Math.abs(w) && distSq <= 49)
                        || (Math.abs(w) == 2 * Math.abs(z) && distSq <= 55);

                if (distSq <= 10) {
                    // Inner pit at -2
                    grid.put(base.below(2), isVein ? BlockRole.RIFT_VEIN_STONE : BlockRole.CRYING_OBSIDIAN);
                    for (int y = -1; y <= 5; y++) {
                        grid.put(base.offset(0, y, 0), BlockRole.AIR);
                    }
                } else if (distSq <= 38) {
                    // Mid bowl at -1
                    BlockRole floor = isVein ? BlockRole.RIFT_VEIN_STONE
                            : ((Math.abs(w + z) % 3 == 0) ? BlockRole.OBSIDIAN : BlockRole.DEEPSLATE_TILES);
                    grid.put(base.below(1), floor);
                    for (int y = 0; y <= 5; y++) {
                        grid.put(base.above(y), BlockRole.AIR);
                    }
                } else {
                    // Outer shattered rim at 0
                    BlockRole rim = isVein ? BlockRole.RIFT_VEIN_STONE
                            : ((Math.abs(w * 3 + z * 5) % 4 == 0) ? BlockRole.CRYING_OBSIDIAN
                            : ((Math.abs(w + z) % 2 == 0) ? BlockRole.OBSIDIAN : BlockRole.COBBLED_DEEPSLATE));
                    grid.put(base, rim);
                    for (int y = 1; y <= 4; y++) {
                        grid.put(base.above(y), BlockRole.AIR);
                    }
                    if ((Math.abs(w) == 7 && Math.abs(z) == 3) || (Math.abs(z) == 7 && Math.abs(w) == 3)) {
                        grid.put(base.above(), BlockRole.AMETHYST_CLUSTER);
                    }
                }
            }
        }

        // Ceremonial stone entry path from center of crater onto the first stair step
        for (int z = -2; z <= 3; z++) {
            for (int w = STAIR_HALF_WIDTH_LEFT; w <= STAIR_HALF_WIDTH_RIGHT; w++) {
                BlockPos pathPos = origin.relative(forward, z).relative(right, w);
                boolean isCenter = (w == -1 || w == 0);
                grid.put(pathPos.below(), BlockRole.OBSIDIAN);
                grid.put(pathPos, isCenter ? BlockRole.RIFT_VEIN_STONE : BlockRole.DEEPSLATE_TILES);
                for (int clear = 1; clear <= 5; clear++) {
                    grid.put(pathPos.above(clear), BlockRole.AIR);
                }
            }
        }

        // Flanking entrance rune pillars at z = 2
        for (int pw : new int[]{-4, 3}) {
            BlockPos plinth = origin.relative(forward, 2).relative(right, pw);
            grid.put(plinth, BlockRole.OBSIDIAN);
            grid.put(plinth.above(1), BlockRole.VOID_RUNE_PILLAR);
            grid.put(plinth.above(2), BlockRole.VOID_RUNE_PILLAR);
            grid.put(plinth.above(3), BlockRole.VOID_RUNE_PILLAR);
            grid.put(plinth.above(4), BlockRole.POLISHED_BLACKSTONE_BRICKS);
            grid.put(plinth.above(5), BlockRole.AMETHYST_CLUSTER);
        }

        // 6 Angled Diagonal Obsidian Rift Spikes around the crater rim (clear of forward stair corridor)
        int[][] spikeAnchors = {
                {-7, -3, 1, 0, 5},
                {6, -3, -1, 0, 5},
                {-8, 2, 1, 0, 6},
                {7, 2, -1, 0, 6},
                {-5, -6, 1, 1, 4},
                {4, -6, -1, 1, 4}
        };
        for (int[] sp : spikeAnchors) {
            int sw = sp[0], sz = sp[1], tiltW = sp[2], tiltZ = sp[3], height = sp[4];
            for (int h = 0; h < height; h++) {
                int cw = sw - tiltW * (h / 2);
                int cz = sz - tiltZ * (h / 2);
                BlockPos p = origin.relative(forward, cz).relative(right, cw).above(h);
                grid.put(p, (h == height - 1) ? BlockRole.AMETHYST_CLUSTER
                        : ((h % 2 == 0) ? BlockRole.OBSIDIAN : BlockRole.CRYING_OBSIDIAN));
                if (h < height - 2) {
                    grid.put(p.relative(right, tiltW), BlockRole.OBSIDIAN);
                }
            }
        }
    }

    private static void placeStairRow(
            Map<BlockPos, BlockRole> grid,
            BlockPos origin,
            Direction forward,
            Direction right,
            int dist,
            int rise,
            boolean useStairBlock,
            boolean placeRunePillar,
            boolean placeSupportColumn
    ) {
        for (int w = STAIR_HALF_WIDTH_LEFT; w <= STAIR_HALF_WIDTH_RIGHT; w++) {
            BlockPos stepPos = origin.relative(forward, dist).relative(right, w).above(rise);
            boolean isCenterSpine = (w == -1 || w == 0);
            grid.put(stepPos.below(), isCenterSpine ? BlockRole.RIFT_VEIN_STONE : BlockRole.DEEPSLATE_BRICKS);
            grid.put(stepPos.below(2), BlockRole.OBSIDIAN);
            BlockRole stepRole;
            if (useStairBlock) {
                stepRole = isCenterSpine ? BlockRole.POLISHED_BLACKSTONE_BRICK_STAIRS : BlockRole.DEEPSLATE_BRICK_STAIRS;
            } else {
                stepRole = isCenterSpine ? BlockRole.CRYING_OBSIDIAN : BlockRole.DEEPSLATE_TILES;
            }
            grid.put(stepPos, stepRole);
            for (int clear = 1; clear <= 6; clear++) {
                grid.put(stepPos.above(clear), BlockRole.AIR);
            }
        }

        // Flanking safety curbs & polished blackstone walls + periodic Rune Pillars
        for (int railW : new int[]{STAIR_HALF_WIDTH_LEFT - 1, STAIR_HALF_WIDTH_RIGHT + 1}) {
            BlockPos railBase = origin.relative(forward, dist).relative(right, railW).above(rise);
            grid.put(railBase.below(), BlockRole.DEEPSLATE_TILES);
            grid.put(railBase, BlockRole.OBSIDIAN);
            if (placeRunePillar) {
                grid.put(railBase.above(1), BlockRole.VOID_RUNE_PILLAR);
                grid.put(railBase.above(2), BlockRole.VOID_RUNE_PILLAR);
                grid.put(railBase.above(3), BlockRole.VOID_RUNE_PILLAR);
                grid.put(railBase.above(4), BlockRole.POLISHED_BLACKSTONE_BRICKS);
                grid.put(railBase.above(5), (rise % 10 == 0 || rise == STAIR_RISE)
                        ? BlockRole.SOUL_LANTERN : BlockRole.AMETHYST_CLUSTER);
            } else {
                grid.put(railBase.above(1), BlockRole.POLISHED_BLACKSTONE_BRICK_WALL);
            }

            // Gothic under-bridge support piers descending to the ground level
            if (placeSupportColumn) {
                for (int y = rise - 2; y >= -1; y--) {
                    BlockPos colPos = origin.relative(forward, dist).relative(right, railW).above(y);
                    boolean isCapital = (y == rise - 2 || y == 0 || y == -1);
                    grid.put(colPos, isCapital ? BlockRole.POLISHED_BLACKSTONE_BRICKS : BlockRole.DEEPSLATE_BRICKS);
                }
                // Under-arch horizontal crossbeam under the staircase deck
                for (int cw = STAIR_HALF_WIDTH_LEFT; cw <= STAIR_HALF_WIDTH_RIGHT; cw++) {
                    BlockPos archPos = origin.relative(forward, dist).relative(right, cw).above(rise - 3);
                    if (cw == STAIR_HALF_WIDTH_LEFT || cw == STAIR_HALF_WIDTH_RIGHT) {
                        grid.put(archPos, BlockRole.POLISHED_BLACKSTONE_BRICKS);
                    }
                }
            }
        }
    }

    private static void buildFloatingIsland(
            Map<BlockPos, BlockRole> grid,
            BlockPos origin,
            Direction forward,
            Direction right,
            int palaceStartDist
    ) {
        // Tapered craggy floating island underbelly beneath main citadel
        for (int zOff = -1; zOff <= PALACE_DEPTH; zOff++) {
            int curDist = palaceStartDist + zOff;
            for (int w = -PALACE_HALF_WIDTH - 1; w <= PALACE_HALF_WIDTH + 1; w++) {
                double normW = Math.abs(w) / (double) (PALACE_HALF_WIDTH + 1);
                double normZ = Math.abs(zOff - 14.5) / 16.0;
                double radial = Math.sqrt(normW * normW + normZ * normZ);
                if (radial > 1.25) continue;

                int hash = Math.abs((w * 73856093) ^ (zOff * 19349663));
                int jaggedNoise = hash % 3;
                int depth = (int) Math.round(11.0 * Math.max(0.0, 1.0 - radial * 0.78)) - jaggedNoise;
                if (depth < 1) continue;

                BlockPos surface = origin.relative(forward, curDist).relative(right, w).above(STAIR_RISE);
                for (int d = 1; d <= depth; d++) {
                    BlockRole rockRole;
                    if (d == 1) {
                        rockRole = BlockRole.OBSIDIAN;
                    } else if (d == depth && hash % 7 == 0) {
                        rockRole = BlockRole.CRYING_OBSIDIAN;
                    } else if ((d + hash) % 5 == 0) {
                        rockRole = BlockRole.OBSIDIAN;
                    } else if ((d + hash) % 2 == 0) {
                        rockRole = BlockRole.DEEPSLATE_TILES;
                    } else {
                        rockRole = BlockRole.COBBLED_DEEPSLATE;
                    }
                    grid.put(surface.below(d), rockRole);
                }
                if (depth >= 5 && hash % 19 == 0) {
                    grid.put(surface.below(depth + 1), BlockRole.CHAIN);
                    grid.put(surface.below(depth + 2), BlockRole.AMETHYST_CLUSTER);
                }
            }
        }

        // Two detached floating sub-islands hovering below the citadel flanks
        int[][] subIslands = {{-11, 10, -11}, {11, 10, -11}, {0, 22, -13}};
        for (int[] sub : subIslands) {
            int sw = sub[0], sz = sub[1], sy = sub[2];
            for (int dw = -2; dw <= 2; dw++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int r2 = dw * dw + dz * dz;
                    if (r2 > 5) continue;
                    BlockPos top = origin.relative(forward, palaceStartDist + sz + dz).relative(right, sw + dw)
                            .above(STAIR_RISE + sy);
                    grid.put(top, (r2 == 0) ? BlockRole.CRYING_OBSIDIAN : BlockRole.OBSIDIAN);
                    grid.put(top.below(1), BlockRole.COBBLED_DEEPSLATE);
                    if (r2 <= 2) {
                        grid.put(top.below(2), BlockRole.DEEPSLATE_TILES);
                    }
                    if (r2 == 0) {
                        grid.put(top.below(3), BlockRole.OBSIDIAN);
                        grid.put(top.above(1), BlockRole.AMETHYST_CLUSTER);
                    }
                }
            }
        }
    }

    private static void buildCitadel(
            Map<BlockPos, BlockRole> grid,
            BlockPos origin,
            Direction forward,
            Direction right,
            int palaceStartDist,
            BlockPos palaceCenter
    ) {
        // A. Main Courtyard Floor + Open-Sky Air Volume
        for (int zOff = 0; zOff < PALACE_DEPTH; zOff++) {
            int curDist = palaceStartDist + zOff;
            for (int w = -PALACE_HALF_WIDTH; w <= PALACE_HALF_WIDTH; w++) {
                BlockPos floorPos = origin.relative(forward, curDist).relative(right, w).above(STAIR_RISE);
                boolean isOuterRim = Math.abs(w) == PALACE_HALF_WIDTH || zOff == 0 || zOff == PALACE_DEPTH - 1;
                boolean isCrossWalk = (Math.abs(w) <= 1 && zOff >= 1 && zOff <= 24)
                        || (Math.abs(zOff - 14) <= 1 && Math.abs(w) <= 11);
                boolean isCenterRing = Math.abs(w) <= 3 && Math.abs(zOff - 14) <= 3;

                BlockRole floorRole;
                if (isOuterRim) {
                    floorRole = BlockRole.OBSIDIAN;
                } else if (isCenterRing) {
                    floorRole = (Math.abs(w) == 3 || Math.abs(zOff - 14) == 3)
                            ? BlockRole.RIFT_VEIN_STONE : BlockRole.CRYING_OBSIDIAN;
                } else if (isCrossWalk) {
                    floorRole = (w == 0 || zOff == 14) ? BlockRole.RIFT_VEIN_STONE : BlockRole.POLISHED_BLACKSTONE_BRICKS;
                } else {
                    floorRole = ((w + zOff) % 2 == 0) ? BlockRole.DEEPSLATE_TILES : BlockRole.DEEPSLATE_BRICKS;
                }
                grid.put(floorPos, floorRole);

                // Clear vertical courtyard air column generously
                for (int h = 1; h <= 24; h++) {
                    grid.put(floorPos.above(h), BlockRole.AIR);
                }
            }
        }

        // B. Curtain Walls (left/right & rear) with Gothic Lancet Windows & External Buttresses
        for (int zOff = 0; zOff < PALACE_DEPTH; zOff++) {
            int curDist = palaceStartDist + zOff;
            for (int side : new int[]{-PALACE_HALF_WIDTH, PALACE_HALF_WIDTH}) {
                BlockPos base = origin.relative(forward, curDist).relative(right, side).above(STAIR_RISE);
                boolean isWindow = (zOff >= 6 && zOff <= 23) && (zOff % 4 == 2 || zOff % 4 == 3);
                boolean isButtress = (zOff >= 6 && zOff <= 23) && (zOff % 4 == 0);
                boolean isBridgeDoor = (zOff >= 13 && zOff <= 15);

                for (int h = 1; h <= WALL_HEIGHT; h++) {
                    BlockRole wallRole;
                    if (isBridgeDoor && h <= 4) {
                        wallRole = BlockRole.AIR;
                    } else if (isWindow && h >= 3 && h <= WALL_HEIGHT - 3) {
                        wallRole = (h % 2 == 0) ? BlockRole.MAGENTA_STAINED_GLASS : BlockRole.PURPLE_STAINED_GLASS;
                    } else if (h == 1 || h == WALL_HEIGHT) {
                        wallRole = BlockRole.OBSIDIAN;
                    } else {
                        wallRole = (h % 3 == 0) ? BlockRole.POLISHED_BLACKSTONE_BRICKS : BlockRole.DEEPSLATE_BRICKS;
                    }
                    grid.put(base.above(h), wallRole);
                }
                // Crenellated battlements along curtain wall
                if (zOff % 2 == 0) {
                    grid.put(base.above(WALL_HEIGHT + 1), BlockRole.POLISHED_BLACKSTONE_BRICK_SLAB);
                } else {
                    grid.put(base.above(WALL_HEIGHT + 1), BlockRole.POLISHED_BLACKSTONE_BRICK_WALL);
                }

                // Side-Bridge Gothic Gable Arch above zOff = 12..16
                if (zOff >= 12 && zOff <= 16) {
                    int gableH = 3 - Math.abs(zOff - 14);
                    for (int gh = 1; gh <= gableH; gh++) {
                        grid.put(base.above(WALL_HEIGHT + gh),
                                (gh == gableH && zOff == 14) ? BlockRole.AMETHYST_CLUSTER : BlockRole.OBSIDIAN);
                    }
                }

                // External Gothic Buttress Piers
                if (isButtress) {
                    int outSign = side < 0 ? -1 : 1;
                    BlockPos buttressBase = origin.relative(forward, curDist).relative(right, side + outSign).above(STAIR_RISE);
                    grid.put(buttressBase, BlockRole.OBSIDIAN);
                    for (int h = 1; h <= 9; h++) {
                        grid.put(buttressBase.above(h), (h <= 6) ? BlockRole.POLISHED_BLACKSTONE_BRICKS : BlockRole.POLISHED_BLACKSTONE_BRICK_WALL);
                    }
                    grid.put(buttressBase.above(10), BlockRole.AMETHYST_CLUSTER);
                }
            }
        }

        // Front wall (zOff = 0) with Grand Pointed Gothic Gatehouse (6-wide x 7-tall clear)
        for (int w = -PALACE_HALF_WIDTH; w <= PALACE_HALF_WIDTH; w++) {
            BlockPos frontBase = origin.relative(forward, palaceStartDist).relative(right, w).above(STAIR_RISE);
            boolean inGateWidth = (w >= -3 && w <= 2);
            boolean isGatePillar = (w == -4 || w == 3);
            for (int h = 1; h <= WALL_HEIGHT + 3; h++) {
                if (inGateWidth) {
                    int archCeiling = (w == -1 || w == 0) ? 9 : ((w == -2 || w == 1) ? 8 : 7);
                    if (h <= archCeiling) {
                        grid.put(frontBase.above(h), BlockRole.AIR);
                    } else if (h == archCeiling + 1) {
                        grid.put(frontBase.above(h), (w == -1 || w == 0) ? BlockRole.AMETHYST_BLOCK : BlockRole.OBSIDIAN);
                    } else if (h <= 13) {
                        grid.put(frontBase.above(h), BlockRole.POLISHED_BLACKSTONE_BRICKS);
                    }
                } else if (isGatePillar && h <= 12) {
                    grid.put(frontBase.above(h), (h == 1 || h == 12) ? BlockRole.OBSIDIAN : BlockRole.VOID_RUNE_PILLAR);
                } else if (h <= WALL_HEIGHT) {
                    boolean frontWindow = (Math.abs(w) == 6 || Math.abs(w) == 7) && h >= 3 && h <= 8;
                    grid.put(frontBase.above(h), frontWindow ? BlockRole.PURPLE_STAINED_GLASS : BlockRole.DEEPSLATE_BRICKS);
                }
            }
        }
        // Gatehouse Gable Crown + Amethyst Crest above entrance
        for (int step = 0; step < 5; step++) {
            for (int w = -4 + step; w <= 3 - step; w++) {
                BlockPos gablePos = origin.relative(forward, palaceStartDist).relative(right, w).above(STAIR_RISE + 12 + step);
                grid.put(gablePos, (step == 4) ? BlockRole.AMETHYST_BLOCK : BlockRole.OBSIDIAN);
            }
        }
        grid.put(origin.relative(forward, palaceStartDist).relative(right, -1).above(STAIR_RISE + 17), BlockRole.AMETHYST_CLUSTER);
        grid.put(origin.relative(forward, palaceStartDist).relative(right, 0).above(STAIR_RISE + 17), BlockRole.AMETHYST_CLUSTER);

        // C. 4 Corner Gothic Towers (Front Pair height 20, Rear Pair height 27)
        buildTower(grid, origin, forward, right, palaceStartDist, -13, -8, 0, 5, 14, 21);
        buildTower(grid, origin, forward, right, palaceStartDist, 8, 13, 0, 5, 14, 21);
        buildTower(grid, origin, forward, right, palaceStartDist, -13, -8, 25, 30, 18, 27);
        buildTower(grid, origin, forward, right, palaceStartDist, 8, 13, 25, 30, 18, 27);

        // D. Rear Cathedral Apse & Towering Central Keep Spire (height 38 -> +70 above riftBase)
        for (int zOff = 25; zOff <= 30; zOff++) {
            int curDist = palaceStartDist + zOff;
            for (int w = -7; w <= 7; w++) {
                BlockPos apseBase = origin.relative(forward, curDist).relative(right, w).above(STAIR_RISE);
                boolean isShell = Math.abs(w) == 7 || zOff == 25 || zOff == 30;
                boolean isRoseWindow = (zOff == 25 || zOff == 30) && Math.abs(w) <= 3;

                for (int h = 1; h <= 20; h++) {
                    if (isRoseWindow && h >= 5 && h <= 14 && (w * w + (h - 9) * (h - 9) <= 10)) {
                        grid.put(apseBase.above(h), ((w + h) % 2 == 0) ? BlockRole.MAGENTA_STAINED_GLASS : BlockRole.PURPLE_STAINED_GLASS);
                    } else if (isShell) {
                        grid.put(apseBase.above(h), (h == 1 || h == 20) ? BlockRole.OBSIDIAN : BlockRole.POLISHED_BLACKSTONE_BRICKS);
                    } else if (h <= 18) {
                        grid.put(apseBase.above(h), BlockRole.AIR);
                    }
                }
            }
        }
        // Central Keep Spire rising from h = 21 to h = CENTRAL_SPIRE_HEIGHT (38)
        for (int h = 21; h <= CENTRAL_SPIRE_HEIGHT; h++) {
            int radiusW;
            int radiusZ;
            if (h <= 25) {
                radiusW = 4; radiusZ = 2;
            } else if (h <= 29) {
                radiusW = 3; radiusZ = 2;
            } else if (h <= 33) {
                radiusW = 2; radiusZ = 1;
            } else if (h <= 36) {
                radiusW = 1; radiusZ = 1;
            } else {
                radiusW = 0; radiusZ = 0;
            }
            for (int dw = -radiusW; dw <= radiusW; dw++) {
                for (int dz = -radiusZ; dz <= radiusZ; dz++) {
                    boolean edge = Math.abs(dw) == radiusW || Math.abs(dz) == radiusZ;
                    BlockPos p = origin.relative(forward, palaceStartDist + 27 + dz).relative(right, dw).above(STAIR_RISE + h);
                    if (!edge && h < 34) {
                        grid.put(p, BlockRole.AIR);
                        continue;
                    }
                    BlockRole role;
                    if (h == CENTRAL_SPIRE_HEIGHT) {
                        role = BlockRole.END_ROD;
                    } else if (h == CENTRAL_SPIRE_HEIGHT - 1) {
                        role = BlockRole.AMETHYST_BLOCK;
                    } else if (h == 26 || h == 30 || h == 34) {
                        role = BlockRole.AMETHYST_BLOCK;
                    } else if (radiusW >= 2 && dw == 0 && (h % 2 == 0)) {
                        role = BlockRole.PURPLE_STAINED_GLASS;
                    } else {
                        role = (h % 2 == 0) ? BlockRole.OBSIDIAN : BlockRole.POLISHED_BLACKSTONE_BRICKS;
                    }
                    grid.put(p, role);
                }
            }
        }
        // Amethyst spire crown accents around the central keep shoulders
        for (int cw : new int[]{-4, 4}) {
            BlockPos shoulder = origin.relative(forward, palaceStartDist + 27).relative(right, cw).above(STAIR_RISE + 26);
            grid.put(shoulder, BlockRole.AMETHYST_CLUSTER);
        }

        // E. 4 Courtyard Perimeter Rune Sconce Arches (kept at +-9 so central 17x17 arena is completely open)
        int[] sconceW = {-9, 9};
        int[] sconceZ = {6, 22};
        for (int sw : sconceW) {
            for (int sz : sconceZ) {
                BlockPos pillarBase = origin.relative(forward, palaceStartDist + sz).relative(right, sw).above(STAIR_RISE);
                grid.put(pillarBase.above(1), BlockRole.OBSIDIAN);
                grid.put(pillarBase.above(2), BlockRole.VOID_RUNE_PILLAR);
                grid.put(pillarBase.above(3), BlockRole.VOID_RUNE_PILLAR);
                grid.put(pillarBase.above(4), BlockRole.POLISHED_BLACKSTONE_BRICKS);
                grid.put(pillarBase.above(5), BlockRole.SOUL_LANTERN);
            }
        }

        // F. Central Blight Altar (5x5 Crying Obsidian & Rift Vein Stone + Amethyst Core)
        for (int aw = -2; aw <= 2; aw++) {
            for (int az = -2; az <= 2; az++) {
                boolean isCorner = Math.abs(aw) == 2 && Math.abs(az) == 2;
                if (isCorner) continue;
                BlockPos altarPos = palaceCenter.relative(right, aw).relative(forward, az).above(1);
                BlockRole altarRole;
                if (aw == 0 && az == 0) {
                    altarRole = BlockRole.AMETHYST_BLOCK;
                } else if (Math.abs(aw) <= 1 && Math.abs(az) <= 1) {
                    altarRole = BlockRole.CRYING_OBSIDIAN;
                } else {
                    altarRole = BlockRole.RIFT_VEIN_STONE;
                }
                grid.put(altarPos, altarRole);
            }
        }
    }

    private static void buildTower(
            Map<BlockPos, BlockRole> grid,
            BlockPos origin,
            Direction forward,
            Direction right,
            int palaceStartDist,
            int wMin, int wMax,
            int zMin, int zMax,
            int bodyHeight,
            int spireTop
    ) {
        int cw = (wMin + wMax) / 2;
        int cz = (zMin + zMax) / 2;
        for (int zOff = zMin; zOff <= zMax; zOff++) {
            for (int w = wMin; w <= wMax; w++) {
                BlockPos base = origin.relative(forward, palaceStartDist + zOff).relative(right, w).above(STAIR_RISE);
                boolean isEdge = (w == wMin || w == wMax || zOff == zMin || zOff == zMax);
                boolean isCorner = (w == wMin || w == wMax) && (zOff == zMin || zOff == zMax);
                for (int h = 1; h <= bodyHeight; h++) {
                    if (!isEdge) {
                        grid.put(base.above(h), (h == 1 || h == bodyHeight) ? BlockRole.DEEPSLATE_TILES : BlockRole.AIR);
                    } else {
                        boolean isSlit = !isCorner && (w == cw || zOff == cz) && (h >= 4 && h <= bodyHeight - 3);
                        BlockRole role = isSlit ? BlockRole.PURPLE_STAINED_GLASS
                                : (isCorner ? BlockRole.OBSIDIAN
                                : ((h == 1 || h == bodyHeight) ? BlockRole.OBSIDIAN : BlockRole.POLISHED_BLACKSTONE_BRICKS));
                        grid.put(base.above(h), role);
                    }
                }
            }
        }
        // Tapered Gothic Spire Roof above tower
        for (int h = bodyHeight + 1; h <= spireTop; h++) {
            int progress = h - bodyHeight;
            int shrink = progress / 2;
            int r = Math.max(0, 2 - shrink);
            for (int dw = -r; dw <= r; dw++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r >= 2 && Math.abs(dw) == r && Math.abs(dz) == r) continue;
                    BlockPos p = origin.relative(forward, palaceStartDist + cz + dz).relative(right, cw + dw).above(STAIR_RISE + h);
                    BlockRole role = (h == spireTop) ? BlockRole.AMETHYST_CLUSTER
                            : (h == spireTop - 1 ? BlockRole.AMETHYST_BLOCK
                            : ((h % 2 == 0) ? BlockRole.OBSIDIAN : BlockRole.DEEPSLATE_TILES));
                    grid.put(p, role);
                }
            }
        }
    }

    private static void buildFloatingSideTurrets(
            Map<BlockPos, BlockRole> grid,
            BlockPos origin,
            Direction forward,
            Direction right,
            int palaceStartDist
    ) {
        for (int sideSign : new int[]{-1, 1}) {
            // 3-wide arched bridge from w = 14..17 at zOff = 13..15
            for (int step = 14; step <= 17; step++) {
                int w = sideSign * step;
                for (int zOff = 13; zOff <= 15; zOff++) {
                    BlockPos p = origin.relative(forward, palaceStartDist + zOff).relative(right, w).above(STAIR_RISE);
                    grid.put(p.below(), BlockRole.OBSIDIAN);
                    grid.put(p, (zOff == 14) ? BlockRole.RIFT_VEIN_STONE : BlockRole.DEEPSLATE_TILES);
                    if (zOff == 13 || zOff == 15) {
                        grid.put(p.above(1), BlockRole.POLISHED_BLACKSTONE_BRICK_WALL);
                    } else {
                        for (int h = 1; h <= 4; h++) {
                            grid.put(p.above(h), BlockRole.AIR);
                        }
                    }
                }
            }

            // Floating Satellite Bastion Turret (5x5 centered at w = sideSign * 20, zOff = 14)
            int twCenter = sideSign * 20;
            int tzCenter = 14;
            for (int dw = -2; dw <= 2; dw++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int w = twCenter + dw;
                    int zOff = tzCenter + dz;
                    int r2 = dw * dw + dz * dz;
                    BlockPos base = origin.relative(forward, palaceStartDist + zOff).relative(right, w).above(STAIR_RISE);

                    // Craggy floating rock cone underneath the turret
                    int underDepth = (r2 == 0) ? 6 : (r2 <= 2 ? 4 : 2);
                    for (int d = 1; d <= underDepth; d++) {
                        grid.put(base.below(d), (d == 1 || d == underDepth) ? BlockRole.OBSIDIAN : BlockRole.COBBLED_DEEPSLATE);
                    }

                    boolean isEdge = Math.abs(dw) == 2 || Math.abs(dz) == 2;
                    boolean isCorner = Math.abs(dw) == 2 && Math.abs(dz) == 2;
                    boolean isBridgeEntry = (w == twCenter - sideSign * 2) && Math.abs(dz) <= 1;

                    grid.put(base, isEdge ? BlockRole.OBSIDIAN : BlockRole.CRYING_OBSIDIAN);
                    for (int h = 1; h <= 11; h++) {
                        if (isBridgeEntry && h <= 4) {
                            grid.put(base.above(h), BlockRole.AIR);
                        } else if (!isEdge) {
                            grid.put(base.above(h), (h == 11) ? BlockRole.DEEPSLATE_TILES : BlockRole.AIR);
                        } else {
                            boolean win = !isCorner && (dw == 0 || dz == 0) && h >= 3 && h <= 8;
                            grid.put(base.above(h), win ? BlockRole.MAGENTA_STAINED_GLASS
                                    : (isCorner ? BlockRole.VOID_RUNE_PILLAR : BlockRole.POLISHED_BLACKSTONE_BRICKS));
                        }
                    }
                }
            }
            // Turret Amethyst Spire Roof (h = 12..18)
            for (int h = 12; h <= 18; h++) {
                int r = (h <= 13) ? 2 : (h <= 16 ? 1 : 0);
                for (int dw = -r; dw <= r; dw++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (r == 2 && Math.abs(dw) == 2 && Math.abs(dz) == 2) continue;
                        BlockPos p = origin.relative(forward, palaceStartDist + tzCenter + dz)
                                .relative(right, twCenter + dw).above(STAIR_RISE + h);
                        BlockRole role = (h == 18) ? BlockRole.AMETHYST_CLUSTER
                                : (h >= 16 ? BlockRole.AMETHYST_BLOCK : BlockRole.OBSIDIAN);
                        grid.put(p, role);
                    }
                }
            }
            // Turret interior Soul Lantern
            BlockPos lanternPos = origin.relative(forward, palaceStartDist + tzCenter).relative(right, twCenter).above(STAIR_RISE + 5);
            grid.put(lanternPos, BlockRole.SOUL_LANTERN);
        }
    }
}
