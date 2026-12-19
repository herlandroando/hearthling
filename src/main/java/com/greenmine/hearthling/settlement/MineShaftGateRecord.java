package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent record for a placed Mine Shaft Gate block inside a player's settlement.
 * Replaces manual Mining Work Areas: Earthlings walk to this gate on the surface and
 * descend a configurable 1-3 wide straight staircase behind the gate toward {@code targetY}
 * (default Y = -58) while staying inside settlement safety bounds and carrying a lit Bright Torch.
 */
public final class MineShaftGateRecord {
    public static final int DEFAULT_TARGET_Y = -58;
    public static final int DEFAULT_RADIUS = 24;
    public static final int MIN_RADIUS = 8;
    public static final int MAX_RADIUS = 48;
    public static final int DEFAULT_STAIR_WIDTH = 1;
    public static final int MIN_STAIR_WIDTH = 1;
    public static final int MAX_STAIR_WIDTH = 3;

    public enum GateMineMode {
        ORE_TO_BOTTOM,
        SHAFT_ONLY;

        public static GateMineMode byNameOrDefault(String name) {
            if (name == null || name.isBlank()) return ORE_TO_BOTTOM;
            try {
                return valueOf(name.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                return ORE_TO_BOTTOM;
            }
        }

        public GateMineMode next() {
            return this == ORE_TO_BOTTOM ? SHAFT_ONLY : ORE_TO_BOTTOM;
        }
    }

    public enum GateShaftType {
        STAIR,
        ROPE;

        public static GateShaftType byNameOrDefault(String name) {
            return ROPE;
        }

        public GateShaftType next() {
            return ROPE;
        }
    }

    private final UUID id;
    private String name;
    private String dimension;
    private BlockPos gatePos;
    private int targetY = DEFAULT_TARGET_Y;
    private int mineMinY = DEFAULT_TARGET_Y;
    private int mineMaxY = DEFAULT_TARGET_Y;
    private boolean mineYConfirmed = false;
    private int horizontalRadius = DEFAULT_RADIUS;
    private int stairWidth = DEFAULT_STAIR_WIDTH;
    private Direction descentDirection = Direction.NORTH;
    private GateMineMode mineMode = GateMineMode.ORE_TO_BOTTOM;
    private GateShaftType shaftType = GateShaftType.ROPE;
    private final List<BlockPos> linkedChestPositions = new ArrayList<>();
    private final List<UUID> linkedChestGroupIds = new ArrayList<>();
    private boolean copperDrillEnabled = false;
    private ToolSaverMode toolSaverMode = ToolSaverMode.VALUABLE;
    private boolean dropIfNoChest = false;
    private boolean harvestFilterEnabled = false;
    private final List<String> harvestFilterRules = new ArrayList<>();
    private boolean allowProtectedZones = false;
    private boolean protectedZonePendingApproval = false;

    public MineShaftGateRecord(UUID id, String name, String dimension, BlockPos gatePos) {
        this.id = id != null ? id : UUID.randomUUID();
        this.name = (name == null || name.isBlank()) ? "Mine Shaft Gate" : name.trim();
        this.dimension = (dimension == null || dimension.isBlank()) ? "minecraft:overworld" : dimension;
        this.gatePos = gatePos != null ? gatePos.immutable() : BlockPos.ZERO;
        int topBound = Math.max(-62, this.gatePos.getY() - 1);
        this.mineMaxY = topBound;
        this.mineMinY = Math.min(topBound, DEFAULT_TARGET_Y);
    }

    public static MineShaftGateRecord createNew(String name, String dimension, BlockPos gatePos) {
        return new MineShaftGateRecord(UUID.randomUUID(), name, dimension, gatePos);
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            String trimmed = name.trim();
            this.name = trimmed.length() > 24 ? trimmed.substring(0, 24) : trimmed;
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

    public BlockPos getGatePos() {
        return gatePos;
    }

    public void setGatePos(BlockPos gatePos) {
        if (gatePos != null) {
            this.gatePos = gatePos.immutable();
            setTargetY(this.targetY);
            setMineYRange(this.mineMinY, this.mineMaxY);
        }
    }

    public int getTargetY() {
        return targetY;
    }

    public void setTargetY(int targetY) {
        int prevTargetY = this.targetY;
        int maxAllowed = Math.max(-62, gatePos.getY() - 1);
        this.targetY = Math.max(-62, Math.min(maxAllowed, targetY));
        if (!this.mineYConfirmed && this.mineMinY == prevTargetY) {
            this.mineMinY = Math.min(this.mineMaxY, this.targetY);
        }
    }

    public int getMineMinY() {
        return mineMinY;
    }

    public int getMineMaxY() {
        return mineMaxY;
    }

    public void setMineYRange(int minY, int maxY) {
        int topBound = Math.max(-62, gatePos.getY() - 1);
        int lo = Math.min(minY, maxY);
        int hi = Math.max(minY, maxY);
        this.mineMinY = Math.max(-62, Math.min(topBound, lo));
        this.mineMaxY = Math.max(-62, Math.min(topBound, hi));
    }

    public boolean isMineYConfirmed() {
        return mineYConfirmed;
    }

    public void setMineYConfirmed(boolean mineYConfirmed) {
        this.mineYConfirmed = mineYConfirmed;
    }

    public int getHorizontalRadius() {
        return horizontalRadius;
    }

    public void setHorizontalRadius(int horizontalRadius) {
        this.horizontalRadius = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, horizontalRadius));
    }

    public int getStairWidth() {
        return stairWidth;
    }

    public void setStairWidth(int stairWidth) {
        this.stairWidth = Math.max(MIN_STAIR_WIDTH, Math.min(MAX_STAIR_WIDTH, stairWidth));
    }

    public Direction getDescentDirection() {
        return descentDirection;
    }

    public void setDescentDirection(Direction dir) {
        if (dir != null && dir.getAxis().isHorizontal()) {
            this.descentDirection = dir;
        }
    }

    public GateMineMode getMineMode() {
        return mineMode;
    }

    public void setMineMode(GateMineMode mineMode) {
        this.mineMode = mineMode != null ? mineMode : GateMineMode.ORE_TO_BOTTOM;
    }

    public GateShaftType getShaftType() {
        return GateShaftType.ROPE;
    }

    public void setShaftType(GateShaftType shaftType) {
        this.shaftType = GateShaftType.ROPE;
    }

    public boolean isRopeShaft() {
        return true;
    }

    public List<BlockPos> getLinkedChestPositions() {
        return Collections.unmodifiableList(linkedChestPositions);
    }

    public void setLinkedChestPositions(List<BlockPos> positions) {
        linkedChestPositions.clear();
        if (positions == null) return;
        Set<BlockPos> seen = new LinkedHashSet<>();
        for (BlockPos p : positions) {
            if (p != null && seen.add(p.immutable())) {
                linkedChestPositions.add(p.immutable());
            }
        }
    }

    public boolean addLinkedChestPos(BlockPos pos) {
        if (pos == null) return false;
        BlockPos imm = pos.immutable();
        if (linkedChestPositions.contains(imm)) return false;
        linkedChestPositions.add(imm);
        return true;
    }

    public boolean removeLinkedChestPos(BlockPos pos) {
        return pos != null && linkedChestPositions.remove(pos);
    }

    public List<UUID> getLinkedChestGroupIds() {
        return Collections.unmodifiableList(linkedChestGroupIds);
    }

    public void setLinkedChestGroupIds(List<UUID> groupIds) {
        linkedChestGroupIds.clear();
        if (groupIds == null) return;
        Set<UUID> seen = new LinkedHashSet<>();
        for (UUID gid : groupIds) {
            if (gid != null && seen.add(gid)) {
                linkedChestGroupIds.add(gid);
            }
        }
    }

    public boolean removeLinkedChestGroup(UUID groupId) {
        return groupId != null && linkedChestGroupIds.remove(groupId);
    }

    public boolean isCopperDrillEnabled() { return copperDrillEnabled; }
    public void setCopperDrillEnabled(boolean copperDrillEnabled) { this.copperDrillEnabled = copperDrillEnabled; }
    public ToolSaverMode getToolSaverMode() { return toolSaverMode; }
    public void setToolSaverMode(ToolSaverMode toolSaverMode) {
        this.toolSaverMode = toolSaverMode != null ? toolSaverMode : ToolSaverMode.VALUABLE;
    }
    public boolean isDropIfNoChest() { return dropIfNoChest; }
    public void setDropIfNoChest(boolean dropIfNoChest) { this.dropIfNoChest = dropIfNoChest; }
    public boolean isHarvestFilterEnabled() { return harvestFilterEnabled; }
    public void setHarvestFilterEnabled(boolean harvestFilterEnabled) { this.harvestFilterEnabled = harvestFilterEnabled; }
    public List<String> getHarvestFilterRules() { return Collections.unmodifiableList(harvestFilterRules); }
    public void setHarvestFilterRules(List<String> rules) {
        harvestFilterRules.clear();
        if (rules == null) return;
        Set<String> seen = new LinkedHashSet<>();
        for (String r : rules) {
            if (r != null && !r.isBlank() && seen.add(r.trim())) {
                harvestFilterRules.add(r.trim());
            }
        }
    }

    public boolean isAllowProtectedZones() {
        return allowProtectedZones;
    }

    public void setAllowProtectedZones(boolean allowProtectedZones) {
        this.allowProtectedZones = allowProtectedZones;
        if (allowProtectedZones) {
            this.protectedZonePendingApproval = false;
        }
    }

    public boolean isProtectedZonePendingApproval() {
        return protectedZonePendingApproval;
    }

    public void setProtectedZonePendingApproval(boolean protectedZonePendingApproval) {
        this.protectedZonePendingApproval = protectedZonePendingApproval && !this.allowProtectedZones;
    }

    public int getEffectiveGoalY() {
        return Math.min(targetY, gatePos.getY() - 1);
    }

    public int getTotalDrop() {
        return Math.max(1, gatePos.getY() - getEffectiveGoalY());
    }

    public BlockPos getStairStartPos() {
        return gatePos.relative(descentDirection, 1);
    }

    public BlockPos getStairBottomPos() {
        int drop = getTotalDrop();
        return gatePos.relative(descentDirection, drop).atY(getEffectiveGoalY());
    }

    public int getForwardOffset(BlockPos pos) {
        if (pos == null) return 0;
        return (pos.getX() - gatePos.getX()) * descentDirection.getStepX()
                + (pos.getZ() - gatePos.getZ()) * descentDirection.getStepZ();
    }

    public int getLateralOffset(BlockPos pos) {
        if (pos == null) return 0;
        Direction right = descentDirection.getClockWise();
        return (pos.getX() - gatePos.getX()) * right.getStepX()
                + (pos.getZ() - gatePos.getZ()) * right.getStepZ();
    }

    public boolean isWithinShaftCorridorXZ(BlockPos pos, int extraMargin) {
        if (pos == null) return false;
        int margin = Math.max(0, extraMargin);
        int limit = Math.max(4, horizontalRadius) + margin;
        int fwd = getForwardOffset(pos);
        int lat = getLateralOffset(pos);
        return fwd >= -limit && fwd <= getTotalDrop() + limit && Math.abs(lat) <= limit;
    }

    public int getEffectiveMineMinY() {
        return Math.max(-62, Math.min(getEffectiveMineMaxY(), mineMinY));
    }

    public int getEffectiveMineMaxY() {
        int topBound = Math.max(-62, gatePos.getY() - 1);
        return Math.max(-62, Math.min(topBound, mineMaxY));
    }

    public BlockPos getOreScanMinPos() {
        BlockPos bottom = getStairBottomPos();
        int minX = Math.min(gatePos.getX(), bottom.getX()) - horizontalRadius;
        int minZ = Math.min(gatePos.getZ(), bottom.getZ()) - horizontalRadius;
        return new BlockPos(minX, getEffectiveMineMinY(), minZ);
    }

    public BlockPos getOreScanMaxPos() {
        BlockPos bottom = getStairBottomPos();
        int maxX = Math.max(gatePos.getX(), bottom.getX()) + horizontalRadius;
        int maxZ = Math.max(gatePos.getZ(), bottom.getZ()) + horizontalRadius;
        return new BlockPos(maxX, getEffectiveMineMaxY(), maxZ);
    }

    /**
     * Bounding box for mining scans strictly below {@code gatePos.getY()} spanning the stair shaft corridor.
     */
    public BlockPos getScanMinPos() {
        BlockPos bottom = getStairBottomPos();
        int minX = Math.min(gatePos.getX(), bottom.getX()) - horizontalRadius;
        int minZ = Math.min(gatePos.getZ(), bottom.getZ()) - horizontalRadius;
        return new BlockPos(minX, getEffectiveGoalY(), minZ);
    }

    public BlockPos getScanMaxPos() {
        BlockPos bottom = getStairBottomPos();
        int maxX = Math.max(gatePos.getX(), bottom.getX()) + horizontalRadius;
        int maxZ = Math.max(gatePos.getZ(), bottom.getZ()) + horizontalRadius;
        return new BlockPos(maxX, gatePos.getY() - 1, maxZ);
    }

    /**
     * Checks if {@code pos} lies at or immediately behind the gate's stair entrance threshold.
     */
    public boolean isInGateMouthXZ(BlockPos pos) {
        if (pos == null) return false;
        int fwd = getForwardOffset(pos);
        int lat = getLateralOffset(pos);
        int minLat = -(stairWidth - 1) / 2;
        int maxLat = minLat + stairWidth - 1;
        return fwd >= 0 && fwd <= 2 && lat >= minLat - 1 && lat <= maxLat + 1;
    }

    /**
     * Checks if {@code pos} lies on the 3x3 ring immediately surrounding {@code gatePos} at gate elevation.
     */
    public boolean isOnGateRingXZ(BlockPos pos) {
        if (pos == null) return false;
        int dx = Math.abs(pos.getX() - gatePos.getX());
        int dz = Math.abs(pos.getZ() - gatePos.getZ());
        return dx <= 1 && dz <= 1 && !(dx == 0 && dz == 0);
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Name", name);
        tag.putString("Dim", dimension);
        tag.putInt("X", gatePos.getX());
        tag.putInt("Y", gatePos.getY());
        tag.putInt("Z", gatePos.getZ());
        tag.putInt("TargetY", targetY);
        tag.putInt("MineMinY", mineMinY);
        tag.putInt("MineMaxY", mineMaxY);
        tag.putBoolean("MineYConfirmed", mineYConfirmed);
        tag.putInt("Radius", horizontalRadius);
        tag.putInt("StairWidth", stairWidth);
        tag.putString("DescentDir", descentDirection.getName());
        tag.putString("Mode", mineMode.name());
        tag.putString("ShaftType", shaftType.name());
        if (!linkedChestPositions.isEmpty()) {
            ListTag chestList = new ListTag();
            for (BlockPos pos : linkedChestPositions) {
                CompoundTag pt = new CompoundTag();
                pt.putInt("X", pos.getX());
                pt.putInt("Y", pos.getY());
                pt.putInt("Z", pos.getZ());
                chestList.add(pt);
            }
            tag.put("LinkedChests", chestList);
        }
        if (!linkedChestGroupIds.isEmpty()) {
            ListTag groupList = new ListTag();
            for (UUID gid : linkedChestGroupIds) {
                CompoundTag gt = new CompoundTag();
                gt.putUUID("Id", gid);
                groupList.add(gt);
            }
            tag.put("LinkedChestGroups", groupList);
        }
        tag.putBoolean("CopperDrillEnabled", copperDrillEnabled);
        tag.putString("ToolSaverMode", toolSaverMode.name());
        tag.putBoolean("DropIfNoChest", dropIfNoChest);
        tag.putBoolean("HarvestFilterEnabled", harvestFilterEnabled);
        ListTag hfList = new ListTag();
        for (String rule : harvestFilterRules) {
            hfList.add(StringTag.valueOf(rule));
        }
        tag.put("HarvestFilterRules", hfList);
        tag.putBoolean("AllowProtectedZones", allowProtectedZones);
        tag.putBoolean("ProtectedZonePending", protectedZonePendingApproval);
        return tag;
    }

    public static MineShaftGateRecord fromNbt(CompoundTag tag) {
        UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
        String name = tag.getString("Name");
        String dim = tag.contains("Dim") ? tag.getString("Dim") : "minecraft:overworld";
        BlockPos pos = new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
        MineShaftGateRecord rec = new MineShaftGateRecord(id, name, dim, pos);
        if (tag.contains("TargetY")) {
            rec.setTargetY(tag.getInt("TargetY"));
        }
        if (tag.contains("MineMinY") || tag.contains("MineMaxY")) {
            int minY = tag.contains("MineMinY") ? tag.getInt("MineMinY") : rec.getTargetY();
            int maxY = tag.contains("MineMaxY") ? tag.getInt("MineMaxY") : Math.max(-62, pos.getY() - 1);
            rec.setMineYRange(minY, maxY);
        }
        if (tag.contains("MineYConfirmed")) {
            rec.setMineYConfirmed(tag.getBoolean("MineYConfirmed"));
        }
        if (tag.contains("Radius")) {
            rec.setHorizontalRadius(tag.getInt("Radius"));
        }
        if (tag.contains("StairWidth")) {
            rec.setStairWidth(tag.getInt("StairWidth"));
        }
        if (tag.contains("DescentDir")) {
            Direction parsed = Direction.byName(tag.getString("DescentDir"));
            if (parsed != null) {
                rec.setDescentDirection(parsed);
            }
        }
        rec.setMineMode(GateMineMode.byNameOrDefault(tag.getString("Mode")));
        rec.setShaftType(GateShaftType.byNameOrDefault(tag.getString("ShaftType")));
        if (tag.contains("LinkedChests", Tag.TAG_LIST)) {
            ListTag chestList = tag.getList("LinkedChests", Tag.TAG_COMPOUND);
            List<BlockPos> loaded = new ArrayList<>(chestList.size());
            for (int i = 0; i < chestList.size(); i++) {
                CompoundTag pt = chestList.getCompound(i);
                loaded.add(new BlockPos(pt.getInt("X"), pt.getInt("Y"), pt.getInt("Z")));
            }
            rec.setLinkedChestPositions(loaded);
        }
        if (tag.contains("LinkedChestGroups", Tag.TAG_LIST)) {
            ListTag groupList = tag.getList("LinkedChestGroups", Tag.TAG_COMPOUND);
            List<UUID> gids = new ArrayList<>(groupList.size());
            for (int i = 0; i < groupList.size(); i++) {
                CompoundTag gt = groupList.getCompound(i);
                if (gt.hasUUID("Id")) {
                    gids.add(gt.getUUID("Id"));
                }
            }
            rec.setLinkedChestGroupIds(gids);
        }
        if (tag.contains("CopperDrillEnabled")) rec.setCopperDrillEnabled(tag.getBoolean("CopperDrillEnabled"));
        if (tag.contains("ToolSaverMode")) {
            try {
                rec.setToolSaverMode(ToolSaverMode.valueOf(tag.getString("ToolSaverMode")));
            } catch (IllegalArgumentException ignored) {}
        }
        if (tag.contains("DropIfNoChest")) rec.setDropIfNoChest(tag.getBoolean("DropIfNoChest"));
        if (tag.contains("HarvestFilterEnabled")) rec.setHarvestFilterEnabled(tag.getBoolean("HarvestFilterEnabled"));
        if (tag.contains("HarvestFilterRules", Tag.TAG_LIST)) {
            ListTag hf = tag.getList("HarvestFilterRules", Tag.TAG_STRING);
            List<String> loadedHf = new ArrayList<>(hf.size());
            for (int i = 0; i < hf.size(); i++) {
                loadedHf.add(hf.getString(i));
            }
            rec.setHarvestFilterRules(loadedHf);
        }
        if (tag.contains("AllowProtectedZones")) rec.setAllowProtectedZones(tag.getBoolean("AllowProtectedZones"));
        if (tag.contains("ProtectedZonePending")) rec.setProtectedZonePendingApproval(tag.getBoolean("ProtectedZonePending"));
        return rec;
    }
}
