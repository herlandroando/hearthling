package com.greenmine.hearthling.inventory;

import com.greenmine.hearthling.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * ChestMenu variant for opening an Earthling's Linked Chest via the Totem or Earthling GUI,
 * allowing remote access as long as the chest block entity remains loaded and valid,
 * with a 1-slot undoable Trash Bin sidebar.
 */
public final class LinkedChestMenu extends ChestMenu {
    public static final int BTN_EMPTY_TRASH = 0;

    private final BlockPos chestPos;
    private final Level chestLevel;
    private final TrashBinMenuHelper trashHelper = new TrashBinMenuHelper();

    public LinkedChestMenu(MenuType<?> menuType, int containerId, Inventory playerInv, Container container, int rows,
                           Level chestLevel, BlockPos chestPos) {
        super(menuType, containerId, playerInv, container, rows);
        this.chestLevel = chestLevel;
        this.chestPos = chestPos;
        Slot trashSlot = this.addSlot(trashHelper.createTrashSlot(getPlayerInvY()));
        trashHelper.setTrashSlotIndex(trashSlot.index);
    }

    public int getPlayerInvY() {
        return 31 + getRowCount() * 18;
    }

    public TrashBinMenuHelper getTrashHelper() {
        return trashHelper;
    }

    public static LinkedChestMenu createClient(int containerId, Inventory playerInv, net.minecraft.network.FriendlyByteBuf buf) {
        int rows = buf.readVarInt();
        BlockPos pos = buf.readBlockPos();
        MenuType<?> type = rows == 6 ? ModMenus.LINKED_CHEST_6.get() : ModMenus.LINKED_CHEST_3.get();
        return new LinkedChestMenu(type, containerId, playerInv, new net.minecraft.world.SimpleContainer(rows * 9), rows,
                playerInv.player.level(), pos);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (trashHelper.handleClicked(this, slotId, button, clickType, player)) {
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BTN_EMPTY_TRASH) {
            trashHelper.emptyTrash();
            broadcastChanges();
            return true;
        }
        return super.clickMenuButton(player, id);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        int chestSlots = getRowCount() * 9;
        int playerInvEnd = chestSlots + 36;
        if (index == trashHelper.getTrashSlotIndex()) {
            return TrashBinMenuHelper.rescueToPlayerInventory(
                    this.slots.get(index),
                    stack -> this.moveItemStackTo(stack, chestSlots, playerInvEnd, true)
            );
        }

        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index < chestSlots) {
            if (!this.moveItemStackTo(stack, chestSlots, playerInvEnd, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, chestSlots, false)) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public void removed(Player player) {
        trashHelper.onMenuRemoved();
        super.removed(player);
    }

    @Override
    public boolean stillValid(Player player) {
        if (chestLevel == null || chestPos == null) return false;
        if (chestLevel.isClientSide) return true;
        if (!chestLevel.isLoaded(chestPos)) return false;
        BlockEntity be = chestLevel.getBlockEntity(chestPos);
        return be != null && !be.isRemoved();
    }
}
