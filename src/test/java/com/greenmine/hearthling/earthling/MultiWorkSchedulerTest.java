package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.MultiWorkScheduler;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MultiWorkSchedulerTest {

    @Test
    void orderedPriorityListFallsBackToNextWorkAreaAndGuardInterrupts() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem("minecraft:overworld", new BlockPos(0, 64, 0));

        WorkArea wheat = new WorkArea(UUID.randomUUID(), "Wheat", WorkAreaType.FARM,
                "minecraft:overworld", new BlockPos(2, 63, 2), new BlockPos(8, 65, 8));
        WorkArea kitchen = new WorkArea(UUID.randomUUID(), "Kitchen", WorkAreaType.COOK,
                "minecraft:overworld", new BlockPos(-8, 63, -8), new BlockPos(-2, 65, -2));
        WorkArea guard = new WorkArea(UUID.randomUUID(), "North Guard", WorkAreaType.GUARD,
                "minecraft:overworld", new BlockPos(0, 63, -12), new BlockPos(6, 66, -6));

        assertTrue(s.upsertWorkArea(wheat));
        assertTrue(s.upsertWorkArea(kitchen));
        assertTrue(s.upsertWorkArea(guard));

        List<UUID> order = List.of(wheat.getId(), kitchen.getId(), guard.getId());

        // When wheat has no pending work, falls back to kitchen
        WorkArea chosen = MultiWorkScheduler.selectActiveWorkArea(
                s, order, a -> false, a -> a.getId().equals(kitchen.getId()));
        assertEquals(kitchen.getId(), chosen.getId());

        // When guard area has an enemy threat, Guard interrupts immediately!
        WorkArea interrupted = MultiWorkScheduler.selectActiveWorkArea(
                s, order, a -> a.getId().equals(guard.getId()), a -> a.getId().equals(wheat.getId()));
        assertEquals(guard.getId(), interrupted.getId());
    }
}
