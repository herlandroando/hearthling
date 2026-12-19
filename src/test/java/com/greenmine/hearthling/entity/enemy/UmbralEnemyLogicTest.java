package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.SurgeMobType;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UmbralEnemyLogicTest {

    @Test
    void findsNearestLitTorchInSameDimensionWithinRange() {
        BrightTorchRecord destroyed = BrightTorchRecord.createNew("minecraft:overworld", new BlockPos(2, 64, 0));
        destroyed.damage(destroyed.getMaxHp());

        BrightTorchRecord otherDim = BrightTorchRecord.createNew("minecraft:the_nether", new BlockPos(1, 64, 0));
        BrightTorchRecord outOfRange = BrightTorchRecord.createNew("minecraft:overworld", new BlockPos(40, 64, 0));
        BrightTorchRecord farLit = BrightTorchRecord.createNew("minecraft:overworld", new BlockPos(18, 64, 0));
        BrightTorchRecord nearLit = BrightTorchRecord.createNew("minecraft:overworld", new BlockPos(8, 64, 0));

        BrightTorchRecord result = UmbralEnemyLogic.findNearestLitTorch(
                List.of(destroyed, otherDim, outOfRange, farLit, nearLit),
                "minecraft:overworld",
                BlockPos.ZERO.above(64),
                24.0D
        );
        assertSame(nearLit, result);
    }

    @Test
    void evaluatesShadowVeilRangeAndCastCondition() {
        BlockPos center = new BlockPos(10, 64, 10);
        assertTrue(UmbralEnemyLogic.isInsideShadowVeil(center, new BlockPos(22, 64, 10), 12.0D));
        assertFalse(UmbralEnemyLogic.isInsideShadowVeil(center, new BlockPos(23, 64, 10), 12.0D));

        assertTrue(UmbralEnemyLogic.shouldCastShadowVeil(0, false, 100.0D));
        assertFalse(UmbralEnemyLogic.shouldCastShadowVeil(10, false, 100.0D));
        assertFalse(UmbralEnemyLogic.shouldCastShadowVeil(0, true, 100.0D));
        assertFalse(UmbralEnemyLogic.shouldCastShadowVeil(0, false, 200.0D));
    }

    @Test
    void plansEscalatingShadowSurgeSpawns() {
        List<SurgeMobType> singleSurface = UmbralEnemyLogic.planShadowSurgeSpawns(1, 64, false);
        assertEquals(List.of(SurgeMobType.UMBRAL_WISP), singleSurface);

        List<SurgeMobType> doubleSurface = UmbralEnemyLogic.planShadowSurgeSpawns(1, 64, true);
        assertEquals(List.of(SurgeMobType.UMBRAL_WISP, SurgeMobType.UMBRAL_WISP), doubleSurface);

        List<SurgeMobType> underground = UmbralEnemyLogic.planShadowSurgeSpawns(1, 20, false);
        assertEquals(List.of(SurgeMobType.UMBRAL_WISP, SurgeMobType.HOLLOW_HUSK), underground);

        List<SurgeMobType> severe = UmbralEnemyLogic.planShadowSurgeSpawns(4, 64, false);
        assertEquals(List.of(SurgeMobType.UMBRAL_WISP, SurgeMobType.HOLLOW_HUSK, SurgeMobType.ECLIPSE_WARDEN), severe);

        assertFalse(UmbralEnemyLogic.shouldEscalateSurgeToHollowMystic(2, 64, 0.10D));
        assertTrue(UmbralEnemyLogic.shouldEscalateSurgeToHollowMystic(3, 64, 0.20D));
        assertFalse(UmbralEnemyLogic.shouldEscalateSurgeToHollowMystic(3, 64, 0.40D));
        assertTrue(UmbralEnemyLogic.shouldEscalateSurgeToHollowMystic(2, 10, 0.15D));
    }

    @Test
    void evaluatesWispRushTriggerConditions() {
        assertTrue(UmbralEnemyLogic.shouldStartWispRush(0, true, true, 36.0D, true));
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(10, true, true, 36.0D, true));
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(0, false, true, 36.0D, true));
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(0, true, false, 36.0D, true));
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(0, true, true, 4.0D, true)); // too close (< 3.2 blocks)
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(0, true, true, 250.0D, true)); // too far (> 14 blocks)
        assertFalse(UmbralEnemyLogic.shouldStartWispRush(0, true, true, 36.0D, false)); // no LOS
    }

    @Test
    void computesNormalizedRushDashAndKnockbackVectors() {
        double[] dash = UmbralEnemyLogic.computeRushDashVelocity(6.0D, 0.0D, 8.0D, 1.05D);
        double dashMag = Math.sqrt(dash[0] * dash[0] + dash[1] * dash[1] + dash[2] * dash[2]);
        assertEquals(1.05D, dashMag, 1.0E-5D);
        assertEquals(0.63D, dash[0], 1.0E-5D);
        assertEquals(0.84D, dash[2], 1.0E-5D);

        double[] clampedVertical = UmbralEnemyLogic.computeRushDashVelocity(1.0D, 10.0D, 0.0D, 1.0D);
        assertTrue(clampedVertical[1] > 0.0D && clampedVertical[1] < 0.65D);

        double[] zeroFallback = UmbralEnemyLogic.computeRushDashVelocity(0.0D, 0.0D, 0.0D, 1.05D);
        assertEquals(1.05D, Math.sqrt(zeroFallback[0] * zeroFallback[0] + zeroFallback[1] * zeroFallback[1] + zeroFallback[2] * zeroFallback[2]), 1.0E-5D);

        double[] kb = UmbralEnemyLogic.computeRushKnockbackVector(0.0D, 0.0D, 3.0D, 4.0D, 1.5D, 0.38D);
        assertEquals(0.9D, kb[0], 1.0E-5D);
        assertEquals(0.38D, kb[1], 1.0E-5D);
        assertEquals(1.2D, kb[2], 1.0E-5D);
    }

    @Test
    void verifiesRebalancedWispCombatConstants() {
        assertEquals(12.0D, UmbralEnemyLogic.WISP_MAX_HEALTH, 1.0E-5D);
        assertEquals(2.5D, UmbralEnemyLogic.WISP_MELEE_DAMAGE, 1.0E-5D);
        assertEquals(4.0F, UmbralEnemyLogic.WISP_RUSH_DAMAGE, 1.0E-5F);
        assertEquals(160, UmbralEnemyLogic.WISP_RUSH_COOLDOWN_TICKS);
    }
}
