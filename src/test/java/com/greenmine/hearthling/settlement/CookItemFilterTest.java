package com.greenmine.hearthling.settlement;

import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CookItemFilterTest {

    @Test
    void whitelistAndBlacklistMatchingWorkForModdedIds() {
        assertTrue(CookItemFilter.ANY.isAny());
        assertFalse(CookItemFilter.ANY.isExplicitWhitelist());
        assertTrue(CookItemFilter.ANY.matchesOutputItemId("farmersdelight:beef_stew"));
        assertTrue(CookItemFilter.ANY.matchesOutputItemId("alexsmobs:cooked_catfish"));
        assertEquals("Any Dish", CookItemFilter.ANY.getDisplayName());

        CookItemFilter whitelist = CookItemFilter.ofWhitelist(List.of(
                "farmersdelight:beef_stew",
                "alexsmobs:cooked_catfish"
        ));
        assertFalse(whitelist.isAny());
        assertTrue(whitelist.isExplicitWhitelist());
        assertFalse(whitelist.isBlacklist());
        assertTrue(whitelist.matchesOutputItemId("farmersdelight:beef_stew"));
        assertTrue(whitelist.matchesOutputItemId("alexsmobs:cooked_catfish"));
        assertFalse(whitelist.matchesOutputItemId("minecraft:cooked_beef"));
        assertTrue(whitelist.getDisplayName().contains("+1"));

        CookItemFilter blacklist = whitelist.withMode(CookItemFilter.FilterMode.BLACKLIST);
        assertTrue(blacklist.isBlacklist());
        assertFalse(blacklist.isExplicitWhitelist());
        assertFalse(blacklist.matchesOutputItemId("farmersdelight:beef_stew"));
        assertFalse(blacklist.matchesOutputItemId("alexsmobs:cooked_catfish"));
        assertTrue(blacklist.matchesOutputItemId("minecraft:cooked_beef"));
        assertTrue(blacklist.getDisplayName().startsWith("No "));

        CookItemFilter emptyBlacklist = CookItemFilter.ofBlacklist(List.of());
        assertTrue(emptyBlacklist.isAny());
        assertTrue(emptyBlacklist.isBlacklist());
        assertFalse(emptyBlacklist.isExplicitWhitelist());
    }

    @Test
    void nbtRoundTripAndToggleWork() {
        CookItemFilter filter = CookItemFilter.ANY
                .withToggledItemId("farmersdelight:fried_rice")
                .withToggledItemId("nethersdelight:grilled_strider")
                .withMode(CookItemFilter.FilterMode.BLACKLIST);

        ListTag tag = filter.toNbtList();
        CookItemFilter loaded = CookItemFilter.fromNbtList(tag, filter.isBlacklist());
        assertEquals(filter, loaded);
        assertFalse(loaded.matchesOutputItemId("farmersdelight:fried_rice"));
        assertTrue(loaded.matchesOutputItemId("minecraft:cooked_porkchop"));

        CookItemFilter cleared = loaded
                .withMode(CookItemFilter.FilterMode.WHITELIST)
                .withToggledItemId("farmersdelight:fried_rice")
                .withToggledItemId("nethersdelight:grilled_strider");
        assertTrue(cleared.isAny());
    }
}
