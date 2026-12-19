package com.greenmine.hearthling.entity.boss;

import com.greenmine.hearthling.entity.EarthlingMood;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.Phase;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.InfusionTrack;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoidWeaverAndAwakeningTest {

    @Test
    void resolvesVoidWeaverPhasesWaveTriggersAndMoodMitigation() {
        assertEquals(Phase.WAITING, VoidWeaverPhaseLogic.resolvePhase(false, 1.0F));
        assertEquals(Phase.PHASE_1_THREADS_OF_DUSK, VoidWeaverPhaseLogic.resolvePhase(true, 0.90F));
        assertEquals(Phase.PHASE_2_LIGHT_SNUFF, VoidWeaverPhaseLogic.resolvePhase(true, 0.65F));
        assertEquals(Phase.PHASE_3_ECLIPSE_ABYSS, VoidWeaverPhaseLogic.resolvePhase(true, 0.30F));

        assertEquals(0, VoidWeaverPhaseLogic.selectWaveToTrigger(Phase.PHASE_1_THREADS_OF_DUSK, false, false));
        assertEquals(1, VoidWeaverPhaseLogic.selectWaveToTrigger(Phase.PHASE_2_LIGHT_SNUFF, false, false));
        assertEquals(0, VoidWeaverPhaseLogic.selectWaveToTrigger(Phase.PHASE_2_LIGHT_SNUFF, true, false));
        assertEquals(2, VoidWeaverPhaseLogic.selectWaveToTrigger(Phase.PHASE_3_ECLIPSE_ABYSS, true, false));
        assertEquals(0, VoidWeaverPhaseLogic.selectWaveToTrigger(Phase.PHASE_3_ECLIPSE_ABYSS, true, true));

        float unshielded = VoidWeaverPhaseLogic.computeMoodSiphonAmount(Phase.PHASE_3_ECLIPSE_ABYSS, false, false);
        float inAura = VoidWeaverPhaseLogic.computeMoodSiphonAmount(Phase.PHASE_3_ECLIPSE_ABYSS, true, false);
        float fullFormation = VoidWeaverPhaseLogic.computeMoodSiphonAmount(Phase.PHASE_3_ECLIPSE_ABYSS, true, true);
        assertEquals(12.0F, unshielded, 0.001F);
        assertTrue(inAura < unshielded);
        assertTrue(fullFormation < inAura);
    }

    @Test
    void innerHearthReducesDarknessFearDrainByNinetyPercent() {
        float normal = EarthlingMood.applyDarknessFearDrain(100.0F, 10.0F, 20, false);
        float awakened = EarthlingMood.applyDarknessFearDrain(100.0F, 10.0F, 20, true);
        assertEquals(90.0F, normal, 0.001F);
        assertEquals(99.0F, awakened, 0.001F);
    }

    @Test
    void gatesTierFiveInfusionsBehindTotemAwakeningAndPersistsNbt() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        EarthlingRecord rec = settlement.createNamedEarthling("Astra", 8);

        // Upgrade up to Tier 4 before Awakening
        for (int i = 0; i < 4; i++) {
            assertTrue(settlement.upgradeHpTier(rec.getEarthlingId()));
            assertTrue(settlement.upgradeHasteTier(rec.getEarthlingId()));
            assertTrue(settlement.upgradeAegisTier(rec.getEarthlingId()));
        }
        // Tier 5 blocked before Totem Awakening
        assertFalse(settlement.upgradeHpTier(rec.getEarthlingId()));
        assertFalse(settlement.upgradeHasteTier(rec.getEarthlingId()));
        assertFalse(settlement.upgradeAegisTier(rec.getEarthlingId()));
        assertNull(InfusionTrack.getNextSpec(InfusionTrack.VITALITY, 4, settlement.isTotemAwakened()));

        // Awaken settlement with Hearth Core
        assertTrue(settlement.getChronicle().recordTotemAwakened());
        assertTrue(settlement.isTotemAwakened());
        assertNotNull(InfusionTrack.getNextSpec(InfusionTrack.VITALITY, 4, true));

        // Now Tier 5 succeeds across all 3 tracks
        assertTrue(settlement.upgradeHpTier(rec.getEarthlingId()));
        assertTrue(settlement.upgradeHasteTier(rec.getEarthlingId()));
        assertTrue(settlement.upgradeAegisTier(rec.getEarthlingId()));

        // Capped at Tier 5
        assertFalse(settlement.upgradeHpTier(rec.getEarthlingId()));
        assertEquals(100.0D, rec.getMaxHealth(), 0.001D);
        assertEquals(2.00F, InfusionTrack.getWorkSpeedMultiplier(rec.getHasteTier()), 0.001F);
        assertEquals(20.0D, InfusionTrack.getArmorBonus(rec.getAegisTier()), 0.001D);
        assertEquals(0.80D, InfusionTrack.getKnockbackResistance(rec.getAegisTier()), 0.001D);

        CompoundTag saved = settlement.toNbt();
        PlayerSettlement loaded = PlayerSettlement.fromNbt(saved);
        assertTrue(loaded.isTotemAwakened());
        EarthlingRecord loadedRec = loaded.getEarthling(rec.getEarthlingId());
        assertNotNull(loadedRec);
        assertEquals(5, loadedRec.getHpTier());
        assertEquals(5, loadedRec.getHasteTier());
        assertEquals(5, loadedRec.getAegisTier());
    }

    @Test
    void triggersCrackPortalsEveryFifteenPercentHpAndScalesPortalCount() {
        int mask = 0;
        assertEquals(-1, VoidWeaverPhaseLogic.findTriggeredCrackStage(0.90F, mask));

        int s0 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.85F, mask);
        assertEquals(0, s0);
        assertEquals(2, VoidWeaverPhaseLogic.computeCrackPortalCount(s0));
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s0);
        assertEquals(-1, VoidWeaverPhaseLogic.findTriggeredCrackStage(0.84F, mask));

        int s1 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.70F, mask);
        assertEquals(1, s1);
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s1);

        int s2 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.55F, mask);
        assertEquals(2, s2);
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s2);

        int s3 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.40F, mask);
        assertEquals(3, s3);
        assertEquals(3, VoidWeaverPhaseLogic.computeCrackPortalCount(s3));
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s3);

        int s4 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.25F, mask);
        assertEquals(4, s4);
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s4);

        int s5 = VoidWeaverPhaseLogic.findTriggeredCrackStage(0.10F, mask);
        assertEquals(5, s5);
        assertEquals(3, VoidWeaverPhaseLogic.computeCrackPortalCount(s5));
        mask = VoidWeaverPhaseLogic.markCrackStagesCompletedUpTo(mask, s5);

        assertEquals(-1, VoidWeaverPhaseLogic.findTriggeredCrackStage(0.05F, mask));
    }

    @Test
    void computesWeaveBindPullKnockbackDarkSightAndPhaseCooldowns() {
        double[] pull = VoidWeaverPhaseLogic.computeBindPullVelocity(10.0, 64.0, 0.0, 0.0, 64.0, 0.0);
        assertTrue(pull[0] < 0.0, "Pull X moves target toward boss");

        double[] kb = VoidWeaverPhaseLogic.computeBindKnockbackVelocity(2.0, 0.0, 0.0, 0.0);
        assertTrue(kb[0] > 1.5, "Massive horizontal knockback away from boss");
        assertTrue(kb[1] > 0.0 && kb[1] <= 0.40, "Vertical knockback capped inside Palace ceiling");

        assertTrue(VoidWeaverPhaseLogic.computeDarkSightDurationTicks(true)
                < VoidWeaverPhaseLogic.computeDarkSightDurationTicks(false));
        assertTrue(VoidWeaverPhaseLogic.computeSkillCooldownMultiplier(Phase.PHASE_3_ECLIPSE_ABYSS)
                < VoidWeaverPhaseLogic.computeSkillCooldownMultiplier(Phase.PHASE_1_THREADS_OF_DUSK));
        assertEquals(5, VoidWeaverPhaseLogic.computeSilkLanceCount(Phase.PHASE_3_ECLIPSE_ABYSS));
    }

    @Test
    void verifiesRebalancedVoidWeaverAndPortalConstants() {
        assertEquals(320.0D, VoidWeaverPhaseLogic.VOID_WEAVER_MAX_HEALTH, 1.0E-5D);
        assertEquals(8.0D, VoidWeaverPhaseLogic.VOID_WEAVER_ARMOR, 1.0E-5D);
        assertEquals(10.0D, VoidWeaverPhaseLogic.VOID_WEAVER_MELEE_DAMAGE, 1.0E-5D);
        assertEquals(6, VoidWeaverPhaseLogic.WEAVE_BIND_REQUIRED_SWINGS);
        assertEquals(100, VoidWeaverPhaseLogic.WEAVE_BIND_PROGRESS_MAX);
        assertEquals(0.15F, VoidWeaverPhaseLogic.WEAVE_BIND_VOID_STRING_DROP_CHANCE, 1.0E-5F);
        assertEquals(100, VoidWeaverPhaseLogic.WEAVE_BIND_DURATION_TICKS);
        assertEquals(22.0F, VoidWeaverPhaseLogic.WEAVE_SLAM_DAMAGE, 1.0E-5F);
        assertEquals(35.0D, VoidWeaverPhaseLogic.CRACK_PORTAL_MAX_HEALTH, 1.0E-5D);
        assertEquals(3, VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT);
        assertEquals(0b111, VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK);
        assertEquals(14, VoidWeaverPhaseLogic.CRACK_PORTAL_OPEN_TICKS);
        assertEquals(16, VoidWeaverPhaseLogic.CRACK_PORTAL_IMPLODE_TICKS);
        assertEquals(1.45D, VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_ORBIT_RADIUS, 1.0E-5D);
        assertEquals(4, VoidWeaverPhaseLogic.CRACK_PORTAL_MAX_LIVE_HUSKS);
        assertEquals(130, VoidWeaverPhaseLogic.CRACK_PORTAL_SPAWN_INTERVAL_TICKS);
    }

    @Test
    void scalesWeaveSeverProgressBySwordDamageWithClamps() {
        // Weak / wooden sword (4.0 total dmg) clamps to 10% (10 swings)
        assertEquals(10, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(4.0D));
        assertEquals(10, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(0.0D));
        assertEquals(10, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(Double.NaN));

        // Iron (6.0), Diamond (7.0), Netherite (8.0)
        assertEquals(13, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(6.0D));
        assertEquals(15, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(7.0D));
        assertEquals(17, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(8.0D));

        // Netherite + Sharpness V (11.0) & modded strong sword (16.0)
        assertEquals(23, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(11.0D));
        assertEquals(34, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(16.0D));

        // Ultra-strong modded sword clamps to 50% (minimum 2 swings)
        assertEquals(50, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(24.0D));
        assertEquals(50, VoidWeaverPhaseLogic.computeWeaveSeverProgressPerSwing(999.0D));
    }

    @Test
    void tracksVoidSealAnchorBitsInstabilityAndDeterministicOrbit() {
        int mask = VoidWeaverPhaseLogic.CRACK_PORTAL_INITIAL_SEAL_MASK;
        assertEquals(3, VoidWeaverPhaseLogic.countRemainingSeals(mask));
        assertEquals(0.0F, VoidWeaverPhaseLogic.computePortalInstability(3), 1.0E-5F);
        assertTrue(VoidWeaverPhaseLogic.isSealIntact(mask, 1));
        assertFalse(VoidWeaverPhaseLogic.isSealIntact(mask, -1));
        assertFalse(VoidWeaverPhaseLogic.isSealIntact(mask, 3));

        // Break seal 1 twice (idempotent)
        mask = VoidWeaverPhaseLogic.breakSealBit(mask, 1);
        mask = VoidWeaverPhaseLogic.breakSealBit(mask, 1);
        assertEquals(2, VoidWeaverPhaseLogic.countRemainingSeals(mask));
        assertFalse(VoidWeaverPhaseLogic.isSealIntact(mask, 1));
        assertEquals(0.5F, VoidWeaverPhaseLogic.computePortalInstability(2), 1.0E-5F);

        // Out-of-bounds break does not corrupt mask
        assertEquals(mask, VoidWeaverPhaseLogic.breakSealBit(mask, 9));

        mask = VoidWeaverPhaseLogic.breakSealBit(mask, 0);
        assertEquals(1, VoidWeaverPhaseLogic.countRemainingSeals(mask));
        assertEquals(1.0F, VoidWeaverPhaseLogic.computePortalInstability(1), 1.0E-5F);

        mask = VoidWeaverPhaseLogic.breakSealBit(mask, 2);
        assertEquals(0, VoidWeaverPhaseLogic.countRemainingSeals(mask));
        assertEquals(1.0F, VoidWeaverPhaseLogic.computePortalInstability(0), 1.0E-5F);

        // Deterministic orbit geometry
        double[] a0 = VoidWeaverPhaseLogic.computeSealAnchorOffset(0, 0.0F, 1.0F, 0.0F);
        double[] a1 = VoidWeaverPhaseLogic.computeSealAnchorOffset(1, 0.0F, 1.0F, 0.0F);
        double[] a2 = VoidWeaverPhaseLogic.computeSealAnchorOffset(2, 0.0F, 1.0F, 0.0F);
        assertEquals(3, a0.length);
        assertTrue(Double.isFinite(a0[0]) && Double.isFinite(a0[1]) && Double.isFinite(a0[2]));
        assertTrue(Math.hypot(a0[0] - a1[0], a0[2] - a1[2]) > 2.0D, "Seals start evenly separated around orbit");
        assertTrue(Math.hypot(a1[0] - a2[0], a1[2] - a2[2]) > 2.0D, "Seals start evenly separated around orbit");

        double[] opening = VoidWeaverPhaseLogic.computeSealAnchorOffset(0, 0.0F, 0.1F, 0.0F);
        assertTrue(Math.hypot(opening[0], opening[2]) < Math.hypot(a0[0], a0[2]),
                "Orbit radius expands cleanly as the portal tears open");
    }

    @Test
    void computesDramaticBossSequencesShockwavesAndCameraShake() {
        assertEquals(0.0F, VoidWeaverPhaseLogic.computeAwakeningProgress(VoidWeaverPhaseLogic.AWAKENING_DURATION_TICKS), 1.0E-5F);
        assertEquals(0.5F, VoidWeaverPhaseLogic.computeAwakeningProgress(VoidWeaverPhaseLogic.AWAKENING_DURATION_TICKS / 2), 1.0E-5F);
        assertEquals(1.0F, VoidWeaverPhaseLogic.computeAwakeningProgress(0), 1.0E-5F);

        assertEquals(0.0F, VoidWeaverPhaseLogic.computeDeathProgress(0), 1.0E-5F);
        assertEquals(0.5F, VoidWeaverPhaseLogic.computeDeathProgress(VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS / 2), 1.0E-5F);
        assertEquals(1.0F, VoidWeaverPhaseLogic.computeDeathProgress(VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS), 1.0E-5F);
        assertEquals(1.0F, VoidWeaverPhaseLogic.computeDeathProgress(VoidWeaverPhaseLogic.DEATH_SEQUENCE_DURATION_TICKS + 25), 1.0E-5F);

        assertEquals(0.0F, VoidWeaverPhaseLogic.computeShockwaveRadius(0.0F, 12.0F), 1.0E-5F);
        assertTrue(VoidWeaverPhaseLogic.computeShockwaveRadius(0.5F, 12.0F) > 6.0F, "Ease-out shockwave expands faster early");
        assertEquals(12.0F, VoidWeaverPhaseLogic.computeShockwaveRadius(1.0F, 12.0F), 1.0E-5F);

        float centerShake = VoidWeaverPhaseLogic.computeCameraShakeIntensity(2.0F, 0.0D, 48.0D);
        float midShake = VoidWeaverPhaseLogic.computeCameraShakeIntensity(2.0F, 24.0D * 24.0D, 48.0D);
        float farShake = VoidWeaverPhaseLogic.computeCameraShakeIntensity(2.0F, 48.0D * 48.0D, 48.0D);
        assertEquals(2.0F, centerShake, 1.0E-5F);
        assertEquals(0.5F, midShake, 1.0E-5F);
        assertEquals(0.0F, farShake, 1.0E-5F);

        assertFalse(VoidWeaverPhaseLogic.isPhaseEscalation(Phase.WAITING, Phase.PHASE_1_THREADS_OF_DUSK));
        assertTrue(VoidWeaverPhaseLogic.isPhaseEscalation(Phase.PHASE_1_THREADS_OF_DUSK, Phase.PHASE_2_LIGHT_SNUFF));
        assertFalse(VoidWeaverPhaseLogic.isPhaseEscalation(Phase.PHASE_2_LIGHT_SNUFF, Phase.PHASE_2_LIGHT_SNUFF));
        assertTrue(VoidWeaverPhaseLogic.isPhaseEscalation(Phase.PHASE_2_LIGHT_SNUFF, Phase.PHASE_3_ECLIPSE_ABYSS));
        assertFalse(VoidWeaverPhaseLogic.isPhaseEscalation(Phase.PHASE_3_ECLIPSE_ABYSS, Phase.PHASE_2_LIGHT_SNUFF));

        assertTrue(VoidWeaverPhaseLogic.isDramaticInvulnerableState(VoidWeaverPhaseLogic.ActionState.AWAKENING));
        assertTrue(VoidWeaverPhaseLogic.isDramaticInvulnerableState(VoidWeaverPhaseLogic.ActionState.PHASE_TRANSITION));
        assertTrue(VoidWeaverPhaseLogic.isDramaticInvulnerableState(VoidWeaverPhaseLogic.ActionState.HIDDEN_IN_CRACKS));
        assertTrue(VoidWeaverPhaseLogic.isDramaticInvulnerableState(VoidWeaverPhaseLogic.ActionState.DYING));
        assertFalse(VoidWeaverPhaseLogic.isDramaticInvulnerableState(VoidWeaverPhaseLogic.ActionState.IDLE));
    }
}
