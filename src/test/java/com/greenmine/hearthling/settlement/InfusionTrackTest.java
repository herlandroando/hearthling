package com.greenmine.hearthling.settlement;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InfusionTrackTest {
    @Test
    void hasteAndAegisScaleThroughAllFourTiers() {
        assertEquals(1.00f, InfusionTrack.getWorkSpeedMultiplier(0), 0.001f);
        assertEquals(1.75f, InfusionTrack.getWorkSpeedMultiplier(4), 0.001f);
        assertEquals(0.0D, InfusionTrack.getMoveSpeedBonus(0), 0.0001D);
        assertEquals(0.060D, InfusionTrack.getMoveSpeedBonus(4), 0.0001D);

        assertEquals(0.0D, InfusionTrack.getArmorBonus(0), 0.001D);
        assertEquals(16.0D, InfusionTrack.getArmorBonus(4), 0.001D);
        assertEquals(0.65D, InfusionTrack.getKnockbackResistance(4), 0.001D);

        assertNull(InfusionTrack.getNextSpec(InfusionTrack.HASTE, 4));
        assertNull(InfusionTrack.getNextSpec(InfusionTrack.AEGIS, 4));
    }

    @Test
    void settlementUpgradesAndPersistsAllThreeInfusionTracks() {
        PlayerSettlement s = new PlayerSettlement(UUID.randomUUID());
        EarthlingRecord rec = s.createNamedEarthling("Cedar", 8);

        for (int i = 0; i < 4; i++) {
            assertTrue(s.upgradeHasteTier(rec.getEarthlingId()));
            assertTrue(s.upgradeAegisTier(rec.getEarthlingId()));
        }
        assertFalse(s.upgradeHasteTier(rec.getEarthlingId()));
        assertFalse(s.upgradeAegisTier(rec.getEarthlingId()));

        CompoundTag nbt = s.toNbt();
        PlayerSettlement loaded = PlayerSettlement.fromNbt(nbt);
        EarthlingRecord loadedRec = loaded.getEarthling(rec.getEarthlingId());
        assertNotNull(loadedRec);
        assertEquals(4, loadedRec.getHasteTier());
        assertEquals(4, loadedRec.getAegisTier());
    }
}
