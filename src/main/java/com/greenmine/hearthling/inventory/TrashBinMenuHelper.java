package com.greenmine.hearthling.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Shared 1-slot undoable Trash Bin controller for LinkedChestMenu and RemoteStorageMenu.
 * Holds the most recently trashed stack so misclicks can be rescued until replaced,
 * explicitly emptied, or discarded when the screen closes.
 */
public final class TrashBinMenuHelper {
    public static final int TRASH_SLOT_X = 182;

    private final SimpleContainer trashContainer = new SimpleContainer(1);
    private int trashSlotIndex = -1;

    public Slot createTrashSlot(int y) {
        return new TrashSlot(trashContainer, 0, TRASH_SLOT_X, y);
    }

    public void setTrashSlotIndex(int index) {
        this.trashSlotIndex = index;
    }

    public int getTrashSlotIndex() {
        return trashSlotIndex;
    }

    public ItemStack getBufferedItem() {
        return trashContainer.getItem(0);
    }

    public boolean hasBufferedItem() {
        return !trashContainer.getItem(0).isEmpty();
    }

    public void emptyTrash() {
        trashContainer.setItem(0, ItemStack.EMPTY);
        trashContainer.setChanged();
    }

    public void onMenuRemoved() {
        emptyTrash();
    }

    /**
     * Intercepts clicks targeting the Trash Slot so dropping an item replaces & voids
     * any previous buffered item, while clicking with an empty cursor rescues it.
     *
     * @return true if this click targeted the Trash Slot and was fully handled.
     */
    public boolean handleClicked(AbstractContainerMenu menu, int slotId, int button, ClickType clickType, Player player) {
        if (trashSlotIndex < 0 || slotId != trashSlotIndex) {
            return false;
        }
        Slot trashSlot = menu.getSlot(trashSlotIndex);
        ItemStack buffered = trashSlot.getItem();

        switch (clickType) {
            case PICKUP -> {
                ItemStack carried = menu.getCarried();
                if (carried.isEmpty()) {
                    if (!buffered.isEmpty()) {
                        if (button == 0) {
                            menu.setCarried(buffered.copy());
                            trashSlot.set(ItemStack.EMPTY);
                        } else if (button == 1) {
                            int take = (buffered.getCount() + 1) / 2;
                            ItemStack split = buffered.split(take);
                            menu.setCarried(split);
                            trashSlot.set(buffered.isEmpty() ? ItemStack.EMPTY : buffered);
                        }
                        trashSlot.setChanged();
                        menu.broadcastChanges();
                    }
                    return true;
                }

                if (button == 0) {
                    // Replace previous buffered item (voiding it) with full carried stack
                    trashSlot.set(carried.copy());
                    menu.setCarried(ItemStack.EMPTY);
                    trashSlot.setChanged();
                    menu.broadcastChanges();
                    return true;
                }
                if (button == 1) {
                    if (!buffered.isEmpty() && ItemStack.isSameItemSameComponents(buffered, carried)
                            && buffered.getCount() < buffered.getMaxStackSize()) {
                        buffered.grow(1);
                        carried.shrink(1);
                        trashSlot.set(buffered);
                    } else {
                        ItemStack single = carried.split(1);
                        trashSlot.set(single);
                    }
                    if (carried.isEmpty()) {
                        menu.setCarried(ItemStack.EMPTY);
                    }
                    trashSlot.setChanged();
                    menu.broadcastChanges();
                    return true;
                }
                return true;
            }
            case QUICK_MOVE -> {
                menu.quickMoveStack(player, slotId);
                menu.broadcastChanges();
                return true;
            }
            case THROW -> {
                emptyTrash();
                menu.broadcastChanges();
                return true;
            }
            case SWAP -> {
                if (button >= 0 && button < 9) {
                    Inventory inv = player.getInventory();
                    ItemStack hotbar = inv.getItem(button);
                    if (hotbar.isEmpty() && !buffered.isEmpty()) {
                        inv.setItem(button, buffered.copy());
                        emptyTrash();
                    } else if (!hotbar.isEmpty()) {
                        trashSlot.set(hotbar.copy());
                        inv.setItem(button, ItemStack.EMPTY);
                        trashSlot.setChanged();
                    }
                    menu.broadcastChanges();
                }
                return true;
            }
            default -> {
                // Prevent QUICK_CRAFT / PICKUP_ALL from swapping old trashed items back out
                return true;
            }
        }
    }

    /**
     * Rescues the buffered trash item back into the player's inventory range [playerInvStart, playerInvEnd).
     */
    public static ItemStack rescueToPlayerInventory(Slot trashSlot, ItemStackMove moveFn) {
        if (trashSlot == null || !trashSlot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = trashSlot.getItem();
        ItemStack copy = stack.copy();
        if (!moveFn.move(stack)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            trashSlot.set(ItemStack.EMPTY);
        } else {
            trashSlot.setChanged();
        }
        return copy;
    }

    @FunctionalInterface
    public interface ItemStackMove {
        boolean move(ItemStack stack);
    }

    private static final class TrashSlot extends Slot {
        TrashSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !stack.isEmpty();
        }

        @Override
        public boolean mayPickup(Player player) {
            return true;
        }
    }
}
