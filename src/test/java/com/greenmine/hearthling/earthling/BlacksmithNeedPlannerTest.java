package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.BlacksmithNeedPlanner;
import com.greenmine.hearthling.earthling.sim.BlacksmithNeedPlanner.NeedKind;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter;
import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.MaterialTier;
import com.greenmine.hearthling.settlement.WorkAreaType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithNeedPlannerTest {
    @Test
    void computesRoleNeedsForActiveEarthlings() {
        List<NeedKind> minerNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                null, EarthlingTaskMode.MINE, true, false, true);
        assertEquals(List.of(NeedKind.PICKAXE, NeedKind.TORCH), minerNeeds);

        List<NeedKind> forestryNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                WorkAreaType.FORESTRY, EarthlingTaskMode.FORESTRY, false, false, false);
        assertEquals(List.of(NeedKind.AXE), forestryNeeds);

        List<NeedKind> farmNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                WorkAreaType.FARM, EarthlingTaskMode.FARM, false, false, false);
        assertEquals(List.of(NeedKind.HOE), farmNeeds);

        List<NeedKind> barnNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                WorkAreaType.BARN, EarthlingTaskMode.LIVESTOCK, false, false, false);
        assertEquals(List.of(NeedKind.SHEARS, NeedKind.BUCKET), barnNeeds);

        List<NeedKind> guardNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                WorkAreaType.GUARD, EarthlingTaskMode.IDLE_FOLLOW, false, true, false);
        assertEquals(List.of(NeedKind.SWORD, NeedKind.BOW), guardNeeds);

        List<NeedKind> fishingNeeds = BlacksmithNeedPlanner.computeRoleNeeds(
                WorkAreaType.FISHING, EarthlingTaskMode.FISH, false, false, false);
        assertEquals(List.of(NeedKind.FISHING_ROD), fishingNeeds);
    }

    @Test
    void respectsMaterialFilterPriorityForCandidates() {
        List<String> defaultPicks = BlacksmithNeedPlanner.candidateOutputIdsFor(
                NeedKind.PICKAXE, BlacksmithMaterialFilter.DEFAULT);
        assertEquals(List.of("minecraft:iron_pickaxe", "minecraft:stone_pickaxe"), defaultPicks);

        BlacksmithMaterialFilter diamondAndIron = BlacksmithMaterialFilter.of(
                Set.of(MaterialTier.IRON, MaterialTier.DIAMOND));
        assertEquals(List.of("minecraft:diamond_sword", "minecraft:iron_sword"),
                BlacksmithNeedPlanner.candidateOutputIdsFor(NeedKind.SWORD, diamondAndIron));

        BlacksmithMaterialFilter stoneOnly = BlacksmithMaterialFilter.of(Set.of(MaterialTier.STONE));
        assertTrue(BlacksmithNeedPlanner.candidateOutputIdsFor(NeedKind.SHEARS, stoneOnly).isEmpty());
        assertTrue(BlacksmithNeedPlanner.candidateOutputIdsFor(NeedKind.BUCKET, stoneOnly).isEmpty());
        assertEquals(List.of("minecraft:torch"),
                BlacksmithNeedPlanner.candidateOutputIdsFor(NeedKind.TORCH, BlacksmithMaterialFilter.NONE));
        BlacksmithMaterialFilter woodAllowed = BlacksmithMaterialFilter.of(Set.of(MaterialTier.WOOD, MaterialTier.IRON));
        assertEquals(List.of("minecraft:fishing_rod"),
                BlacksmithNeedPlanner.candidateOutputIdsFor(NeedKind.FISHING_ROD, woodAllowed));
    }

    @Test
    void resolvesMaterialTiersForVanillaAndModdedGear() {
        assertEquals(MaterialTier.STONE, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:stone_pickaxe"));
        assertEquals(MaterialTier.IRON, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:iron_chestplate"));
        assertEquals(MaterialTier.IRON, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:shears"));
        assertEquals(MaterialTier.DIAMOND, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:diamond_sword"));
        assertEquals(MaterialTier.NETHERITE, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:netherite_axe"));
        assertEquals(MaterialTier.WOOD, BlacksmithNeedPlanner.resolveMaterialTier("minecraft:bow"));
        assertEquals(MaterialTier.MODDED, BlacksmithNeedPlanner.resolveMaterialTier("silentgear:pickaxe"));
    }
}
