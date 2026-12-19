package com.greenmine.hearthling.item;

import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MobCaptureOrbItemTest {
    private static Item testOrbItem;

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        testOrbItem = ModItems.MOB_CAPTURE_ORB.get();
    }

    @Test
    void emptyOrbStacksTo16AndFilledOrbLocksMaxStackSizeTo1() {
        ItemStack emptyOrb = new ItemStack(testOrbItem, 1);
        ItemStack otherEmptyOrb = new ItemStack(testOrbItem, 1);
        assertEquals(16, emptyOrb.getMaxStackSize());
        assertFalse(MobCaptureOrbItem.hasCapturedMob(emptyOrb));

        CompoundTag entityTag = new CompoundTag();
        entityTag.putFloat("Health", 10.0f);
        assertTrue(MobCaptureOrbItem.writeCapturedData(emptyOrb, entityTag, "minecraft:cow", "Cow", 10.0f, 10.0f));

        assertTrue(MobCaptureOrbItem.hasCapturedMob(emptyOrb));
        assertEquals(1, emptyOrb.getMaxStackSize());
        assertFalse(ItemStack.isSameItemSameComponents(emptyOrb, otherEmptyOrb));

        MobCaptureOrbItem.clearCapturedData(emptyOrb);
        assertFalse(MobCaptureOrbItem.hasCapturedMob(emptyOrb));
        assertEquals(16, emptyOrb.getMaxStackSize());
        assertTrue(ItemStack.isSameItemSameComponents(emptyOrb, otherEmptyOrb));
    }

    @Test
    void writeCapturedDataRejectsMultiItemStacks() {
        ItemStack stackedEmptyOrbs = new ItemStack(testOrbItem, 4);
        CompoundTag entityTag = new CompoundTag();
        entityTag.putFloat("Health", 10.0f);

        assertFalse(MobCaptureOrbItem.writeCapturedData(stackedEmptyOrbs, entityTag, "minecraft:cow", "Cow", 10.0f, 10.0f));
        assertFalse(MobCaptureOrbItem.hasCapturedMob(stackedEmptyOrbs));
        assertEquals(16, stackedEmptyOrbs.getMaxStackSize());
        assertEquals(4, stackedEmptyOrbs.getCount());
    }

    @Test
    void resolveCaptureHandTransitionSplitsSurvivalStackAndPreservesCreativeHand() {
        CompoundTag entityTag = new CompoundTag();
        entityTag.putFloat("Health", 10.0f);

        // Survival with single orb in hand -> hand becomes filled orb, no extra item
        ItemStack singleHand = new ItemStack(testOrbItem, 1);
        ItemStack singleFilled = singleHand.copyWithCount(1);
        assertTrue(MobCaptureOrbItem.writeCapturedData(singleFilled, entityTag, "minecraft:pig", "Pig", 10.0f, 10.0f));

        MobCaptureOrbItem.CaptureHandOutcome singleOutcome =
                MobCaptureOrbItem.resolveCaptureHandTransition(singleHand, singleFilled, false);
        assertTrue(MobCaptureOrbItem.hasCapturedMob(singleOutcome.newHandStack()));
        assertEquals(1, singleOutcome.newHandStack().getCount());
        assertTrue(singleOutcome.extraInventoryOrb().isEmpty());

        // Survival with stacked empty orbs (e.g., 16) -> 15 empty remain in hand, 1 filled goes to inventory
        ItemStack stackedHand = new ItemStack(testOrbItem, 16);
        ItemStack stackedFilled = stackedHand.copyWithCount(1);
        assertTrue(MobCaptureOrbItem.writeCapturedData(stackedFilled, entityTag, "minecraft:sheep", "Sheep", 8.0f, 8.0f));

        MobCaptureOrbItem.CaptureHandOutcome stackedOutcome =
                MobCaptureOrbItem.resolveCaptureHandTransition(stackedHand, stackedFilled, false);
        assertFalse(MobCaptureOrbItem.hasCapturedMob(stackedOutcome.newHandStack()));
        assertEquals(15, stackedOutcome.newHandStack().getCount());
        assertEquals(16, stackedOutcome.newHandStack().getMaxStackSize());
        assertTrue(MobCaptureOrbItem.hasCapturedMob(stackedOutcome.extraInventoryOrb()));
        assertEquals(1, stackedOutcome.extraInventoryOrb().getCount());
        assertEquals(1, stackedOutcome.extraInventoryOrb().getMaxStackSize());

        // Creative -> empty hand stack stays untouched, 1 filled goes to inventory
        ItemStack creativeHand = new ItemStack(testOrbItem, 1);
        ItemStack creativeFilled = creativeHand.copyWithCount(1);
        assertTrue(MobCaptureOrbItem.writeCapturedData(creativeFilled, entityTag, "minecraft:cow", "Cow", 10.0f, 10.0f));

        MobCaptureOrbItem.CaptureHandOutcome creativeOutcome =
                MobCaptureOrbItem.resolveCaptureHandTransition(creativeHand, creativeFilled, true);
        assertSame(creativeHand, creativeOutcome.newHandStack());
        assertFalse(MobCaptureOrbItem.hasCapturedMob(creativeOutcome.newHandStack()));
        assertEquals(1, creativeOutcome.newHandStack().getCount());
        assertTrue(MobCaptureOrbItem.hasCapturedMob(creativeOutcome.extraInventoryOrb()));
        assertEquals(1, creativeOutcome.extraInventoryOrb().getCount());
    }
}
