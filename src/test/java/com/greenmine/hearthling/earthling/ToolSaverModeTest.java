package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingInventory;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToolSaverModeTest {
    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test
    void valuableModeProtectsIronPlusAndEnchantedAtOneDurability() {
        // Iron pickaxe (250 max) at 1 remaining durability -> protected
        assertTrue(ToolSaverMode.shouldProtect(ToolSaverMode.VALUABLE, 250, 249, false, true));
        // Iron pickaxe at 2 remaining durability -> not yet protected
        assertFalse(ToolSaverMode.shouldProtect(ToolSaverMode.VALUABLE, 250, 248, false, true));
        // Unenchanted stone pickaxe (131 max) -> allowed to break
        assertFalse(ToolSaverMode.shouldProtect(ToolSaverMode.VALUABLE, 131, 130, false, false));
        // Enchanted stone pickaxe -> protected
        assertTrue(ToolSaverMode.shouldProtect(ToolSaverMode.VALUABLE, 131, 130, true, false));
    }

    @Test
    void enchantedOnlyProtectsOnlyEnchantedItems() {
        assertFalse(ToolSaverMode.shouldProtect(ToolSaverMode.ENCHANTED_ONLY, 250, 249, false, true));
        assertTrue(ToolSaverMode.shouldProtect(ToolSaverMode.ENCHANTED_ONLY, 250, 249, true, true));
        assertTrue(ToolSaverMode.shouldProtect(ToolSaverMode.ENCHANTED_ONLY, 131, 130, true, false));
    }

    @Test
    void offModeNeverProtects() {
        assertFalse(ToolSaverMode.shouldProtect(ToolSaverMode.OFF, 1561, 1560, true, true));
        assertFalse(ToolSaverMode.shouldProtect(ToolSaverMode.OFF, 250, 250, true, true));
    }

    @Test
    void taskSettingsPersistsToolSaverMode() {
        TaskSettings s = new TaskSettings();
        assertEquals(ToolSaverMode.VALUABLE, s.getToolSaverMode());
        s.setToolSaverMode(ToolSaverMode.ENCHANTED_ONLY);

        CompoundTag tag = s.toTag();
        TaskSettings loaded = new TaskSettings();
        loaded.fromTag(tag);
        assertEquals(ToolSaverMode.ENCHANTED_ONLY, loaded.getToolSaverMode());
    }

    @Test
    void valuableModeProtectsFishingRodAtOneDurability() {
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        int max = rod.getMaxDamage();
        rod.setDamageValue(max - 2);
        assertFalse(ToolSaverMode.isProtected(rod, ToolSaverMode.VALUABLE));
        assertTrue(ToolSaverMode.qualifiesForMode(rod, ToolSaverMode.VALUABLE));

        // Damaging at 2 remaining leaves 1 durability intact; further damage clamps at 1 instead of breaking
        EarthlingInventory.damageStackSafely(rod, 1, null, ToolSaverMode.VALUABLE);
        assertFalse(rod.isEmpty());
        assertEquals(max - 1, rod.getDamageValue());
        assertTrue(ToolSaverMode.isProtected(rod, ToolSaverMode.VALUABLE));

        EarthlingInventory.damageStackSafely(rod, 1, null, ToolSaverMode.VALUABLE);
        assertFalse(rod.isEmpty());
        assertEquals(max - 1, rod.getDamageValue());

        // ensureToolMatching skips the protected 1-durability rod when no replacement exists
        EarthlingInventory inv = new EarthlingInventory();
        inv.getHandler().setStackInSlot(0, rod);
        assertEquals(-1, inv.ensureToolMatching(
                s -> s.getItem() instanceof FishingRodItem, ToolSaverMode.VALUABLE, null, null));

        // ENCHANTED_ONLY and OFF still allow unenchanted fishing rods to break
        assertFalse(ToolSaverMode.isProtected(rod, ToolSaverMode.ENCHANTED_ONLY));
        assertFalse(ToolSaverMode.isProtected(rod, ToolSaverMode.OFF));
        ItemStack offRod = rod.copy();
        EarthlingInventory.damageStackSafely(offRod, 1, null, ToolSaverMode.OFF);
        assertTrue(offRod.isEmpty());
    }
}
