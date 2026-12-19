package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.settlement.ChronicleProgress.Chapter;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ChronicleProgressTest {

    @Test
    void unlocksAllSevenChaptersSequentiallyAndOnlyOnce() {
        ChronicleProgress progress = new ChronicleProgress();
        assertEquals(0, progress.getUnlockedCount());
        assertEquals(7, progress.getTotalChapters());
        assertNull(progress.getLatestUnlocked());

        assertTrue(progress.recordTotemPlaced());
        assertFalse(progress.recordEarthlingSummoned()); // Already unlocked CH1
        assertTrue(progress.isUnlocked(Chapter.CH1_AWAKENED_PROMISE));
        assertEquals(Chapter.CH1_AWAKENED_PROMISE, progress.getLatestUnlocked());

        assertTrue(progress.recordShadowSurge());
        assertFalse(progress.recordShadowSurge());
        assertEquals(2, progress.getShadowSurgesWitnessed());
        assertTrue(progress.isUnlocked(Chapter.CH2_ASHES_OF_LIGHT));

        assertTrue(progress.recordEnemyDefeat("hearthling:hollow_husk"));
        assertFalse(progress.recordEnemyDefeat("hollow_husk"));
        assertEquals(2, progress.getHollowHusksDefeated());
        assertTrue(progress.isUnlocked(Chapter.CH3_FALLEN_BROTHERS));

        assertTrue(progress.recordEclipseSigilCollected(2));
        assertFalse(progress.recordEnemyDefeat("hearthling:eclipse_warden"));
        assertEquals(2, progress.getEclipseSigilsCollected());
        assertEquals(1, progress.getEclipseWardensDefeated());
        assertTrue(progress.isUnlocked(Chapter.CH4_THE_ECLIPSE_VEIL));

        assertTrue(progress.recordVoidCrackOpened());
        assertEquals(1, progress.getVoidCracksOpened());
        assertTrue(progress.isUnlocked(Chapter.CH5_SKY_TORN_OPEN));

        assertTrue(progress.recordEnemyDefeat("VOID_WEAVER"));
        assertEquals(1, progress.getVoidWeaversDefeated());
        assertTrue(progress.isUnlocked(Chapter.CH6_HEART_OF_THE_WEAVER));

        assertFalse(progress.isTotemAwakened());
        assertTrue(progress.recordTotemAwakened());
        assertFalse(progress.recordTotemAwakened());
        assertTrue(progress.isTotemAwakened());
        assertTrue(progress.isUnlocked(Chapter.CH7_INNER_HEARTH));
        assertEquals(7, progress.getUnlockedCount());
        assertEquals(Chapter.CH7_INNER_HEARTH, progress.getLatestUnlocked());
    }

    @Test
    void ignoresUnknownOrNullEnemiesAndZeroSigils() {
        ChronicleProgress progress = new ChronicleProgress();
        assertFalse(progress.recordEnemyDefeat(null));
        assertFalse(progress.recordEnemyDefeat(""));
        assertFalse(progress.recordEnemyDefeat("minecraft:zombie"));
        assertFalse(progress.recordEclipseSigilCollected(0));
        assertFalse(progress.recordEclipseSigilCollected(-3));
        assertEquals(0, progress.getUnlockedCount());
        assertEquals(0, progress.getEclipseSigilsCollected());
    }

    @Test
    void serializesAndClampsNbtRoundTrip() {
        ChronicleProgress original = new ChronicleProgress();
        original.recordTotemPlaced();
        original.recordShadowSurge();
        original.recordEnemyDefeat("hearthling:umbral_wisp");
        original.recordEnemyDefeat("hearthling:hollow_husk");
        original.recordEnemyDefeat("hearthling:eclipse_warden");
        original.recordEclipseSigilCollected(4);
        original.recordVoidCrackOpened();
        original.recordEnemyDefeat("hearthling:void_weaver");
        original.recordTotemAwakened();

        CompoundTag nbt = original.toNbt();
        ChronicleProgress restored = ChronicleProgress.fromNbt(nbt);

        assertEquals(original.getUnlockedMask(), restored.getUnlockedMask());
        assertEquals(1, restored.getShadowSurgesWitnessed());
        assertEquals(1, restored.getUmbralWispsDefeated());
        assertEquals(1, restored.getHollowHusksDefeated());
        assertEquals(1, restored.getEclipseWardensDefeated());
        assertEquals(4, restored.getEclipseSigilsCollected());
        assertEquals(1, restored.getVoidCracksOpened());
        assertEquals(1, restored.getVoidWeaversDefeated());
        assertTrue(restored.isTotemAwakened());

        // Malformed negative counters and out-of-range bits are sanitized
        CompoundTag dirty = new CompoundTag();
        dirty.putInt("UnlockedMask", 0xFFFF);
        dirty.putInt("ShadowSurges", -5);
        ChronicleProgress sanitized = ChronicleProgress.fromNbt(dirty);
        assertEquals(7, sanitized.getUnlockedCount());
        assertEquals(0, sanitized.getShadowSurgesWitnessed());
    }

    @Test
    void integratesWithPlayerSettlementAndBackfillsLegacySaves() {
        PlayerSettlement settlement = new PlayerSettlement(UUID.randomUUID());
        assertEquals(0, settlement.getChronicle().getUnlockedCount());

        assertTrue(settlement.tryPlaceTotem("minecraft:overworld", new BlockPos(12, 64, -8)));
        assertTrue(settlement.getChronicle().isUnlocked(Chapter.CH1_AWAKENED_PROMISE));

        settlement.getChronicle().recordShadowSurge();
        settlement.getChronicle().recordTotemAwakened();
        assertTrue(settlement.isTotemAwakened());

        CompoundTag saved = settlement.toNbt();
        PlayerSettlement loaded = PlayerSettlement.fromNbt(saved);
        assertTrue(loaded.getChronicle().isUnlocked(Chapter.CH1_AWAKENED_PROMISE));
        assertTrue(loaded.getChronicle().isUnlocked(Chapter.CH2_ASHES_OF_LIGHT));
        assertTrue(loaded.getChronicle().isUnlocked(Chapter.CH7_INNER_HEARTH));
        assertTrue(loaded.isTotemAwakened());

        // Legacy NBT without "Chronicle" tag backfills CH1 when Totem or Earthling exists
        CompoundTag legacy = settlement.toNbt();
        legacy.remove("Chronicle");
        PlayerSettlement migrated = PlayerSettlement.fromNbt(legacy);
        assertTrue(migrated.getChronicle().isUnlocked(Chapter.CH1_AWAKENED_PROMISE));
        assertFalse(migrated.isTotemAwakened());
    }
}
