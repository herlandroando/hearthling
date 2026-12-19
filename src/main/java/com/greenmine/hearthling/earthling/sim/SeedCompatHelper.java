package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.settlement.FarmCropFilter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.common.SpecialPlantable;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.TriState;

import java.util.Collections;

/**
 * Dynamic, mod-compatible seed, crop, and soil detection utilities supporting
 * vanilla crops, NeoForge tags (#c:seeds, #c:villager_farmlands), SpecialPlantable,
 * and generic modded age-property crops.
 */
public final class SeedCompatHelper {
    private SeedCompatHelper() {}

    public static boolean isCandidateSeedStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() instanceof SpecialPlantable) return true;
        if (stack.is(Tags.Items.SEEDS) || stack.is(ItemTags.VILLAGER_PLANTABLE_SEEDS)) return true;
        if (stack.getItem() instanceof BlockItem bi) {
            return isPlantableCropBlock(bi.getBlock());
        }
        return false;
    }

    public static boolean matchesSeedFilter(ItemStack stack, FarmCropFilter filter) {
        if (stack == null || stack.isEmpty()) return false;
        if (filter == null || filter.isAny()) {
            return isCandidateSeedStack(stack);
        }
        ResourceLocation rl = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (rl == null || !filter.matchesSeedItemId(rl.toString())) {
            return false;
        }
        // When explicitly selected in a non-ANY filter, allow BlockItem, SpecialPlantable, or tagged seeds
        return stack.getItem() instanceof BlockItem
                || stack.getItem() instanceof SpecialPlantable
                || stack.is(Tags.Items.SEEDS)
                || stack.is(ItemTags.VILLAGER_PLANTABLE_SEEDS);
    }

    public static boolean isPlantableCropBlock(Block block) {
        if (block == null) return false;
        if (block instanceof SaplingBlock
                || block instanceof BambooStalkBlock
                || block instanceof CactusBlock
                || block instanceof FireBlock) {
            return false;
        }
        if (block instanceof CropBlock
                || block instanceof StemBlock
                || block instanceof NetherWartBlock
                || block instanceof SugarCaneBlock
                || block instanceof SweetBerryBushBlock
                || block instanceof CocoaBlock) {
            return true;
        }
        BlockState def = block.defaultBlockState();
        if (def.is(BlockTags.CROPS)) return true;
        return (block instanceof BushBlock || block instanceof BonemealableBlock) && findAgeProperty(def) != null;
    }

    public static boolean isFarmlandSoil(BlockState soilState) {
        if (soilState == null) return false;
        return soilState.getBlock() instanceof FarmBlock || soilState.is(Tags.Blocks.VILLAGER_FARMLANDS);
    }

    public static boolean canPlantSeedOnSoil(
            ServerLevel level,
            BlockPos soilPos,
            BlockState soilState,
            ItemStack seedStack,
            boolean allowNonFarmland
    ) {
        if (level == null || soilPos == null || soilState == null || seedStack == null || seedStack.isEmpty()) {
            return false;
        }
        BlockPos above = soilPos.above();
        if (!level.getBlockState(above).isAir()) return false;
        boolean farmland = isFarmlandSoil(soilState);
        if (!farmland && !allowNonFarmland) return false;

        if (seedStack.getItem() instanceof SpecialPlantable sp) {
            return sp.canPlacePlantAtPosition(seedStack, level, above, Direction.UP);
        }
        if (seedStack.getItem() instanceof BlockItem bi) {
            Block cropBlock = bi.getBlock();
            if (!isPlantableCropBlock(cropBlock) && !farmland) {
                return false;
            }
            BlockState plantState = cropBlock.defaultBlockState();
            TriState sustain = soilState.canSustainPlant(level, soilPos, Direction.UP, plantState);
            if (sustain == TriState.FALSE) return false;
            return plantState.canSurvive(level, above);
        }
        // Fallback for custom non-BlockItem, non-SpecialPlantable seeds (only on farmland)
        return farmland;
    }

    public static IntegerProperty findAgeProperty(BlockState state) {
        if (state == null) return null;
        for (Property<?> prop : state.getProperties()) {
            if (prop instanceof IntegerProperty intProp && "age".equals(prop.getName())) {
                return intProp;
            }
        }
        return null;
    }

    public static int getMaxAge(IntegerProperty ageProp) {
        return Collections.max(ageProp.getPossibleValues());
    }

    public static int getMinAge(IntegerProperty ageProp) {
        return Collections.min(ageProp.getPossibleValues());
    }

    public static boolean isGenericModCrop(Block block, BlockState state) {
        if (block == null || state == null) return false;
        if (block instanceof CropBlock
                || block instanceof NetherWartBlock
                || block instanceof CocoaBlock
                || block instanceof StemBlock
                || block instanceof AttachedStemBlock
                || block instanceof SweetBerryBushBlock
                || block instanceof SaplingBlock
                || block instanceof BambooStalkBlock
                || block instanceof SugarCaneBlock
                || block instanceof CactusBlock
                || block instanceof FireBlock) {
            return false;
        }
        if (findAgeProperty(state) == null) return false;
        return state.is(BlockTags.CROPS) || block instanceof BushBlock || block instanceof BonemealableBlock;
    }
}
