package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.SurgeMobType;
import com.greenmine.hearthling.settlement.ChronicleProgress.Chapter;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure-logic planner for night-only progressive Umbral settlement raids once a player
 * activates their Hearthling Totem and keeps active Earthlings in the world.
 */
public final class NightRaidPlanner {
    public static final long NO_PREVIOUS_RAID = Long.MIN_VALUE;
    public static final long NIGHT_START_TIME = 13000L;
    public static final long NIGHT_END_TIME = 23000L;
    public static final long INCENSE_TARGET_NIGHT_TIME = 14000L;
    public static final long INCENSE_RESEED_LATE_NIGHT_TIME = 21000L;
    public static final int DEFAULT_RAID_MIN_RADIUS = BrightAuraService.TOTEM_AURA_RADIUS + 4;
    public static final int DEFAULT_RAID_MAX_RADIUS = BrightAuraService.TOTEM_AURA_RADIUS + 20;
    public static final int DEFAULT_MAX_RAID_LEVEL = 10;
    public static final int DEFAULT_MAX_WAVE_SIZE = 12;

    public enum RaidOutcome {
        ONGOING,
        VICTORY,
        DAWN_RETREAT,
        DEFEAT
    }

    public enum IncenseUseGateResult {
        ALLOWED,
        RAIDS_DISABLED,
        NO_TOTEM,
        WRONG_DIMENSION,
        TOTEM_UNLOADED,
        THREAT_NOT_ACTIVATED,
        TOTEM_AWAKENED,
        RAID_ALREADY_ACTIVE,
        NO_ACTIVE_EARTHLINGS
    }

    private NightRaidPlanner() {}

    /**
     * Returns true during the standard Minecraft night monster window (13000..22999).
     */
    public static boolean isNightTime(long dayTime) {
        long timeOfDay = Math.floorMod(dayTime, 24000L);
        return timeOfDay >= NIGHT_START_TIME && timeOfDay < NIGHT_END_TIME;
    }

    /**
     * Evaluates whether a settlement should receive a night-only Umbral raid on this check.
     */
    public static boolean shouldTriggerNightRaid(
            boolean raidsEnabled,
            boolean hasPlacedTotem,
            boolean darkThreatActivated,
            boolean totemAwakened,
            int activeEarthlingCount,
            long dayTime,
            long gameTime,
            long lastRaidGameTime,
            int cooldownTicks
    ) {
        return shouldTriggerNightRaid(
                raidsEnabled,
                hasPlacedTotem,
                darkThreatActivated,
                totemAwakened,
                false,
                false,
                activeEarthlingCount,
                dayTime,
                gameTime,
                lastRaidGameTime,
                cooldownTicks
        );
    }

    /**
     * Evaluates whether a settlement should start a new night-only Umbral raid wave.
     */
    public static boolean shouldTriggerNightRaid(
            boolean raidsEnabled,
            boolean hasPlacedTotem,
            boolean darkThreatActivated,
            boolean totemAwakened,
            boolean allowAfterAwakening,
            boolean hasActiveRaid,
            int activeEarthlingCount,
            long dayTime,
            long gameTime,
            long lastRaidGameTime,
            int cooldownTicks
    ) {
        if (!raidsEnabled || !hasPlacedTotem || !darkThreatActivated || hasActiveRaid) {
            return false;
        }
        if (totemAwakened && !allowAfterAwakening) {
            return false;
        }
        if (activeEarthlingCount <= 0) {
            return false;
        }
        if (!isNightTime(dayTime)) {
            return false;
        }
        if (lastRaidGameTime == NO_PREVIOUS_RAID) {
            return true;
        }
        long elapsed = gameTime - lastRaidGameTime;
        return elapsed >= Math.max(200L, cooldownTicks);
    }

    /**
     * Evaluates whether a player can consume Umbral Incense to immediately summon an Umbral raid.
     */
    public static IncenseUseGateResult evaluateIncenseTrigger(
            boolean raidsEnabled,
            boolean hasPlacedTotem,
            boolean sameDimension,
            boolean totemLoaded,
            boolean darkThreatActivated,
            boolean totemAwakened,
            boolean allowAfterAwakening,
            boolean hasActiveRaid,
            int activeEarthlingCount
    ) {
        if (!raidsEnabled) {
            return IncenseUseGateResult.RAIDS_DISABLED;
        }
        if (!hasPlacedTotem) {
            return IncenseUseGateResult.NO_TOTEM;
        }
        if (!sameDimension) {
            return IncenseUseGateResult.WRONG_DIMENSION;
        }
        if (!totemLoaded) {
            return IncenseUseGateResult.TOTEM_UNLOADED;
        }
        if (!darkThreatActivated) {
            return IncenseUseGateResult.THREAT_NOT_ACTIVATED;
        }
        if (totemAwakened && !allowAfterAwakening) {
            return IncenseUseGateResult.TOTEM_AWAKENED;
        }
        if (hasActiveRaid) {
            return IncenseUseGateResult.RAID_ALREADY_ACTIVE;
        }
        if (activeEarthlingCount <= 0) {
            return IncenseUseGateResult.NO_ACTIVE_EARTHLINGS;
        }
        return IncenseUseGateResult.ALLOWED;
    }

    /**
     * Returns true when Umbral Incense should shift world time to night (daytime or near dawn).
     */
    public static boolean shouldShiftTimeForIncense(long dayTime) {
        long timeOfDay = Math.floorMod(dayTime, 24000L);
        return timeOfDay < NIGHT_START_TIME || timeOfDay >= INCENSE_RESEED_LATE_NIGHT_TIME;
    }

    /**
     * Computes the night target dayTime for Umbral Incense while preserving the current day index.
     */
    public static long computeIncenseNightDayTime(long dayTime) {
        long dayIndex = Math.floorDiv(dayTime, 24000L);
        return dayIndex * 24000L + INCENSE_TARGET_NIGHT_TIME;
    }

    /**
     * Computes the maximum Raid Level unlocked by Chronicle progression, bounded by {@code configuredMaxLevel}.
     */
    public static int computeMaxAllowedRaidLevel(ChronicleProgress chronicle, int configuredMaxLevel) {
        int maxCfg = Math.max(1, configuredMaxLevel);
        if (chronicle == null) {
            return Math.min(maxCfg, 3);
        }
        if (chronicle.isTotemAwakened()
                || chronicle.isUnlocked(Chapter.CH5_SKY_TORN_OPEN)
                || chronicle.isUnlocked(Chapter.CH6_HEART_OF_THE_WEAVER)
                || chronicle.isUnlocked(Chapter.CH7_INNER_HEARTH)) {
            return maxCfg;
        }
        if (chronicle.isUnlocked(Chapter.CH4_THE_ECLIPSE_VEIL)) {
            return Math.min(maxCfg, 7);
        }
        if (chronicle.isUnlocked(Chapter.CH2_ASHES_OF_LIGHT)
                || chronicle.isUnlocked(Chapter.CH3_FALLEN_BROTHERS)) {
            return Math.min(maxCfg, 5);
        }
        return Math.min(maxCfg, 3);
    }

    /**
     * Picks a specific capped-victory alert translation key indicating which Chronicle milestone
     * (or configured max cap) prevents advancing past {@code clearedLevel}.
     */
    public static String resolveCappedVictoryTranslationKey(
            ChronicleProgress chronicle,
            int clearedLevel,
            int configuredMaxLevel
    ) {
        int maxCfg = Math.max(1, configuredMaxLevel);
        if (clearedLevel >= maxCfg) {
            return "alert.hearthling.night_raid_won_max";
        }
        if (chronicle == null
                || (!chronicle.isUnlocked(Chapter.CH2_ASHES_OF_LIGHT)
                && !chronicle.isUnlocked(Chapter.CH3_FALLEN_BROTHERS))) {
            return "alert.hearthling.night_raid_won_capped_ch2";
        }
        if (!chronicle.isUnlocked(Chapter.CH4_THE_ECLIPSE_VEIL)) {
            return "alert.hearthling.night_raid_won_capped_ch4";
        }
        if (!chronicle.isTotemAwakened()
                && !chronicle.isUnlocked(Chapter.CH5_SKY_TORN_OPEN)
                && !chronicle.isUnlocked(Chapter.CH6_HEART_OF_THE_WEAVER)
                && !chronicle.isUnlocked(Chapter.CH7_INNER_HEARTH)) {
            return "alert.hearthling.night_raid_won_capped_ch5";
        }
        return "alert.hearthling.night_raid_won_capped";
    }

    /**
     * Resolves the state of an ongoing raid wave.
     */
    public static RaidOutcome resolveActiveRaidOutcome(
            boolean isNight,
            int activeEarthlingCount,
            int remainingRaiderCount
    ) {
        if (remainingRaiderCount <= 0) {
            return RaidOutcome.VICTORY;
        }
        if (activeEarthlingCount <= 0) {
            return RaidOutcome.DEFEAT;
        }
        if (!isNight) {
            return RaidOutcome.DAWN_RETREAT;
        }
        return RaidOutcome.ONGOING;
    }

    /**
     * Computes the initial {@code lastNightRaidGameTime} seed when Totem threat is first
     * activated so the player gets a fair grace period before the first night raid spawns.
     */
    public static long computeInitialGraceLastRaidTick(long gameTime, int cooldownTicks, int firstDelayTicks) {
        int clampedDelay = Math.max(0, Math.min(cooldownTicks, firstDelayTicks));
        return gameTime - Math.max(0, cooldownTicks - clampedDelay);
    }

    /**
     * Plans a progressive Umbral raid wave scaled by {@code raidLevel} (independent of Earthling count)
     * and capped at {@code maxWaveSize}.
     */
    public static List<SurgeMobType> planWaveForLevel(int raidLevel, int maxWaveSize) {
        int level = Math.max(1, raidLevel);
        int cap = Math.max(2, maxWaveSize);

        int wisps;
        int husks;
        int mystics;
        int wardens;

        switch (Math.min(level, 10)) {
            case 1 -> { wisps = 1; husks = 1; mystics = 0; wardens = 0; }
            case 2 -> { wisps = 1; husks = 2; mystics = 0; wardens = 0; }
            case 3 -> { wisps = 2; husks = 2; mystics = 0; wardens = 0; }
            case 4 -> { wisps = 2; husks = 2; mystics = 1; wardens = 0; }
            case 5 -> { wisps = 2; husks = 2; mystics = 1; wardens = 1; }
            case 6 -> { wisps = 2; husks = 3; mystics = 1; wardens = 1; }
            case 7 -> { wisps = 3; husks = 3; mystics = 1; wardens = 1; }
            case 8 -> { wisps = 3; husks = 4; mystics = 1; wardens = 1; }
            case 9 -> { wisps = 4; husks = 4; mystics = 1; wardens = 1; }
            default -> { wisps = 4; husks = 4; mystics = 2; wardens = 1; }
        }

        List<SurgeMobType> wave = new ArrayList<>(cap);
        for (int i = 0; i < wisps; i++) wave.add(SurgeMobType.UMBRAL_WISP);
        for (int i = 0; i < husks; i++) wave.add(SurgeMobType.HOLLOW_HUSK);
        for (int i = 0; i < mystics; i++) wave.add(SurgeMobType.HOLLOW_MYSTIC);
        for (int i = 0; i < wardens; i++) wave.add(SurgeMobType.ECLIPSE_WARDEN);

        for (int extra = 11; extra <= level && wave.size() < cap; extra++) {
            int cycle = (extra - 11) % 4;
            switch (cycle) {
                case 0 -> wave.add(SurgeMobType.HOLLOW_HUSK);
                case 1 -> wave.add(SurgeMobType.UMBRAL_WISP);
                case 2 -> wave.add(SurgeMobType.HOLLOW_MYSTIC);
                case 3 -> wave.add(wardens < 2 ? SurgeMobType.ECLIPSE_WARDEN : SurgeMobType.HOLLOW_HUSK);
            }
            if (cycle == 3 && wardens < 2) {
                wardens++;
            }
        }

        if (wave.size() > cap) {
            return List.copyOf(wave.subList(0, cap));
        }
        return List.copyOf(wave);
    }

    /**
     * Computes an integer [dx, dz] ring offset outside the Totem's Bright Aura.
     */
    public static int[] computeRingOffset(double angleRad, int distanceBlocks) {
        int r = Math.max(DEFAULT_RAID_MIN_RADIUS, distanceBlocks);
        int dx = (int) Math.round(Math.cos(angleRad) * r);
        int dz = (int) Math.round(Math.sin(angleRad) * r);
        return new int[]{dx, dz};
    }
}
