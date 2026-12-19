package com.greenmine.hearthling.earthling.task;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Combines footprint clearing (top-down) and preset block placement (bottom-up) for "Make a Building".
 */
public final class BuildingTaskPlanner {
    private BuildingTaskPlanner() {}

    public static List<PlanStep> plan(BlockPos origin, Direction forward, TaskSettings settings) {
        if (origin == null || settings == null) return List.of();

        List<PlanStep> placements = BuildingPresets.generatePlacementSteps(origin, forward, settings);
        List<PlanStep> allSteps = new ArrayList<>();

        if (settings.getBuildingPreset() == TaskSettings.BuildingPreset.WALL && settings.hasWallEnd()) {
            // Clear only blocks overlapping the exact Wall line positions, top-down
            Set<BlockPos> uniquePos = new LinkedHashSet<>(placements.size());
            for (PlanStep p : placements) {
                uniquePos.add(p.pos());
            }
            List<BlockPos> clearOrder = new ArrayList<>(uniquePos);
            clearOrder.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
            for (BlockPos p : clearOrder) {
                allSteps.add(PlanStep.breakBlock(p));
            }
        } else {
            BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(origin, forward, settings);
            // Top-down clearing phase for any obstructions inside the structure's rectangular footprint
            for (int y = bounds.max().getY(); y >= bounds.min().getY(); y--) {
                for (int z = bounds.min().getZ(); z <= bounds.max().getZ(); z++) {
                    for (int x = bounds.min().getX(); x <= bounds.max().getX(); x++) {
                        allSteps.add(PlanStep.breakBlock(new BlockPos(x, y, z)));
                    }
                }
            }
        }

        // Bottom-up placement phase
        allSteps.addAll(placements);
        return allSteps;
    }
}
