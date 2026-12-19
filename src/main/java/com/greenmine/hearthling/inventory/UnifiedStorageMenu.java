package com.greenmine.hearthling.inventory;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.registry.ModMenus;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Unified multi-container storage menu for Inventory Shelf and linked Earthling Storage.
 * Supports paging, category tab filtering, Auto-Sort, modded IItemHandler containers,
 * and a built-in Trash slot.
 */
public final class UnifiedStorageMenu extends AbstractContainerMenu {
    public static final int PAGE_SIZE = 54;
    public static final int DATA_PAGE = 0;
    public static final int DATA_TOTAL_PAGES = 1;
    public static final int DATA_TOTAL_SLOTS = 2;
    public static final int DATA_CONTAINER_COUNT = 3;
    public static final int DATA_CATEGORY_IDX = 4; // 0 = ALL, 1..8 = StorageCategory.ordinal()+1
    public static final int DATA_HEADER = 5;

    public static final int BTN_PREV_PAGE = 0;
    public static final int BTN_NEXT_PAGE = 1;
    public static final int BTN_EMPTY_TRASH = 2;
    public static final int BTN_AUTO_SORT = 3;
    public static final int BTN_CAT_BASE = 10; // 10 = ALL, 11..18 = StorageCategory

    private final BlockPos stationPos;
    private final UUID areaId;
    private final String stationName;
    private final ServerLevel serverLevel;
    private final WorkArea serverArea;
    private final AggregatedItemHandler aggregated;
    private final ContainerData data;
    private final TrashBinMenuHelper trashHelper = new TrashBinMenuHelper();

    private int page = 0;
    private int categoryFilterIdx = 0; // 0 = ALL
    private List<Integer> filteredSlotIndices = new ArrayList<>();

    public static boolean openForStation(ServerPlayer sp, ServerLevel level, WorkArea area, BlockPos stationPos) {
        if (sp == null || level == null || area == null) return false;
        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        AggregatedItemHandler agg = AggregatedItemHandler.discoverForStorageArea(level, settlement, area);
        if (agg.getSlots() <= 0) {
            return false;
        }
        String title = area.getName() + " (" + agg.getContainerCount() + " Chests)";
        sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new UnifiedStorageMenu(id, inv, stationPos, area.getId(), area.getName(), level, area, agg),
                        Component.literal(title)
                ),
                buf -> {
                    buf.writeBlockPos(stationPos != null ? stationPos : BlockPos.ZERO);
                    buf.writeUUID(area.getId());
                    buf.writeUtf(area.getName(), 64);
                    buf.writeVarInt(agg.getSlots());
                    buf.writeVarInt(agg.getContainerCount());
                }
        );
        return true;
    }

    public static UnifiedStorageMenu createClient(int id, Inventory playerInv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        UUID areaId = buf.readUUID();
        String name = buf.readUtf(64);
        int totalSlots = buf.readVarInt();
        int containerCount = buf.readVarInt();
        UnifiedStorageMenu menu = new UnifiedStorageMenu(id, playerInv, pos, areaId, name, null, null, null);
        menu.data.set(DATA_TOTAL_SLOTS, totalSlots);
        menu.data.set(DATA_CONTAINER_COUNT, containerCount);
        return menu;
    }

    private UnifiedStorageMenu(
            int id,
            Inventory playerInv,
            BlockPos stationPos,
            UUID areaId,
            String stationName,
            ServerLevel serverLevel,
            WorkArea serverArea,
            AggregatedItemHandler aggregated
    ) {
        super(ModMenus.UNIFIED_STORAGE_MENU.get(), id);
        this.stationPos = stationPos != null ? stationPos.immutable() : BlockPos.ZERO;
        this.areaId = areaId;
        this.stationName = stationName != null ? stationName : "Inventory Shelf";
        this.serverLevel = serverLevel;
        this.serverArea = serverArea;
        this.aggregated = aggregated;

        if (aggregated != null) {
            rebuildFilteredIndices();
            this.data = new ServerData();
        } else {
            this.data = new SimpleContainerData(DATA_HEADER + PAGE_SIZE);
        }

        Container scratch = new SimpleContainer(PAGE_SIZE);
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 9; c++) {
                int idx = r * 9 + c;
                int sx = 8 + c * 18;
                int sy = 34 + r * 18;
                if (aggregated != null) {
                    addSlot(new AggregatedSlot(scratch, idx, sx, sy));
                } else {
                    addSlot(new ClientSlot(scratch, idx, sx, sy));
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

    public BlockPos getStationPos() { return stationPos; }
    public UUID getAreaId() { return areaId; }
    public String getStationName() { return stationName; }
    public int getPlayerInvY() { return 34 + 6 * 18 + 14; }
    public int getPage() { return aggregated != null ? page : data.get(DATA_PAGE); }
    public int getTotalPages() { return Math.max(1, aggregated != null ? (Math.max(1, filteredSlotIndices.size()) + PAGE_SIZE - 1) / PAGE_SIZE : data.get(DATA_TOTAL_PAGES)); }
    public int getTotalSlots() { return aggregated != null ? aggregated.getSlots() : data.get(DATA_TOTAL_SLOTS); }
    public int getContainerCount() { return aggregated != null ? aggregated.getContainerCount() : data.get(DATA_CONTAINER_COUNT); }
    public int getCategoryFilterIdx() { return aggregated != null ? categoryFilterIdx : data.get(DATA_CATEGORY_IDX); }
    public TrashBinMenuHelper getTrashHelper() { return trashHelper; }

    private void rebuildFilteredIndices() {
        filteredSlotIndices = new ArrayList<>();
        if (aggregated == null) return;
        int total = aggregated.getSlots();
        if (categoryFilterIdx == 0) {
            for (int i = 0; i < total; i++) {
                filteredSlotIndices.add(i);
            }
        } else {
            StoragePlanner.StorageCategory[] cats = StoragePlanner.StorageCategory.values();
            StoragePlanner.StorageCategory target = cats[Math.min(cats.length - 1, categoryFilterIdx - 1)];
            List<Integer> emptySlots = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                ItemStack s = aggregated.getStackInSlot(i);
                if (s.isEmpty()) {
                    emptySlots.add(i);
                } else if (StoragePlanner.categorizeItem(s) == target) {
                    filteredSlotIndices.add(i);
                }
            }
            // Append a few empty slots at the end so the player can still deposit items while viewing a category tab
            int limit = Math.min(emptySlots.size(), 9);
            for (int i = 0; i < limit; i++) {
                filteredSlotIndices.add(emptySlots.get(i));
            }
        }
        int maxPage = Math.max(0, (Math.max(1, filteredSlotIndices.size()) - 1) / PAGE_SIZE);
        if (page > maxPage) page = maxPage;
    }

    private int resolveRealSlot(int visibleIdx) {
        int idx = page * PAGE_SIZE + visibleIdx;
        if (idx < 0 || idx >= filteredSlotIndices.size()) return -1;
        return filteredSlotIndices.get(idx);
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
        if (aggregated == null) return false;
        if (id == BTN_PREV_PAGE && page > 0) {
            page--;
            broadcastChanges();
            return true;
        }
        if (id == BTN_NEXT_PAGE && page + 1 < getTotalPages()) {
            page++;
            broadcastChanges();
            return true;
        }
        if (id == BTN_AUTO_SORT) {
            aggregated.consolidateAndSmartSort(serverArea);
            rebuildFilteredIndices();
            broadcastChanges();
            return true;
        }
        if (id >= BTN_CAT_BASE && id <= BTN_CAT_BASE + StoragePlanner.StorageCategory.values().length) {
            categoryFilterIdx = id - BTN_CAT_BASE;
            page = 0;
            rebuildFilteredIndices();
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
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        int playerInvEnd = PAGE_SIZE + 36;
        if (index == trashHelper.getTrashSlotIndex()) {
            return TrashBinMenuHelper.rescueToPlayerInventory(
                    this.slots.get(index),
                    stack -> this.moveItemStackTo(stack, PAGE_SIZE, playerInvEnd, true)
            );
        }
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        if (index < PAGE_SIZE) {
            if (!this.moveItemStackTo(stack, PAGE_SIZE, playerInvEnd, true)) {
                return ItemStack.EMPTY;
            }
            slot.set(stack);
        } else if (aggregated != null) {
            ItemStack rem = ItemHandlerHelper.insertItemStacked(aggregated, stack.copy(), false);
            if (rem.getCount() == stack.getCount()) return ItemStack.EMPTY;
            slot.set(rem);
            rebuildFilteredIndices();
        } else {
            return ItemStack.EMPTY;
        }
        broadcastChanges();
        return copy;
    }

    private final class AggregatedSlot extends Slot {
        private final int visibleIdx;

        AggregatedSlot(Container dummy, int visibleIdx, int x, int y) {
            super(dummy, visibleIdx, x, y);
            this.visibleIdx = visibleIdx;
        }

        @Override
        public boolean isActive() {
            return resolveRealSlot(visibleIdx) >= 0;
        }

        @Override
        public ItemStack getItem() {
            int real = resolveRealSlot(visibleIdx);
            return real >= 0 ? aggregated.getStackInSlot(real) : ItemStack.EMPTY;
        }

        @Override
        public void set(ItemStack stack) {
            int real = resolveRealSlot(visibleIdx);
            if (real >= 0) {
                aggregated.setStackInSlot(real, stack);
                setChanged();
            }
        }

        @Override
        public ItemStack remove(int amount) {
            int real = resolveRealSlot(visibleIdx);
            return real >= 0 ? aggregated.extractItem(real, amount, false) : ItemStack.EMPTY;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            int real = resolveRealSlot(visibleIdx);
            return real >= 0 && aggregated.isItemValid(real, stack);
        }
    }

    private static final class ClientSlot extends Slot {
        ClientSlot(Container dummy, int idx, int x, int y) {
            super(dummy, idx, x, y);
        }
    }

    private final class ServerData implements ContainerData {
        @Override
        public int get(int idx) {
            return switch (idx) {
                case DATA_PAGE -> page;
                case DATA_TOTAL_PAGES -> getTotalPages();
                case DATA_TOTAL_SLOTS -> aggregated.getSlots();
                case DATA_CONTAINER_COUNT -> aggregated.getContainerCount();
                case DATA_CATEGORY_IDX -> categoryFilterIdx;
                default -> {
                    int vis = idx - DATA_HEADER;
                    int real = resolveRealSlot(vis);
                    yield real >= 0 ? aggregated.getStackInSlot(real).getCount() : 0;
                }
            };
        }

        @Override
        public void set(int idx, int value) {}

        @Override
        public int getCount() {
            return DATA_HEADER + PAGE_SIZE;
        }
    }
}
