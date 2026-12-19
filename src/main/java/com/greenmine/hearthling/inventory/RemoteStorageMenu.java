package com.greenmine.hearthling.inventory;

import com.greenmine.hearthling.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Paged container menu backed by NeoForge {@link IItemHandler}, supporting modded chests/barrels
 * (e.g. Sophisticated Storage) with any slot count (>54 via pages) and oversized stacks.
 */
public final class RemoteStorageMenu extends AbstractContainerMenu {
    public static final int PAGE_SIZE = 54;
    public static final int DATA_PAGE = 0;
    public static final int DATA_TOTAL_PAGES = 1;
    public static final int DATA_TOTAL_SLOTS = 2;
    public static final int DATA_HEADER = 3;

    public static final int BTN_PREV_PAGE = 0;
    public static final int BTN_NEXT_PAGE = 1;
    public static final int BTN_EMPTY_TRASH = 2;

    private final Level chestLevel;
    private final BlockPos chestPos;
    private final IItemHandler serverHandler;
    private final int visibleSlots;
    private final int rows;
    private final int totalSlots;
    private final ContainerData data;
    private final TrashBinMenuHelper trashHelper = new TrashBinMenuHelper();
    private int page = 0;

    public static RemoteStorageMenu createClient(int id, Inventory playerInv, FriendlyByteBuf buf) {
        int visibleSlots = buf.readVarInt();
        int totalSlots = buf.readVarInt();
        BlockPos pos = buf.readBlockPos();
        return new RemoteStorageMenu(id, playerInv, playerInv.player.level(), pos, null, visibleSlots, totalSlots);
    }

    public static RemoteStorageMenu createServer(int id, Inventory playerInv, Level chestLevel, BlockPos chestPos, IItemHandler handler) {
        int total = Math.max(1, handler.getSlots());
        int visible = Math.min(PAGE_SIZE, Math.max(9, ((total + 8) / 9) * 9));
        return new RemoteStorageMenu(id, playerInv, chestLevel, chestPos, handler, visible, total);
    }

    private RemoteStorageMenu(int id, Inventory playerInv, Level chestLevel, BlockPos chestPos,
                              IItemHandler serverHandler, int visibleSlots, int totalSlots) {
        super(ModMenus.REMOTE_STORAGE_MENU.get(), id);
        this.chestLevel = chestLevel;
        this.chestPos = chestPos;
        this.serverHandler = serverHandler;
        this.visibleSlots = visibleSlots;
        this.rows = Math.max(1, visibleSlots / 9);
        this.totalSlots = Math.max(1, totalSlots);

        if (serverHandler != null) {
            this.data = new ServerContainerData();
        } else {
            this.data = new SimpleContainerData(DATA_HEADER + visibleSlots);
        }

        Container clientScratch = new SimpleContainer(visibleSlots);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 9; c++) {
                int idx = r * 9 + c;
                int sx = 8 + c * 18;
                int sy = 22 + r * 18;
                if (serverHandler != null) {
                    addSlot(new HandlerSlot(clientScratch, idx, sx, sy));
                } else {
                    addSlot(new ClientSlot(clientScratch, idx, sx, sy));
                }
            }
        }

        int invY = getPlayerInvY();
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(playerInv, c + r * 9 + 9, 8 + c * 18, invY + r * 18));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(playerInv, c, 8 + c * 18, invY + 58));
        }

        Slot trashSlot = addSlot(trashHelper.createTrashSlot(invY));
        trashHelper.setTrashSlotIndex(trashSlot.index);

        addDataSlots(this.data);
    }

    public int getRows() { return rows; }
    public int getVisibleSlots() { return visibleSlots; }
    public int getPlayerInvY() { return 22 + rows * 18 + 14; }
    public int getPage() { return serverHandler != null ? page : data.get(DATA_PAGE); }
    public int getTotalPages() { return Math.max(1, serverHandler != null ? (totalSlots + PAGE_SIZE - 1) / PAGE_SIZE : data.get(DATA_TOTAL_PAGES)); }
    public int getTotalSlots() { return serverHandler != null ? totalSlots : data.get(DATA_TOTAL_SLOTS); }
    public TrashBinMenuHelper getTrashHelper() { return trashHelper; }

    public int getRealSlotCount(int visibleIdx) {
        if (visibleIdx < 0 || visibleIdx >= visibleSlots) return 0;
        if (serverHandler != null) {
            int realIdx = page * PAGE_SIZE + visibleIdx;
            return realIdx < serverHandler.getSlots() ? serverHandler.getStackInSlot(realIdx).getCount() : 0;
        }
        return data.get(DATA_HEADER + visibleIdx);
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
        if (serverHandler == null) return false;
        int totalPages = getTotalPages();
        if (id == BTN_PREV_PAGE && page > 0) {
            page--;
            broadcastChanges();
            return true;
        }
        if (id == BTN_NEXT_PAGE && page + 1 < totalPages) {
            page++;
            broadcastChanges();
            return true;
        }
        return false;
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

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        int playerInvEnd = visibleSlots + 36;
        if (index == trashHelper.getTrashSlotIndex()) {
            return TrashBinMenuHelper.rescueToPlayerInventory(
                    this.slots.get(index),
                    stack -> this.moveItemStackTo(stack, visibleSlots, playerInvEnd, true)
            );
        }

        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        if (serverHandler == null) {
            return ItemStack.EMPTY;
        }

        if (index < visibleSlots) {
            // Chest -> Player Inventory (extract at most 1 normal stack safely)
            int realIdx = page * PAGE_SIZE + index;
            if (realIdx >= serverHandler.getSlots()) return ItemStack.EMPTY;
            ItemStack inChest = serverHandler.getStackInSlot(realIdx);
            if (inChest.isEmpty()) return ItemStack.EMPTY;

            int takeCap = Math.min(inChest.getCount(), inChest.getMaxStackSize());
            ItemStack extractedSim = serverHandler.extractItem(realIdx, takeCap, true);
            if (extractedSim.isEmpty()) return ItemStack.EMPTY;

            ItemStack moving = extractedSim.copy();
            int beforeCount = moving.getCount();
            if (!this.moveItemStackTo(moving, visibleSlots, playerInvEnd, true)) {
                return ItemStack.EMPTY;
            }
            int moved = beforeCount - moving.getCount();
            if (moved > 0) {
                serverHandler.extractItem(realIdx, moved, false);
                slot.setChanged();
                broadcastChanges();
                return extractedSim.copyWithCount(moved);
            }
            return ItemStack.EMPTY;
        } else {
            // Player Inventory -> Modded Handler (inserts across all pages/slots)
            ItemStack playerStack = slot.getItem();
            ItemStack copy = playerStack.copy();
            ItemStack remaining = ItemHandlerHelper.insertItemStacked(serverHandler, playerStack.copy(), false);
            if (remaining.getCount() == copy.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.set(remaining);
            slot.setChanged();
            broadcastChanges();
            return copy;
        }
    }

    private final class ServerContainerData implements ContainerData {
        @Override
        public int get(int index) {
            if (index == DATA_PAGE) return page;
            if (index == DATA_TOTAL_PAGES) return getTotalPages();
            if (index == DATA_TOTAL_SLOTS) return totalSlots;
            int slotIdx = index - DATA_HEADER;
            if (slotIdx >= 0 && slotIdx < visibleSlots) {
                int realIdx = page * PAGE_SIZE + slotIdx;
                if (realIdx < serverHandler.getSlots()) {
                    return Math.min(Short.MAX_VALUE, serverHandler.getStackInSlot(realIdx).getCount());
                }
            }
            return 0;
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return DATA_HEADER + visibleSlots;
        }
    }

    private final class ClientSlot extends Slot {
        private final int visibleIdx;

        ClientSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
            this.visibleIdx = index;
        }

        @Override
        public boolean isActive() {
            return getPage() * PAGE_SIZE + visibleIdx < getTotalSlots();
        }
    }

    private final class HandlerSlot extends Slot {
        private final int visibleIdx;

        HandlerSlot(Container dummy, int index, int x, int y) {
            super(dummy, index, x, y);
            this.visibleIdx = index;
        }

        private int realIndex() {
            return page * PAGE_SIZE + visibleIdx;
        }

        @Override
        public boolean isActive() {
            return realIndex() < serverHandler.getSlots();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            int real = realIndex();
            if (real >= serverHandler.getSlots() || stack.isEmpty()) return false;
            ItemStack existing = serverHandler.getStackInSlot(real);
            // Prevent vanilla slot swap from clobbering oversized stacks
            if (!existing.isEmpty() && existing.getCount() > existing.getMaxStackSize()
                    && !ItemStack.isSameItemSameComponents(existing, stack)) {
                return false;
            }
            return serverHandler.isItemValid(real, stack);
        }

        @Override
        public ItemStack getItem() {
            int real = realIndex();
            if (real >= serverHandler.getSlots()) return ItemStack.EMPTY;
            ItemStack stack = serverHandler.getStackInSlot(real);
            if (stack.isEmpty()) return ItemStack.EMPTY;
            int cap = Math.min(stack.getMaxStackSize(), 64);
            return stack.getCount() > cap ? stack.copyWithCount(cap) : stack;
        }

        @Override
        public void set(ItemStack stack) {
            int real = realIndex();
            if (real >= serverHandler.getSlots()) return;
            ItemStack current = serverHandler.getStackInSlot(real);
            if (!current.isEmpty() && current.getCount() > Math.min(current.getMaxStackSize(), 64)) {
                return;
            }
            if (serverHandler instanceof IItemHandlerModifiable mod) {
                mod.setStackInSlot(real, stack);
            } else {
                if (!current.isEmpty()) {
                    serverHandler.extractItem(real, current.getCount(), false);
                }
                if (!stack.isEmpty()) {
                    serverHandler.insertItem(real, stack.copy(), false);
                }
            }
            setChanged();
        }

        @Override
        public int getMaxStackSize() {
            int real = realIndex();
            return real < serverHandler.getSlots() ? Math.min(64, serverHandler.getSlotLimit(real)) : 0;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            int real = realIndex();
            if (real >= serverHandler.getSlots()) return 0;
            return Math.min(stack.getMaxStackSize(), Math.min(64, serverHandler.getSlotLimit(real)));
        }

        @Override
        public boolean mayPickup(Player player) {
            int real = realIndex();
            if (real >= serverHandler.getSlots()) return false;
            return !serverHandler.extractItem(real, 1, true).isEmpty();
        }

        @Override
        public ItemStack remove(int amount) {
            int real = realIndex();
            if (real >= serverHandler.getSlots()) return ItemStack.EMPTY;
            ItemStack out = serverHandler.extractItem(real, amount, false);
            if (!out.isEmpty()) {
                setChanged();
            }
            return out;
        }

        @Override
        public ItemStack safeInsert(ItemStack incoming, int amount) {
            int real = realIndex();
            if (real >= serverHandler.getSlots() || incoming.isEmpty() || !mayPlace(incoming)) {
                return incoming;
            }
            int move = Math.min(incoming.getCount(), amount);
            ItemStack leftover = serverHandler.insertItem(real, incoming.copyWithCount(move), false);
            int inserted = move - leftover.getCount();
            if (inserted > 0) {
                incoming.shrink(inserted);
                setChanged();
            }
            return incoming;
        }

        @Override
        public void setChanged() {
            if (chestLevel != null && chestPos != null) {
                BlockEntity be = chestLevel.getBlockEntity(chestPos);
                if (be != null) be.setChanged();
            }
        }
    }
}
