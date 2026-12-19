package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WorkAreaChestResolverTest {

    private static final String DIM = "minecraft:overworld";

    @Test
    void activeFarmWithNoChestResolvesAssignedStorageChest() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        WorkArea storage = new WorkArea(UUID.randomUUID(), "Storage Zone", WorkAreaType.STORAGE,
                DIM, new BlockPos(-20, 62, -20), new BlockPos(-10, 68, -10));
        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm Zone", WorkAreaType.FARM,
                DIM, new BlockPos(5, 62, 5), new BlockPos(15, 68, 15));
        assertTrue(s.upsertWorkArea(storage));
        assertTrue(s.upsertWorkArea(farm));

        BlockPos storageChest = new BlockPos(-15, 64, -15);
        Map<UUID, BlockPos> scanned = Map.of(storage.getId(), storageChest);

        BlockPos resolved = WorkAreaChestResolver.resolveChestForEarthling(
                s,
                farm,
                List.of(farm.getId(), storage.getId()),
                DIM,
                (dim, pos) -> true,
                area -> scanned.get(area.getId())
        );

        assertEquals(storageChest, resolved);
    }

    @Test
    void activeAreaExplicitLinkedChestTakesPriorityOverStorage() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        BlockPos farmChest = new BlockPos(6, 64, 6);
        BlockPos storageChest = new BlockPos(-15, 64, -15);

        WorkArea storage = new WorkArea(UUID.randomUUID(), "Storage Zone", WorkAreaType.STORAGE,
                DIM, new BlockPos(-20, 62, -20), new BlockPos(-10, 68, -10));
        storage.setLinkedChestPos(storageChest);

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm Zone", WorkAreaType.FARM,
                DIM, new BlockPos(5, 62, 5), new BlockPos(15, 68, 15));
        farm.setLinkedChestPos(farmChest);

        assertTrue(s.upsertWorkArea(storage));
        assertTrue(s.upsertWorkArea(farm));

        BlockPos resolved = WorkAreaChestResolver.resolveChestForEarthling(
                s,
                farm,
                List.of(farm.getId(), storage.getId()),
                DIM,
                (dim, pos) -> true,
                area -> null
        );

        assertEquals(farmChest, resolved);
    }

    @Test
    void invalidExplicitChestFallsBackToSettlementStorageArea() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        BlockPos brokenChest = new BlockPos(8, 64, 8);
        BlockPos settlementStorageChest = new BlockPos(-12, 64, -12);

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm Zone", WorkAreaType.FARM,
                DIM, new BlockPos(5, 62, 5), new BlockPos(15, 68, 15));
        farm.setLinkedChestPos(brokenChest);

        WorkArea unassignedStorage = new WorkArea(UUID.randomUUID(), "Central Storage", WorkAreaType.STORAGE,
                DIM, new BlockPos(-20, 62, -20), new BlockPos(-10, 68, -10));

        assertTrue(s.upsertWorkArea(farm));
        assertTrue(s.upsertWorkArea(unassignedStorage));

        BlockPos resolved = WorkAreaChestResolver.resolveChestForEarthling(
                s,
                farm,
                List.of(farm.getId()),
                DIM,
                (dim, pos) -> !pos.equals(brokenChest),
                area -> area.getId().equals(unassignedStorage.getId()) ? settlementStorageChest : null
        );

        assertEquals(settlementStorageChest, resolved);
    }

    @Test
    void returnsNullWhenNoChestExistsAnywhere() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        WorkArea farm = new WorkArea(UUID.randomUUID(), "Farm Zone", WorkAreaType.FARM,
                DIM, new BlockPos(5, 62, 5), new BlockPos(15, 68, 15));
        assertTrue(s.upsertWorkArea(farm));

        BlockPos resolved = WorkAreaChestResolver.resolveChestForEarthling(
                s, farm, List.of(farm.getId()), DIM, (dim, pos) -> true, area -> null
        );
        assertNull(resolved);
    }

    @Test
    void findsMatchingWorkAreasForClickedChestWithExactPriority() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        WorkArea storage = new WorkArea(UUID.randomUUID(), "Storage", WorkAreaType.STORAGE,
                DIM, new BlockPos(0, 62, 0), new BlockPos(8, 68, 8));
        WorkArea nearbyFarm = new WorkArea(UUID.randomUUID(), "Farm", WorkAreaType.FARM,
                DIM, new BlockPos(10, 62, 0), new BlockPos(18, 68, 8));
        assertTrue(s.upsertWorkArea(storage));
        assertTrue(s.upsertWorkArea(nearbyFarm));

        // Inside Storage, also within 3 blocks of Farm -> prefers exact match (Storage)
        List<WorkArea> exact = WorkAreaChestResolver.findMatchingWorkAreasForChest(s, DIM, new BlockPos(8, 64, 4));
        assertEquals(1, exact.size());
        assertEquals(storage.getId(), exact.get(0).getId());

        // Outside both, within 3 blocks of Storage (x=-2)
        List<WorkArea> border = WorkAreaChestResolver.findMatchingWorkAreasForChest(s, DIM, new BlockPos(-2, 64, 4));
        assertEquals(1, border.size());
        assertEquals(storage.getId(), border.get(0).getId());

        // Wrong dimension
        assertTrue(WorkAreaChestResolver.findMatchingWorkAreasForChest(s, "minecraft:the_nether", new BlockPos(4, 64, 4)).isEmpty());
    }

    @Test
    void resolvesChestGroupMembersAndMultiChestFallbackAcrossAreas() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        s.tryPlaceTotem(DIM, new BlockPos(0, 64, 0));

        BlockPos c1 = new BlockPos(2, 64, 2);
        BlockPos c2 = new BlockPos(3, 64, 2);
        BlockPos c3 = new BlockPos(4, 64, 2);
        ChestGroup farmGroup = new ChestGroup(UUID.randomUUID(), "Farm Chests", DIM);
        farmGroup.addChest(c2);
        farmGroup.addChest(c3);
        s.upsertChestGroup(farmGroup);

        WorkArea farmA = new WorkArea(UUID.randomUUID(), "Farm A", WorkAreaType.FARM,
                DIM, new BlockPos(5, 62, 5), new BlockPos(15, 68, 15));
        farmA.addLinkedChestPos(c1);
        farmA.addLinkedChestGroup(farmGroup.getId());

        WorkArea farmB = new WorkArea(UUID.randomUUID(), "Farm B", WorkAreaType.FARM,
                DIM, new BlockPos(-15, 62, -15), new BlockPos(-5, 68, -5));
        farmB.addLinkedChestGroup(farmGroup.getId());

        assertTrue(s.upsertWorkArea(farmA));
        assertTrue(s.upsertWorkArea(farmB));

        // Direct chest c1 broken -> falls back to c2 from ChestGroup, and returns [c2, c3]
        List<BlockPos> resolvedA = WorkAreaChestResolver.resolveChestsForEarthling(
                s, farmA, List.of(farmA.getId()), DIM, (dim, pos) -> !pos.equals(c1), area -> null
        );
        assertEquals(List.of(c2, c3), resolvedA);

        // Farm B shares the same group -> resolves [c2, c3]
        List<BlockPos> resolvedB = WorkAreaChestResolver.resolveChestsForEarthling(
                s, farmB, List.of(farmB.getId()), DIM, (dim, pos) -> true, area -> null
        );
        assertEquals(List.of(c2, c3), resolvedB);
    }
}
