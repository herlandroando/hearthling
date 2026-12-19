package com.greenmine.hearthling.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.OwnableEntity;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingAllianceTest {
    @Test
    void sameOwnerChecksHandleNullsAndMismatches() {
        UUID ownerA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();

        assertTrue(EarthlingAllianceHelper.isSameOwner(ownerA, UUID.fromString(ownerA.toString())));
        assertFalse(EarthlingAllianceHelper.isSameOwner(ownerA, ownerB));
        assertFalse(EarthlingAllianceHelper.isSameOwner(ownerA, null));
        assertFalse(EarthlingAllianceHelper.isSameOwner(null, ownerA));
    }

    @Test
    void readsOwnerUuidFromCommonNbtFormats() {
        UUID owner = UUID.randomUUID();

        CompoundTag intArrayOwner = new CompoundTag();
        intArrayOwner.putUUID("Owner", owner);
        assertEquals(owner, EarthlingAllianceHelper.readOwnerUuidFromTag(intArrayOwner));

        CompoundTag summonerTag = new CompoundTag();
        summonerTag.putUUID("SummonerUUID", owner);
        assertEquals(owner, EarthlingAllianceHelper.readOwnerUuidFromTag(summonerTag));

        CompoundTag stringTag = new CompoundTag();
        stringTag.putString("CasterUUID", owner.toString());
        assertEquals(owner, EarthlingAllianceHelper.readOwnerUuidFromTag(stringTag));

        CompoundTag invalidTag = new CompoundTag();
        invalidTag.putString("Owner", "not-a-valid-uuid");
        assertNull(EarthlingAllianceHelper.readOwnerUuidFromTag(invalidTag));
        assertNull(EarthlingAllianceHelper.readOwnerUuidFromTag(null));
    }

    @Test
    void discoversThirdPartyOwnerUuidMethods() {
        UUID owner = UUID.randomUUID();

        assertEquals(owner, EarthlingAllianceHelper.resolveOwnerUuidByMethod(new DummySummonWithGetter(owner)));
        assertEquals(owner, EarthlingAllianceHelper.resolveOwnerUuidByMethod(new DummySummonerGetter(owner)));
        assertNull(EarthlingAllianceHelper.resolveOwnerUuidByMethod(new DummyUnownedMob()));
    }

    @Test
    void earthlingEntityImplementsOwnableEntity() {
        assertTrue(OwnableEntity.class.isAssignableFrom(EarthlingEntity.class));
    }

    public static final class DummySummonWithGetter {
        private final UUID owner;

        DummySummonWithGetter(UUID owner) {
            this.owner = owner;
        }

        public UUID getOwnerUUID() {
            return owner;
        }
    }

    public static final class DummySummonerGetter {
        private final UUID summoner;

        DummySummonerGetter(UUID summoner) {
            this.summoner = summoner;
        }

        public UUID getSummonerUUID() {
            return summoner;
        }
    }

    public static final class DummyUnownedMob {}
}
