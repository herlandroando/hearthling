package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.entity.EarthlingInventory;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PerformanceOptimizationTest {
    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void chunkBlockEntityScannerHandlesNullInputsSafely() {
        assertDoesNotThrow(() -> ChunkBlockEntityScanner.forEachInBox(null, BlockPos.ZERO, BlockPos.ZERO, (p, be) -> {}));
        assertDoesNotThrow(() -> ChunkBlockEntityScanner.forEachInBox(null, 0, 0, 0, 10, 10, 10, null));
    }

    @Test
    void collectAvailableItemPoolDeduplicatesIdenticalStacksAndAggregatesCounts() {
        EarthlingInventory inv = new EarthlingInventory();
        inv.getHandler().setStackInSlot(0, new ItemStack(Items.CARROT, 3));
        inv.getHandler().setStackInSlot(1, new ItemStack(Items.CARROT, 5));
        inv.getHandler().setStackInSlot(2, new ItemStack(Items.POTATO, 2));

        List<ItemStack> pool = inv.collectAvailableItemPool(null, null, 64);
        assertEquals(2, pool.size());

        ItemStack carrots = pool.stream().filter(s -> s.is(Items.CARROT)).findFirst().orElse(ItemStack.EMPTY);
        ItemStack potatoes = pool.stream().filter(s -> s.is(Items.POTATO)).findFirst().orElse(ItemStack.EMPTY);
        assertEquals(8, carrots.getCount());
        assertEquals(2, potatoes.getCount());
    }

    @Test
    void collectAvailableItemPoolRespectsMaxEntriesLimit() {
        EarthlingInventory inv = new EarthlingInventory();
        inv.getHandler().setStackInSlot(0, new ItemStack(Items.CARROT, 1));
        inv.getHandler().setStackInSlot(1, new ItemStack(Items.POTATO, 1));
        inv.getHandler().setStackInSlot(2, new ItemStack(Items.WHEAT, 1));

        List<ItemStack> pool = inv.collectAvailableItemPool(null, null, 2);
        assertEquals(2, pool.size());
    }
}
