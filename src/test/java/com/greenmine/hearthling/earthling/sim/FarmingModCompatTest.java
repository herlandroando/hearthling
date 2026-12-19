package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.FarmCropFilter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FarmingModCompatTest {

    @Test
    void detectsAgePropertiesAndGenericCropCompatibility() {
        // Pitcher Crop extends DoublePlantBlock (BushBlock) + BonemealableBlock with AGE_4 (non-CropBlock)
        BlockState youngPitcher = Blocks.PITCHER_CROP.defaultBlockState();
        IntegerProperty pitcherAge = SeedCompatHelper.findAgeProperty(youngPitcher);
        assertNotNull(pitcherAge);
        assertEquals(0, SeedCompatHelper.getMinAge(pitcherAge));
        assertEquals(4, SeedCompatHelper.getMaxAge(pitcherAge));
        assertTrue(SeedCompatHelper.isGenericModCrop(Blocks.PITCHER_CROP, youngPitcher.setValue(pitcherAge, 4)));
        assertTrue(SeedCompatHelper.isPlantableCropBlock(Blocks.PITCHER_CROP));

        // Saplings, bamboo, cactus are excluded from crop detection
        assertFalse(SeedCompatHelper.isPlantableCropBlock(Blocks.OAK_SAPLING));
        assertFalse(SeedCompatHelper.isGenericModCrop(Blocks.OAK_SAPLING, Blocks.OAK_SAPLING.defaultBlockState()));
        assertFalse(SeedCompatHelper.isPlantableCropBlock(Blocks.BAMBOO));

        // Seed stack and farmland detection
        assertTrue(SeedCompatHelper.isCandidateSeedStack(new ItemStack(Items.WHEAT_SEEDS)));
        assertTrue(SeedCompatHelper.isCandidateSeedStack(new ItemStack(Items.NETHER_WART)));
        assertTrue(SeedCompatHelper.isCandidateSeedStack(new ItemStack(Items.SWEET_BERRIES)));
        assertTrue(SeedCompatHelper.isCandidateSeedStack(new ItemStack(Items.PITCHER_POD)));
        assertFalse(SeedCompatHelper.isCandidateSeedStack(new ItemStack(Items.OAK_SAPLING)));
        assertTrue(SeedCompatHelper.isFarmlandSoil(Blocks.FARMLAND.defaultBlockState()));
        assertFalse(SeedCompatHelper.isFarmlandSoil(Blocks.DIRT.defaultBlockState()));
    }

    @Test
    void dynamicFarmCropFilterToggleAndDisplayNameWorkForModdedIds() {
        FarmCropFilter filter = FarmCropFilter.ANY;
        assertTrue(filter.isAny());
        assertEquals("Any Seed", filter.getDisplayName());

        filter = filter.withToggledSeedId("farmersdelight:tomato_seeds");
        assertFalse(filter.isAny());
        assertTrue(filter.matchesSeedItemId("farmersdelight:tomato_seeds"));
        assertFalse(filter.matchesSeedItemId("minecraft:wheat_seeds"));

        filter = filter.withToggledSeedId("croptopia:rice_seed");
        assertTrue(filter.matchesSeedItemId("croptopia:rice_seed"));
        assertTrue(filter.getDisplayName().contains("+1"));

        // Toggling off removes back to ANY
        filter = filter.withToggledSeedId("farmersdelight:tomato_seeds")
                .withToggledSeedId("croptopia:rice_seed");
        assertTrue(filter.isAny());
    }
}
