package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.settlement.BlacksmithMaterialFilter.MaterialTier;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BlacksmithMaterialFilterTest {
    @Test
    void defaultAllowsStoneAndIronOnly() {
        BlacksmithMaterialFilter def = BlacksmithMaterialFilter.DEFAULT;
        assertFalse(def.isEmpty());
        assertTrue(def.allowsTier(MaterialTier.STONE));
        assertTrue(def.allowsTier(MaterialTier.IRON));
        assertFalse(def.allowsTier(MaterialTier.WOOD));
        assertFalse(def.allowsTier(MaterialTier.GOLD));
        assertFalse(def.allowsTier(MaterialTier.DIAMOND));
        assertFalse(def.allowsTier(MaterialTier.NETHERITE));
        assertFalse(def.allowsTier(MaterialTier.MODDED));
        assertEquals("Stone, Iron", def.getDisplayName());
    }

    @Test
    void toggleAndNbtRoundtripWorkCleanly() {
        BlacksmithMaterialFilter updated = BlacksmithMaterialFilter.DEFAULT
                .withToggled(MaterialTier.DIAMOND)
                .withToggled(MaterialTier.STONE);
        assertFalse(updated.allowsTier(MaterialTier.STONE));
        assertTrue(updated.allowsTier(MaterialTier.IRON));
        assertTrue(updated.allowsTier(MaterialTier.DIAMOND));

        ListTag tag = updated.toNbtList();
        BlacksmithMaterialFilter loaded = BlacksmithMaterialFilter.fromNbtList(tag);
        assertEquals(updated, loaded);
    }

    @Test
    void missingNbtListFallsBackToDefaultAndEmptyListMeansNone() {
        assertEquals(BlacksmithMaterialFilter.DEFAULT, BlacksmithMaterialFilter.fromNbtList(null));

        ListTag empty = new ListTag();
        BlacksmithMaterialFilter none = BlacksmithMaterialFilter.fromNbtList(empty);
        assertTrue(none.isEmpty());
        assertEquals("None (Smelt Only)", none.getDisplayName());

        ListTag unknownOnly = new ListTag();
        unknownOnly.add(StringTag.valueOf("NOT_A_TIER"));
        assertTrue(BlacksmithMaterialFilter.fromNbtList(unknownOnly).isEmpty());
        assertEquals(BlacksmithMaterialFilter.of(Set.of(MaterialTier.IRON)),
                BlacksmithMaterialFilter.DEFAULT.withToggled(MaterialTier.STONE));
    }
}
