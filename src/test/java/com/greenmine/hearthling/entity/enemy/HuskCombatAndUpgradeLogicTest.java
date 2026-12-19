package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.HuskArchetype;
import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.HuskWeaponMode;
import com.greenmine.hearthling.entity.enemy.HuskCombatAndUpgradeLogic.UpgradeTiers;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HuskCombatAndUpgradeLogicTest {

    @Test
    void scalesInfusionTiersWithBalancedHuskCurve() {
        UpgradeTiers surface = HuskCombatAndUpgradeLogic.rollSpawnTiers(64, 0, 1.0F, false, false, 0.2, 0.2, 0.2);
        assertEquals(0, surface.vitalityTier());
        assertEquals(22.0D, surface.maxHealth());
        assertEquals(0.0D, surface.armorBonus());

        UpgradeTiers deep = HuskCombatAndUpgradeLogic.rollSpawnTiers(-20, 4, 2.5F, false, false, 0.9, 0.9, 0.9);
        assertEquals(5, deep.vitalityTier());
        assertEquals(64.0D, deep.maxHealth());
        assertEquals(10.0D, deep.armorBonus());
        assertEquals(0.45D, deep.knockbackResistance());
        assertEquals(1.45F, deep.attackSpeedMultiplier());

        UpgradeTiers miniBoss = HuskCombatAndUpgradeLogic.rollSpawnTiers(64, 0, 1.0F, false, true, 0.5, 0.5, 0.5);
        assertTrue(miniBoss.vitalityTier() >= 3);
        assertTrue(miniBoss.maxHealth() >= 42.0D);
    }

    @Test
    void couplesNightRaidHuskTiersToRaidLevel() {
        UpgradeTiers lv1HighRoll = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(1, 0.99, 0.99, 0.99);
        assertEquals(0, lv1HighRoll.maxTier());
        assertEquals(22.0D, lv1HighRoll.maxHealth());

        UpgradeTiers lv4High = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(4, 0.80, 0.80, 0.80);
        assertEquals(1, lv4High.maxTier());
        assertEquals(28.0D, lv4High.maxHealth());

        UpgradeTiers lv6High = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(6, 0.80, 0.80, 0.80);
        assertEquals(2, lv6High.maxTier());
        assertEquals(34.0D, lv6High.maxHealth());

        UpgradeTiers lv8High = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(8, 0.80, 0.80, 0.80);
        assertEquals(3, lv8High.maxTier());
        assertEquals(42.0D, lv8High.maxHealth());

        UpgradeTiers lv10High = HuskCombatAndUpgradeLogic.rollRaidSpawnTiers(10, 0.80, 0.80, 0.80);
        assertEquals(4, lv10High.maxTier());
        assertEquals(52.0D, lv10High.maxHealth());
    }

    @Test
    void selectsRangedMeleeOrUnarmedModeByEquipmentAndDistance() {
        // Hybrid husk (Bow + Sword): Bow at range, Sword up close, Sword if LOS blocked
        assertEquals(HuskWeaponMode.RANGED_BOW,
                HuskCombatAndUpgradeLogic.selectAttackMode(true, true, 64.0D, true));
        assertEquals(HuskWeaponMode.MELEE_WEAPON,
                HuskCombatAndUpgradeLogic.selectAttackMode(true, true, 9.0D, true));
        assertEquals(HuskWeaponMode.MELEE_WEAPON,
                HuskCombatAndUpgradeLogic.selectAttackMode(true, true, 64.0D, false));

        // Pure archer (Bow only) shoots down to 3 blocks, unarmed slam point-blank
        assertEquals(HuskWeaponMode.RANGED_BOW,
                HuskCombatAndUpgradeLogic.selectAttackMode(true, false, 12.0D, true));
        assertEquals(HuskWeaponMode.UNARMED_SLAM,
                HuskCombatAndUpgradeLogic.selectAttackMode(true, false, 4.0D, true));

        // Pure melee & unarmed
        assertEquals(HuskWeaponMode.MELEE_WEAPON,
                HuskCombatAndUpgradeLogic.selectAttackMode(false, true, 64.0D, true));
        assertEquals(HuskWeaponMode.UNARMED_SLAM,
                HuskCombatAndUpgradeLogic.selectAttackMode(false, false, 64.0D, true));
    }

    @Test
    void validatesVineYankAndHighGroundPillarSkills() {
        assertTrue(HuskCombatAndUpgradeLogic.shouldAttemptVineYank(0, 64.0D, true, true, HuskWeaponMode.MELEE_WEAPON));
        assertFalse(HuskCombatAndUpgradeLogic.shouldAttemptVineYank(10, 64.0D, true, true, HuskWeaponMode.MELEE_WEAPON));
        assertFalse(HuskCombatAndUpgradeLogic.shouldAttemptVineYank(0, 64.0D, true, true, HuskWeaponMode.RANGED_BOW));
        assertFalse(HuskCombatAndUpgradeLogic.shouldAttemptVineYank(0, 9.0D, true, true, HuskWeaponMode.MELEE_WEAPON));
        assertFalse(HuskCombatAndUpgradeLogic.shouldAttemptVineYank(0, 225.0D, true, true, HuskWeaponMode.MELEE_WEAPON));

        double[] yank = HuskCombatAndUpgradeLogic.computeVineYankVelocity(10.0D, 64.0D, 0.0D, 0.0D, 64.0D, 0.0D);
        assertTrue(yank[0] < -0.5D);
        assertTrue(yank[1] >= 0.28D && yank[1] <= 0.55D);

        assertTrue(HuskCombatAndUpgradeLogic.shouldUseHighGroundPillar(true, false, 0, true, true));
        assertFalse(HuskCombatAndUpgradeLogic.shouldUseHighGroundPillar(true, true, 0, true, true));
        assertFalse(HuskCombatAndUpgradeLogic.shouldUseHighGroundPillar(true, false, 0, false, true));
    }

    @Test
    void verifiesDropProbabilitiesIncludingMysticStaff15Percent() {
        assertTrue(HuskCombatAndUpgradeLogic.shouldDropMysticStaff(0.00D));
        assertTrue(HuskCombatAndUpgradeLogic.shouldDropMysticStaff(0.1499D));
        assertFalse(HuskCombatAndUpgradeLogic.shouldDropMysticStaff(0.15D));
        assertFalse(HuskCombatAndUpgradeLogic.shouldDropMysticStaff(0.85D));

        assertEquals(40, HuskCombatAndUpgradeLogic.computeMysticStaffDropCharge(0.0D));
        assertEquals(100, HuskCombatAndUpgradeLogic.computeMysticStaffDropCharge(1.0D));

        assertEquals(2, HuskCombatAndUpgradeLogic.computeWispAmethystCount(0.1D));
        assertEquals(1, HuskCombatAndUpgradeLogic.computeWispAmethystCount(0.8D));
        assertEquals(2, HuskCombatAndUpgradeLogic.computeWispCoalCount(0.1D));
        assertEquals(1, HuskCombatAndUpgradeLogic.computeWispCoalCount(0.3D));
        assertEquals(0, HuskCombatAndUpgradeLogic.computeWispCoalCount(0.6D));

        assertEquals(3, HuskCombatAndUpgradeLogic.computeHuskAmethystCount(3, 0.1D));
        assertEquals(1, HuskCombatAndUpgradeLogic.computeHuskAmethystCount(1, 0.9D));
        assertTrue(HuskCombatAndUpgradeLogic.shouldHuskDropEquipment(0.19D, 0));
        assertFalse(HuskCombatAndUpgradeLogic.shouldHuskDropEquipment(0.25D, 0));
        assertTrue(HuskCombatAndUpgradeLogic.shouldHuskDropEquipment(0.25D, 1));
    }

    @Test
    void rollsArchetypeAndAttackSpeedCooldown() {
        assertEquals(HuskArchetype.MELEE_FIGHTER, HuskCombatAndUpgradeLogic.rollSpawnArchetype(0.20D));
        assertEquals(HuskArchetype.RANGED_SKIRMISHER, HuskCombatAndUpgradeLogic.rollSpawnArchetype(0.55D));
        assertEquals(HuskArchetype.STAFF_WALKER, HuskCombatAndUpgradeLogic.rollSpawnArchetype(0.90D));

        assertEquals(24, HuskCombatAndUpgradeLogic.computeAttackCooldownTicks(24, 0));
        assertEquals(17, HuskCombatAndUpgradeLogic.computeAttackCooldownTicks(24, 5));
    }

    @Test
    void balancesMysticBoltDamageAndCooldownAcrossTiers() {
        assertEquals(3.00F, HuskCombatAndUpgradeLogic.computeMysticBoltDamage(0), 0.001F);
        assertEquals(3.72F, HuskCombatAndUpgradeLogic.computeMysticBoltDamage(3), 0.001F);
        assertEquals(3.96F, HuskCombatAndUpgradeLogic.computeMysticBoltDamage(4), 0.001F);
        assertEquals(4.20F, HuskCombatAndUpgradeLogic.computeMysticBoltDamage(5), 0.001F);
        assertEquals(4.20F, HuskCombatAndUpgradeLogic.computeMysticBoltDamage(99), 0.001F);

        assertEquals(70, HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(0));
        assertEquals(61, HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(3));
        assertEquals(58, HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(4));
        assertEquals(55, HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(5));
        assertEquals(55, HuskCombatAndUpgradeLogic.computeMysticBoltCooldownTicks(99));
    }
}
