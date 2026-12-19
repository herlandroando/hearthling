package com.greenmine.hearthling.inventory;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * Container menu for managing the Earthling's 12-slot Tooling & Supplies inventory,
 * Mood, Task Mode, and Linked Chest actions.
 */
public final class EarthlingMenu extends AbstractContainerMenu {
    public static final int DATA_MOOD = 0;
    public static final int DATA_HEALTH = 1;
    public static final int DATA_MAX_HEALTH = 2;
    public static final int DATA_ACTIVE_TOOL_SLOT = 3;
    public static final int DATA_WORK_STATE = 4;
    public static final int DATA_TASK_MODE = 5;
    public static final int DATA_HAS_CHEST = 6;
    public static final int DATA_TASK_RUNNING = 7;
    public static final int DATA_SIM_ACTIVITY = 8;
    public static final int DATA_ARCANE_CHARGE = 9;
    public static final int DATA_DRILL_CHARGE = 10;
    public static final int DATA_COUNT = 11;

    public static final int TOOL_GRID_X = 150;
    public static final int TOOL_GRID_Y = 26;
    public static final int PLAYER_INV_X = 105;
    public static final int PLAYER_INV_Y = 128;

    private EarthlingEntity earthling;
    private final Player player;
    private final int entityId;
    private final CompoundTag initialSettingsTag;
    private final BlockPos initialChestPos;
    private final ContainerData data;

    public EarthlingMenu(int containerId, Inventory playerInv, FriendlyByteBuf buf) {
        this(
                containerId,
                playerInv,
                resolveEntity(playerInv, buf.readInt()),
                buf.readNbt(),
                buf.readBoolean() ? buf.readBlockPos() : null,
                new SimpleContainerData(DATA_COUNT)
        );
    }

    public EarthlingMenu(int containerId, Inventory playerInv, EarthlingEntity earthling, ContainerData data) {
        this(
                containerId,
                playerInv,
                earthling,
                earthling != null ? earthling.getTaskSettings().toTag() : new CompoundTag(),
                earthling != null ? earthling.getLinkedChestPos() : null,
                data
        );
    }

    private EarthlingMenu(
            int containerId,
            Inventory playerInv,
            ResolvedEntity resolved,
            CompoundTag initialSettingsTag,
            BlockPos initialChestPos,
            ContainerData data
    ) {
        this(containerId, playerInv, resolved.entity(), resolved.entityId(), initialSettingsTag, initialChestPos, data);
    }

    private EarthlingMenu(
            int containerId,
            Inventory playerInv,
            EarthlingEntity earthling,
            CompoundTag initialSettingsTag,
            BlockPos initialChestPos,
            ContainerData data
    ) {
        this(containerId, playerInv, earthling, earthling != null ? earthling.getId() : -1, initialSettingsTag, initialChestPos, data);
    }

    private EarthlingMenu(
            int containerId,
            Inventory playerInv,
            EarthlingEntity earthling,
            int entityId,
            CompoundTag initialSettingsTag,
            BlockPos initialChestPos,
            ContainerData data
    ) {
        super(ModMenus.EARTHLING_MENU.get(), containerId);
        this.earthling = earthling;
        this.player = playerInv.player;
        this.entityId = entityId;
        this.initialSettingsTag = initialSettingsTag != null ? initialSettingsTag : new CompoundTag();
        this.initialChestPos = initialChestPos;
        this.data = data;

        EarthlingInventory inv = earthling != null ? earthling.getEarthlingInventory() : new EarthlingInventory();

        // 12-slot Tooling & Supplies grid (4 columns x 3 rows)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                int slotIdx = row * 4 + col;
                addSlot(new SlotItemHandler(inv.getHandler(), slotIdx,
                        TOOL_GRID_X + col * 18,
                        TOOL_GRID_Y + row * 18));
            }
        }

        // Player 27 main inventory slots
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9,
                        PLAYER_INV_X + col * 18,
                        PLAYER_INV_Y + row * 18));
            }
        }

        // Player 9 hotbar slots
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col,
                    PLAYER_INV_X + col * 18,
                    PLAYER_INV_Y + 58));
        }

        addDataSlots(data);
    }

    private record ResolvedEntity(EarthlingEntity entity, int entityId) {}

    private static ResolvedEntity resolveEntity(Inventory playerInv, int entityId) {
        Entity e = playerInv.player.level().getEntity(entityId);
        return new ResolvedEntity(e instanceof EarthlingEntity earthling ? earthling : null, entityId);
    }

    public EarthlingEntity getEarthling() {
        if ((earthling == null || earthling.isRemoved()) && player != null && player.level() != null && entityId >= 0) {
            Entity resolved = player.level().getEntity(entityId);
            if (resolved instanceof EarthlingEntity live) {
                earthling = live;
            }
        }
        return earthling;
    }

    public int getEntityId() {
        return entityId;
    }

    public CompoundTag getInitialSettingsTag() {
        return initialSettingsTag;
    }

    public BlockPos getInitialChestPos() {
        return initialChestPos;
    }

    public int getData(int idx) {
        return data.get(idx);
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) {
            return entityId >= 0;
        }
        return earthling != null && earthling.isAlive();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();

        int earthlingSlots = EarthlingInventory.SLOT_COUNT;
        if (index < earthlingSlots) {
            if (!this.moveItemStackTo(stack, earthlingSlots, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!this.moveItemStackTo(stack, 0, earthlingSlots, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }
}
