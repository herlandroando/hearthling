package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Resolves which chest(s) an Earthling should use across its active Work Area,
 * assigned Storage/other Work Areas, and settlement-wide Storage areas, including
 * direct linked chests and reusable Chest Groups.
 */
public final class WorkAreaChestResolver {
    @FunctionalInterface
    public interface AreaChestScanner {
        BlockPos scanArea(WorkArea area);
    }

    @FunctionalInterface
    public interface GateChestScanner {
        BlockPos scanGate(MineShaftGateRecord gate);
    }

    @FunctionalInterface
    public interface ChestValidator {
        boolean isValid(String dimension, BlockPos pos);
    }

    private WorkAreaChestResolver() {}

    public static BlockPos resolveChestForEarthling(
            PlayerSettlement settlement,
            WorkArea activeArea,
            List<UUID> assignedAreaIds,
            String dimension,
            ChestValidator validator,
            AreaChestScanner scanner
    ) {
        List<BlockPos> all = resolveChestsForEarthling(
                settlement, activeArea, null, assignedAreaIds, dimension, validator, scanner, null
        );
        return all.isEmpty() ? null : all.get(0);
    }

    public static BlockPos resolveChestForEarthling(
            PlayerSettlement settlement,
            WorkArea activeArea,
            MineShaftGateRecord activeGate,
            List<UUID> assignedAreaIds,
            String dimension,
            ChestValidator validator,
            AreaChestScanner scanner,
            GateChestScanner gateScanner
    ) {
        List<BlockPos> all = resolveChestsForEarthling(
                settlement, activeArea, activeGate, assignedAreaIds, dimension, validator, scanner, gateScanner
        );
        return all.isEmpty() ? null : all.get(0);
    }

    public static List<BlockPos> resolveChestsForEarthling(
            PlayerSettlement settlement,
            WorkArea activeArea,
            List<UUID> assignedAreaIds,
            String dimension,
            ChestValidator validator,
            AreaChestScanner scanner
    ) {
        return resolveChestsForEarthling(
                settlement, activeArea, null, assignedAreaIds, dimension, validator, scanner, null
        );
    }

    public static List<BlockPos> resolveChestsForEarthling(
            PlayerSettlement settlement,
            WorkArea activeArea,
            MineShaftGateRecord activeGate,
            List<UUID> assignedAreaIds,
            String dimension,
            ChestValidator validator,
            AreaChestScanner scanner,
            GateChestScanner gateScanner
    ) {
        if (dimension == null || dimension.isBlank()) {
            return List.of();
        }
        Set<UUID> checkedIds = new LinkedHashSet<>();
        Set<BlockPos> resolved = new LinkedHashSet<>();

        // 0. Active Mine Shaft Gate (direct chests + Chest Groups, or auto-scan near gate)
        if (activeGate != null && dimension.equals(activeGate.getDimension())) {
            collectGateChests(settlement, activeGate, dimension, validator, gateScanner, resolved);
        }

        // 1. Active Work Area (direct chests + Chest Groups, or auto-scan if none explicit)
        if (activeArea != null && dimension.equals(activeArea.getDimension())) {
            checkedIds.add(activeArea.getId());
            collectAreaChests(settlement, activeArea, dimension, validator, scanner, resolved);
        }

        // 2. Assigned STORAGE Work Areas (so Farm/Mine/etc. units use their paired Storage chests)
        if (settlement != null && assignedAreaIds != null) {
            for (UUID id : assignedAreaIds) {
                WorkArea area = settlement.getWorkArea(id);
                if (area == null || area.getType() != WorkAreaType.STORAGE || !dimension.equals(area.getDimension())) {
                    continue;
                }
                checkedIds.add(area.getId());
                collectAreaChests(settlement, area, dimension, validator, scanner, resolved);
            }

            // 3. Other assigned Work Areas
            for (UUID id : assignedAreaIds) {
                if (checkedIds.contains(id)) continue;
                WorkArea area = settlement.getWorkArea(id);
                if (area == null || !dimension.equals(area.getDimension())) {
                    continue;
                }
                checkedIds.add(area.getId());
                collectAreaChests(settlement, area, dimension, validator, scanner, resolved);
            }
        }

        // 4. Settlement-wide STORAGE Work Area fallback
        if (settlement != null) {
            for (WorkArea area : settlement.getWorkAreas()) {
                if (checkedIds.contains(area.getId())) continue;
                if (area.getType() != WorkAreaType.STORAGE || !dimension.equals(area.getDimension())) {
                    continue;
                }
                collectAreaChests(settlement, area, dimension, validator, scanner, resolved);
            }
        }

        return new ArrayList<>(resolved);
    }

    /**
     * Returns all explicit chest positions linked to a Work Area (direct chests + Chest Group members)
     * in deterministic, deduplicated order.
     */
    public static List<BlockPos> resolveAreaExplicitChests(PlayerSettlement settlement, WorkArea area) {
        if (area == null) return List.of();
        Set<BlockPos> result = new LinkedHashSet<>(area.getLinkedChestPositions());
        if (settlement != null) {
            for (UUID groupId : area.getLinkedChestGroupIds()) {
                ChestGroup group = settlement.getChestGroup(groupId);
                if (group != null && area.getDimension().equals(group.getDimension())) {
                    result.addAll(group.getChestPositions());
                }
            }
        }
        return new ArrayList<>(result);
    }

    public static List<BlockPos> resolveGateExplicitChests(PlayerSettlement settlement, MineShaftGateRecord gate) {
        if (gate == null) return List.of();
        Set<BlockPos> result = new LinkedHashSet<>(gate.getLinkedChestPositions());
        if (settlement != null) {
            for (UUID groupId : gate.getLinkedChestGroupIds()) {
                ChestGroup group = settlement.getChestGroup(groupId);
                if (group != null && gate.getDimension().equals(group.getDimension())) {
                    result.addAll(group.getChestPositions());
                }
            }
        }
        return new ArrayList<>(result);
    }

    private static void collectGateChests(
            PlayerSettlement settlement,
            MineShaftGateRecord gate,
            String dimension,
            ChestValidator validator,
            GateChestScanner gateScanner,
            Set<BlockPos> out
    ) {
        boolean foundAnyExplicit = false;
        for (BlockPos explicit : resolveGateExplicitChests(settlement, gate)) {
            if (explicit != null && (validator == null || validator.isValid(dimension, explicit))) {
                out.add(explicit.immutable());
                foundAnyExplicit = true;
            }
        }
        if (!foundAnyExplicit && gateScanner != null) {
            BlockPos scanned = gateScanner.scanGate(gate);
            if (scanned != null) {
                out.add(scanned.immutable());
            }
        }
    }

    private static void collectAreaChests(
            PlayerSettlement settlement,
            WorkArea area,
            String dimension,
            ChestValidator validator,
            AreaChestScanner scanner,
            Set<BlockPos> out
    ) {
        boolean foundAnyExplicit = false;
        for (BlockPos explicit : resolveAreaExplicitChests(settlement, area)) {
            if (explicit != null && (validator == null || validator.isValid(dimension, explicit))) {
                out.add(explicit.immutable());
                foundAnyExplicit = true;
            }
        }
        if (!foundAnyExplicit && scanner != null) {
            BlockPos scanned = scanner.scanArea(area);
            if (scanned != null) {
                out.add(scanned.immutable());
            }
        }
    }

    /**
     * Finds Work Areas in the given dimension containing the clicked chest
     * (exact bounds first, otherwise within a 3x2x3 border margin matching chest discovery).
     */
    public static List<WorkArea> findMatchingWorkAreasForChest(
            PlayerSettlement settlement,
            String dimension,
            BlockPos chestPos
    ) {
        if (settlement == null || dimension == null || chestPos == null) {
            return List.of();
        }
        List<WorkArea> exactMatches = new ArrayList<>();
        List<WorkArea> nearbyMatches = new ArrayList<>();
        for (WorkArea area : settlement.getWorkAreas()) {
            if (!dimension.equals(area.getDimension())) continue;
            if (area.contains(chestPos)) {
                exactMatches.add(area);
            } else if (isWithinMargin(area, chestPos, 3, 2, 3)) {
                nearbyMatches.add(area);
            }
        }
        return !exactMatches.isEmpty() ? exactMatches : nearbyMatches;
    }

    private static boolean isWithinMargin(WorkArea area, BlockPos pos, int mx, int my, int mz) {
        BlockPos min = area.getMinPos();
        BlockPos max = area.getMaxPos();
        return pos.getX() >= min.getX() - mx && pos.getX() <= max.getX() + mx
                && pos.getY() >= min.getY() - my && pos.getY() <= max.getY() + my
                && pos.getZ() >= min.getZ() - mz && pos.getZ() <= max.getZ() + mz;
    }
}
