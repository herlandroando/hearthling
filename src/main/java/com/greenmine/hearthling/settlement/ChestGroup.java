package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Named collection of linked storage container positions in a single dimension
 * that can be shared across multiple Work Areas.
 */
public final class ChestGroup {
    private final UUID id;
    private String name;
    private String dimension;
    private final List<BlockPos> chestPositions = new ArrayList<>();

    public ChestGroup(UUID id, String name, String dimension) {
        this.id = id != null ? id : UUID.randomUUID();
        this.name = (name == null || name.isBlank()) ? "Chest Group" : name.trim();
        this.dimension = (dimension == null || dimension.isBlank()) ? "minecraft:overworld" : dimension;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
    }

    public String getDimension() {
        return dimension;
    }

    public void setDimension(String dimension) {
        if (dimension != null && !dimension.isBlank()) {
            this.dimension = dimension;
        }
    }

    public List<BlockPos> getChestPositions() {
        return Collections.unmodifiableList(chestPositions);
    }

    public void setChestPositions(List<BlockPos> positions) {
        chestPositions.clear();
        if (positions == null) return;
        Set<BlockPos> seen = new LinkedHashSet<>();
        for (BlockPos pos : positions) {
            if (pos != null) {
                BlockPos imm = pos.immutable();
                if (seen.add(imm)) {
                    chestPositions.add(imm);
                }
            }
        }
    }

    public boolean addChest(BlockPos pos) {
        if (pos == null) return false;
        BlockPos imm = pos.immutable();
        if (chestPositions.contains(imm)) return false;
        chestPositions.add(imm);
        return true;
    }

    public boolean removeChest(BlockPos pos) {
        if (pos == null) return false;
        return chestPositions.remove(pos);
    }

    public boolean containsChest(BlockPos pos) {
        return pos != null && chestPositions.contains(pos);
    }

    public ChestGroup copy() {
        ChestGroup copy = new ChestGroup(id, name, dimension);
        copy.setChestPositions(chestPositions);
        return copy;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Dim", dimension);
        ListTag list = new ListTag();
        for (BlockPos pos : chestPositions) {
            CompoundTag pt = new CompoundTag();
            pt.putInt("X", pos.getX());
            pt.putInt("Y", pos.getY());
            pt.putInt("Z", pos.getZ());
            list.add(pt);
        }
        tag.put("Chests", list);
        return tag;
    }

    public static ChestGroup fromNbt(CompoundTag tag) {
        UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
        String name = tag.getString("Name");
        String dim = tag.contains("Dim") ? tag.getString("Dim") : "minecraft:overworld";
        ChestGroup group = new ChestGroup(id, name, dim);
        ListTag list = tag.getList("Chests", Tag.TAG_COMPOUND);
        List<BlockPos> loaded = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag pt = list.getCompound(i);
            loaded.add(new BlockPos(pt.getInt("X"), pt.getInt("Y"), pt.getInt("Z")));
        }
        group.setChestPositions(loaded);
        return group;
    }
}
