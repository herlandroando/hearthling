package com.greenmine.hearthling.earthling.sim;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModdedCookCompatTest {

    @Test
    void toolDurabilitySafetyProtectsLastDurabilityPoint() {
        ItemStack ironSword = new ItemStack(Items.IRON_SWORD);
        assertTrue(ModdedCookCompatHelper.isToolSafeToUse(ironSword));

        ironSword.setDamageValue(ironSword.getMaxDamage() - 2);
        assertTrue(ModdedCookCompatHelper.isToolSafeToUse(ironSword));

        ironSword.setDamageValue(ironSword.getMaxDamage() - 1);
        assertFalse(ModdedCookCompatHelper.isToolSafeToUse(ironSword));

        assertFalse(ModdedCookCompatHelper.isToolSafeToUse(ItemStack.EMPTY));
        assertTrue(ModdedCookCompatHelper.isToolSafeToUse(new ItemStack(Items.STICK)));
    }
}
