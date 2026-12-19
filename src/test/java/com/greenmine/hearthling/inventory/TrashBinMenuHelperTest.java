package com.greenmine.hearthling.inventory;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrashBinMenuHelperTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class DummyTrashMenu extends AbstractContainerMenu {
        final TrashBinMenuHelper helper = new TrashBinMenuHelper();
        final SimpleContainer playerDummy = new SimpleContainer(36);

        DummyTrashMenu() {
            super(null, 1);
            for (int i = 0; i < 36; i++) {
                addSlot(new Slot(playerDummy, i, i * 18, 0));
            }
            Slot trash = addSlot(helper.createTrashSlot(0));
            helper.setTrashSlotIndex(trash.index);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index == helper.getTrashSlotIndex()) {
                return TrashBinMenuHelper.rescueToPlayerInventory(
                        this.slots.get(index),
                        stack -> this.moveItemStackTo(stack, 0, 36, true)
                );
            }
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    @Test
    void undoBufferHoldsOneItemReplacesOldAndEmptiesCleanly() {
        DummyTrashMenu menu = new DummyTrashMenu();
        int trashIdx = menu.helper.getTrashSlotIndex();
        assertEquals(36, trashIdx);

        // 1. Left-click cobblestone into empty trash -> buffered for undo, cursor cleared
        menu.setCarried(new ItemStack(Items.COBBLESTONE, 16));
        assertTrue(menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null));
        assertTrue(menu.getCarried().isEmpty());
        assertTrue(menu.helper.hasBufferedItem());
        assertEquals(Items.COBBLESTONE, menu.helper.getBufferedItem().getItem());
        assertEquals(16, menu.helper.getBufferedItem().getCount());

        // 2. Left-click with empty cursor -> rescues cobblestone back to cursor
        assertTrue(menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null));
        assertFalse(menu.helper.hasBufferedItem());
        assertEquals(Items.COBBLESTONE, menu.getCarried().getItem());
        assertEquals(16, menu.getCarried().getCount());

        // 3. Put cobblestone back in, then drop dirt on top -> cobblestone is voided, dirt is buffered
        assertTrue(menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null));
        menu.setCarried(new ItemStack(Items.DIRT, 5));
        assertTrue(menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null));
        assertTrue(menu.getCarried().isEmpty());
        assertEquals(Items.DIRT, menu.helper.getBufferedItem().getItem());
        assertEquals(5, menu.helper.getBufferedItem().getCount());

        // 4. Right-click with same item adds 1 to buffer; empty trash clears buffer
        menu.setCarried(new ItemStack(Items.DIRT, 3));
        assertTrue(menu.helper.handleClicked(menu, trashIdx, 1, ClickType.PICKUP, null));
        assertEquals(6, menu.helper.getBufferedItem().getCount());
        assertEquals(2, menu.getCarried().getCount());

        menu.helper.emptyTrash();
        assertFalse(menu.helper.hasBufferedItem());
        assertTrue(menu.helper.getBufferedItem().isEmpty());
    }

    @Test
    void quickMoveRescuesBufferedItemToPlayerInventory() {
        DummyTrashMenu menu = new DummyTrashMenu();
        int trashIdx = menu.helper.getTrashSlotIndex();

        menu.setCarried(new ItemStack(Items.GRANITE, 8));
        menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null);
        assertTrue(menu.helper.hasBufferedItem());

        assertTrue(menu.helper.handleClicked(menu, trashIdx, 0, ClickType.QUICK_MOVE, null));
        assertFalse(menu.helper.hasBufferedItem());
        assertEquals(Items.GRANITE, menu.playerDummy.getItem(35).getItem());
        assertEquals(8, menu.playerDummy.getItem(35).getCount());

        // Closing clears any remaining trash
        menu.setCarried(new ItemStack(Items.DIORITE, 4));
        menu.helper.handleClicked(menu, trashIdx, 0, ClickType.PICKUP, null);
        menu.helper.onMenuRemoved();
        assertFalse(menu.helper.hasBufferedItem());
    }
}
