package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Pure, unit-testable Multi-Work scheduler for an Earthling's ordered priority list of Work Areas.
 * Guard areas with an active enemy threat always interrupt other chores.
 */
public final class MultiWorkScheduler {
    private MultiWorkScheduler() {}

    public static WorkArea selectActiveWorkArea(
            PlayerSettlement settlement,
            List<UUID> orderedAreaIds,
            Predicate<WorkArea> guardHasThreat,
            Predicate<WorkArea> areaHasPendingWork
    ) {
        if (settlement == null || orderedAreaIds == null || orderedAreaIds.isEmpty()) {
            return null;
        }

        List<WorkArea> coveredAreas = new ArrayList<>();
        for (UUID id : orderedAreaIds) {
            WorkArea area = settlement.getWorkArea(id);
            if (area == null) continue;
            if (!BrightAuraService.isWorkAreaCovered(settlement, area.getDimension(), area.getMinPos(), area.getMaxPos())) {
                continue;
            }
            coveredAreas.add(area);
        }
        if (coveredAreas.isEmpty()) {
            return null;
        }

        // Priority 0: Any assigned GUARD area with an active enemy threat interrupts other chores
        if (guardHasThreat != null) {
            for (WorkArea area : coveredAreas) {
                if (area.getType() == WorkAreaType.GUARD && guardHasThreat.test(area)) {
                    return area;
                }
            }
        }

        // Priority 1..N: First covered area in ordered priority list that has pending work
        if (coveredAreas.size() == 1) {
            return coveredAreas.get(0);
        }
        if (areaHasPendingWork != null) {
            for (WorkArea area : coveredAreas) {
                if (areaHasPendingWork.test(area)) {
                    return area;
                }
            }
        }

        // Fallback: stay stationed at highest-priority covered area
        return coveredAreas.get(0);
    }
}
