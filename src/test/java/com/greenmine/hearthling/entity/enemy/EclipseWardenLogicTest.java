package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.WardenSkill;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EclipseWardenLogicTest {

    @Test
    void computesProgressiveCrackStagesFromCountdown() {
        assertEquals(0, EclipseWardenLogic.computeCrackStage(100, 100));
        assertEquals(0, EclipseWardenLogic.computeCrackStage(80, 100));
        assertEquals(1, EclipseWardenLogic.computeCrackStage(75, 100));
        assertEquals(1, EclipseWardenLogic.computeCrackStage(55, 100));
        assertEquals(2, EclipseWardenLogic.computeCrackStage(50, 100));
        assertEquals(2, EclipseWardenLogic.computeCrackStage(30, 100));
        assertEquals(3, EclipseWardenLogic.computeCrackStage(25, 100));
        assertEquals(3, EclipseWardenLogic.computeCrackStage(0, 100));
    }

    @Test
    void validatesCrackableGroundBlocksAndProtectsSpecialBlocks() {
        assertTrue(EclipseWardenLogic.isCrackableGroundBlock("minecraft:stone", false, false, false, true, 1.5F));
        assertTrue(EclipseWardenLogic.isCrackableGroundBlock("minecraft:deepslate_tiles", false, false, false, true, 3.0F));
        assertTrue(EclipseWardenLogic.isCrackableGroundBlock("minecraft:grass_block", false, false, false, true, 0.6F));

        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("minecraft:air", true, false, false, false, 0.0F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("minecraft:water", false, true, false, false, 100.0F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("minecraft:chest", false, false, true, true, 2.5F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("minecraft:bedrock", false, false, false, true, -1.0F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("minecraft:obsidian", false, false, false, true, 50.0F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("hearthling:hearthling_totem", false, false, true, true, 3.0F));
        assertFalse(EclipseWardenLogic.isCrackableGroundBlock("hearthling:bright_torch", false, false, true, true, 1.5F));
    }

    @Test
    void plansFissureOffsetsAndDistinctCrystalAnchors() {
        List<BlockPos> normal = EclipseWardenLogic.planFissureOffsets(false);
        assertEquals(7, normal.size());
        List<Integer> normalCrystals = EclipseWardenLogic.selectCrystalIndices(normal.size(), false);
        assertEquals(3, normalCrystals.size());
        assertEquals(3, new HashSet<>(normalCrystals).size());

        List<BlockPos> overdrive = EclipseWardenLogic.planFissureOffsets(true);
        assertEquals(11, overdrive.size());
        List<Integer> overdriveCrystals = EclipseWardenLogic.selectCrystalIndices(overdrive.size(), true);
        assertEquals(5, overdriveCrystals.size());
        assertEquals(5, new HashSet<>(overdriveCrystals).size());
    }

    @Test
    void computesRadialShardBurstAndAimedFanVolley() {
        List<double[]> radial = EclipseWardenLogic.computeRadialShardVelocities(6, 0.85D, 0.18D);
        assertEquals(6, radial.size());
        Set<Integer> quadrants = new HashSet<>();
        for (double[] v : radial) {
            double horiz = Math.hypot(v[0], v[2]);
            assertEquals(0.85D, horiz, 1.0E-5D);
            assertEquals(0.18D, v[1], 1.0E-5D);
            quadrants.add((v[0] >= 0 ? 1 : 0) * 2 + (v[2] >= 0 ? 1 : 0));
        }
        assertEquals(4, quadrants.size());

        List<double[]> volley = EclipseWardenLogic.computeFanVolleyVelocities(0.0D, 0.0D, 10.0D, 3, 0.40F, 1.05D);
        assertEquals(3, volley.size());
        // Center shard points straight along +Z
        assertEquals(0.0D, volley.get(1)[0], 1.0E-5D);
        assertEquals(1.05D, volley.get(1)[2], 1.0E-5D);
        // Side shards spread symmetrically left & right
        assertEquals(-volley.get(0)[0], volley.get(2)[0], 1.0E-5D);
    }

    @Test
    void selectsMiniBossSkillsByPriorityAndConstraints() {
        assertEquals(WardenSkill.RIFT_SLAM, EclipseWardenLogic.selectNextSkill(
                ActionState.IDLE, true, 36.0D, true, 0, 0, 0, 0, false, false));

        // Cannot start another Rift Slam while crystals from active wave remain
        assertEquals(WardenSkill.SEISMIC_CLEAVE, EclipseWardenLogic.selectNextSkill(
                ActionState.IDLE, true, 9.0D, true, 0, 0, 0, 0, false, true));

        // At medium range with cleave on CD -> Shard Volley
        assertEquals(WardenSkill.SHARD_VOLLEY, EclipseWardenLogic.selectNextSkill(
                ActionState.IDLE, true, 100.0D, true, 40, 20, 0, 0, false, false));

        // When skills are on CD -> Shadow Veil
        assertEquals(WardenSkill.SHADOW_VEIL, EclipseWardenLogic.selectNextSkill(
                ActionState.IDLE, true, 64.0D, true, 40, 20, 30, 0, false, false));

        // When staggered or mid-windup -> NONE
        assertEquals(WardenSkill.NONE, EclipseWardenLogic.selectNextSkill(
                ActionState.STAGGERED, true, 16.0D, true, 0, 0, 0, 0, false, false));
    }

    @Test
    void verifiesRebalancedEclipseWardenConstants() {
        assertEquals(140.0D, EclipseWardenLogic.WARDEN_MAX_HEALTH, 1.0E-5D);
        assertEquals(8.0D, EclipseWardenLogic.WARDEN_ARMOR, 1.0E-5D);
        assertEquals(8.5D, EclipseWardenLogic.WARDEN_BASE_MELEE_DAMAGE, 1.0E-5D);
        assertEquals(10.5F, EclipseWardenLogic.CLEAVE_DAMAGE, 1.0E-5F);
        assertEquals(4.5F, EclipseWardenLogic.SHARD_VOLLEY_DAMAGE, 1.0E-5F);
        assertEquals(10.0F, EclipseWardenLogic.CRYSTAL_MAX_HEALTH, 1.0E-5F);
    }

    @Test
    void computesHalberdFragmentDropChanceWithLootingAndClamps() {
        assertEquals(0.07D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.07D, 0), 1.0E-6D);
        assertEquals(0.10D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.07D, 1), 1.0E-6D);
        assertEquals(0.16D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.07D, 3), 1.0E-6D);
        assertEquals(0.07D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.07D, -2), 1.0E-6D);
        assertEquals(0.0D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.0D, 3), 1.0E-6D);
        assertEquals(1.0D, EclipseWardenLogic.computeHalberdFragmentDropChance(0.95D, 3), 1.0E-6D);

        assertTrue(EclipseWardenLogic.shouldDropHalberdFragment(0.07D, 0, 0.0D));
        assertTrue(EclipseWardenLogic.shouldDropHalberdFragment(0.07D, 0, 0.0699D));
        assertFalse(EclipseWardenLogic.shouldDropHalberdFragment(0.07D, 0, 0.07D));
        assertTrue(EclipseWardenLogic.shouldDropHalberdFragment(0.07D, 3, 0.1599D));
        assertFalse(EclipseWardenLogic.shouldDropHalberdFragment(0.07D, 3, 0.16D));
        assertFalse(EclipseWardenLogic.shouldDropHalberdFragment(0.0D, 3, 0.0D));
    }
}
