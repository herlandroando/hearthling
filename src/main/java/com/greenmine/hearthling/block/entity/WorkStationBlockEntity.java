package com.greenmine.hearthling.block.entity;

import com.greenmine.hearthling.registry.ModBlockEntities;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.UUID;

/**
 * Shared BlockEntity for all 10 Job Working Object blocks.
 * Anchors a 1:1 WorkArea, holds a 9-slot built-in supply/repair/feed buffer,
 * and tracks built-in composter charge for Farmer Tool Block & Lumberjack Stump.
 */
public final class WorkStationBlockEntity extends BlockEntity implements MenuProvider {
    public static final int BUFFER_SLOTS = 9;
    public static final int COMPOST_THRESHOLD = 7;

    private UUID ownerUuid;
    private UUID workAreaId;
    private WorkAreaType stationType = WorkAreaType.FARM;
    private String stationName = "";
    private boolean customNamed = false;
    private int compostCharge = 0;
    private boolean copperBoostActive = false;

    private final ItemStackHandler buffer = new ItemStackHandler(BUFFER_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final Container bufferContainer = new Container() {
        @Override
        public int getContainerSize() {
            return BUFFER_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (int i = 0; i < BUFFER_SLOTS; i++) {
                if (!buffer.getStackInSlot(i).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            if (slot < 0 || slot >= BUFFER_SLOTS) return ItemStack.EMPTY;
            return buffer.getStackInSlot(slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot < 0 || slot >= BUFFER_SLOTS || amount <= 0) return ItemStack.EMPTY;
            ItemStack extracted = buffer.extractItem(slot, amount, false);
            if (!extracted.isEmpty()) setChanged();
            return extracted;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            if (slot < 0 || slot >= BUFFER_SLOTS) return ItemStack.EMPTY;
            ItemStack cur = buffer.getStackInSlot(slot);
            buffer.setStackInSlot(slot, ItemStack.EMPTY);
            return cur;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot < 0 || slot >= BUFFER_SLOTS) return;
            buffer.setStackInSlot(slot, stack);
            setChanged();
        }

        @Override
        public void setChanged() {
            WorkStationBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            if (level == null || isRemoved()) return false;
            return player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5) <= 64.0;
        }

        @Override
        public void clearContent() {
            for (int i = 0; i < BUFFER_SLOTS; i++) {
                buffer.setStackInSlot(i, ItemStack.EMPTY);
            }
            setChanged();
        }
    };

    public WorkStationBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WORK_STATION.get(), pos, state);
    }

    public UUID getOwnerUuid() { return ownerUuid; }
    public void setOwnerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
        setChanged();
    }

    public UUID getWorkAreaId() { return workAreaId; }
    public void setWorkAreaId(UUID workAreaId) {
        this.workAreaId = workAreaId;
        setChanged();
    }

    public WorkAreaType getStationType() { return stationType; }
    public void setStationType(WorkAreaType stationType) {
        if (stationType != null) {
            this.stationType = stationType;
            setChanged();
        }
    }

    public String getStationName() { return stationName; }
    public boolean isCustomNamed() { return customNamed && stationName != null && !stationName.isBlank(); }

    public void setStationName(String stationName, boolean customNamed) {
        this.stationName = stationName != null ? stationName.trim() : "";
        this.customNamed = customNamed && !this.stationName.isBlank();
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public int getCompostCharge() { return compostCharge; }

    public boolean isCopperBoostActive() { return copperBoostActive; }

    public void setCopperBoostActive(boolean active) {
        if (this.copperBoostActive == active) return;
        this.copperBoostActive = active;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /**
     * Adds compost charge and returns how many Bone Meal units were produced.
     */
    public int addCompostCharge(int amount) {
        if (amount <= 0) return 0;
        this.compostCharge += amount;
        int produced = this.compostCharge / COMPOST_THRESHOLD;
        this.compostCharge = this.compostCharge % COMPOST_THRESHOLD;
        setChanged();
        return produced;
    }

    public ItemStackHandler getBuffer() {
        return buffer;
    }

    public Container getBufferContainer() {
        return bufferContainer;
    }

    /**
     * Inserts a stack into the station buffer, returning any leftover remainder.
     */
    public ItemStack insertIntoBuffer(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack rem = stack.copy();
        for (int i = 0; i < BUFFER_SLOTS && !rem.isEmpty(); i++) {
            rem = buffer.insertItem(i, rem, false);
        }
        return rem;
    }

    public void dropContents(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < BUFFER_SLOTS; i++) {
            ItemStack stack = buffer.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack.copy());
                buffer.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    public int countOccupiedBufferSlots() {
        int count = 0;
        for (int i = 0; i < BUFFER_SLOTS; i++) {
            if (!buffer.getStackInSlot(i).isEmpty()) count++;
        }
        return count;
    }

    public CompoundTag toUiSummaryTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("StationType", stationType.name());
        tag.putInt("CompostCharge", compostCharge);
        tag.putInt("OccupiedSlots", countOccupiedBufferSlots());
        tag.putBoolean("CopperBoostActive", copperBoostActive);
        return tag;
    }

    @Override
    public Component getDisplayName() {
        return switch (stationType) {
            case FARM -> Component.literal("Farmer Tool Buffer");
            case BLACKSMITH -> Component.literal("Earthling Anvil Repair & Fuel Tray");
            case BARN -> Component.literal("Barn Trough Feed Hopper");
            case COOK -> Component.literal("Kitchen Hearth Pantry");
            case FORESTRY -> Component.literal("Lumberjack Stump Supply");
            case FISHING -> Component.literal("Angler Dock Tackle Box");
            case GUARD -> Component.literal("Guard Watch Armory");
            case SHRINE -> Component.literal("Mystic Altar Catalyst Tray");
            case BUILDING -> Component.literal("Drafting Table Supply");
            case STORAGE -> Component.literal("Inventory Shelf Buffer");
        };
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new DispenserMenu(containerId, playerInventory, bufferContainer);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (ownerUuid != null) tag.putUUID("OwnerUuid", ownerUuid);
        if (workAreaId != null) tag.putUUID("WorkAreaId", workAreaId);
        tag.putString("StationType", stationType.name());
        if (stationName != null && !stationName.isBlank()) tag.putString("StationName", stationName);
        tag.putBoolean("CustomNamed", customNamed);
        tag.putInt("CompostCharge", compostCharge);
        tag.putBoolean("CopperBoostActive", copperBoostActive);
        tag.put("Buffer", buffer.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("OwnerUuid")) this.ownerUuid = tag.getUUID("OwnerUuid");
        if (tag.hasUUID("WorkAreaId")) this.workAreaId = tag.getUUID("WorkAreaId");
        if (tag.contains("StationType")) {
            this.stationType = WorkAreaType.byNameOrDefault(tag.getString("StationType"), WorkAreaType.FARM);
        }
        this.stationName = tag.getString("StationName");
        this.customNamed = tag.getBoolean("CustomNamed");
        this.compostCharge = tag.getInt("CompostCharge");
        this.copperBoostActive = tag.getBoolean("CopperBoostActive");
        if (tag.contains("Buffer")) {
            buffer.deserializeNBT(registries, tag.getCompound("Buffer"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (stationName != null && !stationName.isBlank()) tag.putString("StationName", stationName);
        tag.putBoolean("CustomNamed", customNamed);
        tag.putString("StationType", stationType.name());
        tag.putBoolean("CopperBoostActive", copperBoostActive);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
