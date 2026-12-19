package com.greenmine.hearthling.client;

import com.greenmine.hearthling.earthling.task.BuildingPresets;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.network.C2SWorkStationActionPacket;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * Client-only Ghost Freecam state machine for placing Builder Blueprints on a Drafting Table.
 *
 * - WALL preset: 2-point Ghost View (LMB Start, RMB End, Scroll Height)
 * - Other presets: 1-point rotatable Building Shadow (Aim/LMB Origin, R/RMB Rotate, Scroll Y-offset / Shift+Scroll Height)
 */
public final class ClientBlueprintPlacementManager {
    private static boolean active = false;
    private static UUID areaId = null;
    private static BlockPos stationPos = null;
    private static String stationName = "";
    private static String dimension = "minecraft:overworld";

    private static TaskSettings.BuildingPreset preset = TaskSettings.BuildingPreset.SMALL_SHELTER;
    private static int buildWidth = 5;
    private static int buildHeight = 4;
    private static int buildDepth = 5;
    private static boolean buildRoomSolid = false;
    private static String buildBlockId = "";

    private static BlockPos originPos = null;
    private static BlockPos wallEndPos = null;
    private static Direction facing = Direction.NORTH;
    private static int yOffset = 0;

    // Ghost Freecam state
    private static Marker ghostEntity = null;
    private static Vec3 ghostPos = Vec3.ZERO;
    private static Vec3 prevGhostPos = Vec3.ZERO;
    private static float savedPlayerYaw = 0.0F;
    private static float savedPlayerPitch = 0.0F;
    private static CameraType savedCameraType = null;
    private static boolean airLockEnabled = false;

    // Raw movement input latched from MovementInputUpdateEvent
    private static float inputForward = 0.0F;
    private static float inputLeft = 0.0F;
    private static boolean inputUp = false;
    private static boolean inputDown = false;
    private static boolean inputSprint = false;

    private ClientBlueprintPlacementManager() {}

    public static void begin(
            UUID id,
            BlockPos stPos,
            String name,
            String dim,
            TaskSettings.BuildingPreset selectedPreset,
            int w,
            int h,
            int d,
            boolean roomSolid,
            String blockId,
            BlockPos existingOrigin,
            BlockPos existingEnd,
            Direction existingFacing,
            boolean alreadyConfigured
    ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        String activeDim = dim != null ? dim : mc.level.dimension().location().toString();
        PlayerSettlement settlement = ClientSettlementCache.get();
        if (!GhostAreaSelectionMath.hasAnyBrightAura(settlement, activeDim)) {
            mc.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F, 0.75F);
            mc.player.displayClientMessage(Component.literal(
                    "Place a Hearthling Totem or Bright Torch first (Bright Aura required)!"), true);
            return;
        }

        if (ClientAreaSelectionManager.isActive()) {
            ClientAreaSelectionManager.clear();
        }
        if (active) {
            restoreCameraAndPlayer(mc);
        }

        active = true;
        areaId = id;
        stationPos = stPos != null ? stPos.immutable() : BlockPos.ZERO;
        stationName = name != null ? name : "Drafting Table";
        dimension = activeDim;

        preset = selectedPreset != null ? selectedPreset : TaskSettings.BuildingPreset.SMALL_SHELTER;
        buildWidth = Math.max(2, Math.min(15, w));
        buildHeight = Math.max(1, Math.min(15, h));
        buildDepth = Math.max(2, Math.min(15, d));
        buildRoomSolid = roomSolid;
        buildBlockId = blockId != null ? blockId : "";
        yOffset = 0;
        airLockEnabled = false;
        clearGhostInputs();

        Direction playerDir = mc.player.getDirection();
        if (alreadyConfigured && existingOrigin != null) {
            originPos = existingOrigin.immutable();
            wallEndPos = (preset == TaskSettings.BuildingPreset.WALL && existingEnd != null)
                    ? existingEnd.immutable() : null;
            facing = (existingFacing != null && existingFacing.getAxis().isHorizontal())
                    ? existingFacing : playerDir;
        } else {
            originPos = null;
            wallEndPos = null;
            facing = playerDir.getAxis().isHorizontal() ? playerDir : Direction.NORTH;
        }

        savedCameraType = mc.options.getCameraType();
        savedPlayerYaw = mc.player.getYRot();
        savedPlayerPitch = mc.player.getXRot();
        mc.options.setCameraType(CameraType.FIRST_PERSON);

        BlockPos cameraAnchor = originPos != null ? originPos : stationPos;
        Vec3 candidateGhost = GhostAreaSelectionMath.computeInitialGhostPos(
                cameraAnchor, savedPlayerYaw, mc.level.getMinBuildHeight(), mc.level.getMaxBuildHeight());
        if (!GhostAreaSelectionMath.isNearBrightAura(
                settlement, dimension, BlockPos.containing(candidateGhost), GhostAreaSelectionMath.GHOST_VIEW_MARGIN)) {
            BlockPos fallbackAnchor = BrightAuraService.isInsideBrightAura(settlement, dimension, cameraAnchor)
                    ? cameraAnchor
                    : BrightAuraService.findNearestSafePoint(settlement, dimension, cameraAnchor);
            if (fallbackAnchor != null) {
                candidateGhost = new Vec3(fallbackAnchor.getX() + 0.5D, fallbackAnchor.getY() + 6.5D, fallbackAnchor.getZ() + 0.5D);
            }
        }

        ghostPos = candidateGhost;
        prevGhostPos = candidateGhost;

        Vec3 toAnchor = Vec3.atCenterOf(cameraAnchor).subtract(ghostPos);
        double horiz = Math.hypot(toAnchor.x, toAnchor.z);
        float initYaw = horiz > 1.0E-4D
                ? (float) Math.toDegrees(Math.atan2(-toAnchor.x, toAnchor.z))
                : savedPlayerYaw;
        float initPitch = (float) Math.toDegrees(-Math.atan2(toAnchor.y, Math.max(0.1D, horiz)));

        mc.player.setYRot(initYaw);
        mc.player.setXRot(initPitch);
        mc.player.yRotO = initYaw;
        mc.player.xRotO = initPitch;

        ghostEntity = new Marker(EntityType.MARKER, mc.level);
        ghostEntity.setPos(ghostPos);
        ghostEntity.xo = ghostPos.x;
        ghostEntity.yo = ghostPos.y;
        ghostEntity.zo = ghostPos.z;
        ghostEntity.setYRot(initYaw);
        ghostEntity.setXRot(initPitch);
        ghostEntity.yRotO = initYaw;
        ghostEntity.xRotO = initPitch;
        mc.setCameraEntity(ghostEntity);

        mc.setScreen(null);
        mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, 1.35F);
        String msg = isWallMode()
                ? "Wall Ghost View: LMB Start | RMB End | Scroll Height | F Air-Lock | Enter Place"
                : "Building Shadow: Aim/LMB Place | R/RMB Rotate | Scroll Y | Enter Confirm";
        mc.player.displayClientMessage(Component.literal(msg), true);
    }

    public static void clear() {
        Minecraft mc = Minecraft.getInstance();
        if (active) {
            restoreCameraAndPlayer(mc);
        }
        active = false;
        areaId = null;
        stationPos = null;
        stationName = "";
        originPos = null;
        wallEndPos = null;
        yOffset = 0;
        airLockEnabled = false;
        ghostEntity = null;
        ghostPos = Vec3.ZERO;
        prevGhostPos = Vec3.ZERO;
        savedCameraType = null;
        clearGhostInputs();
    }

    private static void restoreCameraAndPlayer(Minecraft mc) {
        if (mc == null) return;
        if (mc.player != null) {
            if (mc.getCameraEntity() != mc.player) {
                mc.setCameraEntity(mc.player);
            }
            mc.player.setYRot(savedPlayerYaw);
            mc.player.setXRot(savedPlayerPitch);
            mc.player.yRotO = savedPlayerYaw;
            mc.player.xRotO = savedPlayerPitch;
        }
        if (savedCameraType != null && mc.options != null) {
            mc.options.setCameraType(savedCameraType);
        }
    }

    private static void clearGhostInputs() {
        inputForward = 0.0F;
        inputLeft = 0.0F;
        inputUp = false;
        inputDown = false;
        inputSprint = false;
    }

    public static boolean isActive() {
        Minecraft mc = Minecraft.getInstance();
        if (!active || mc.level == null || mc.player == null) return false;
        if (!dimension.equals(mc.level.dimension().location().toString())) {
            clear();
            return false;
        }
        return true;
    }

    public static boolean isWallMode() {
        return preset == TaskSettings.BuildingPreset.WALL;
    }

    public static String getStationName() { return stationName; }
    public static TaskSettings.BuildingPreset getPreset() { return preset; }
    public static Direction getFacing() { return facing; }
    public static int getBuildHeight() { return buildHeight; }
    public static int getYOffset() { return yOffset; }
    public static BlockPos getOriginPos() { return originPos; }
    public static BlockPos getWallEndPos() { return wallEndPos; }
    public static boolean isAirLockEnabled() { return airLockEnabled; }
    public static Vec3 getGhostPos() { return ghostPos; }

    public static void updateGhostInput(float forward, float left, boolean up, boolean down, boolean sprint) {
        inputForward = forward;
        inputLeft = left;
        inputUp = up;
        inputDown = down;
        inputSprint = sprint;
    }

    public static void tickGhost(Minecraft mc) {
        if (!active) return;
        if (mc.level == null || mc.player == null || !mc.player.isAlive()
                || !dimension.equals(mc.level.dimension().location().toString())) {
            clear();
            return;
        }
        if (ghostEntity == null) {
            ghostEntity = new Marker(EntityType.MARKER, mc.level);
        }
        if (mc.getCameraEntity() != ghostEntity) {
            mc.setCameraEntity(ghostEntity);
        }

        PlayerSettlement settlement = ClientSettlementCache.get();
        if (!GhostAreaSelectionMath.hasAnyBrightAura(settlement, dimension)) {
            mc.player.displayClientMessage(Component.literal("Bright Aura lost — blueprint placement cancelled."), true);
            clear();
            return;
        }

        prevGhostPos = ghostPos;
        ghostPos = GhostAreaSelectionMath.stepGhostPosition(
                ghostPos,
                mc.player.getYRot(),
                inputForward,
                inputLeft,
                inputUp,
                inputDown,
                inputSprint,
                mc.level.getMinBuildHeight(),
                mc.level.getMaxBuildHeight(),
                pos -> GhostAreaSelectionMath.isNearBrightAura(
                        settlement, dimension, pos, GhostAreaSelectionMath.GHOST_VIEW_MARGIN)
        );

        ghostEntity.xo = prevGhostPos.x;
        ghostEntity.yo = prevGhostPos.y;
        ghostEntity.zo = prevGhostPos.z;
        ghostEntity.setPos(ghostPos);
        ghostEntity.yRotO = ghostEntity.getYRot();
        ghostEntity.xRotO = ghostEntity.getXRot();
        ghostEntity.setYRot(mc.player.getYRot());
        ghostEntity.setXRot(mc.player.getXRot());
    }

    public static void syncCameraAngles(float yaw, float pitch) {
        if (ghostEntity != null) {
            ghostEntity.setYRot(yaw);
            ghostEntity.setXRot(pitch);
        }
    }

    public static void toggleAirLock() {
        if (!isActive()) return;
        airLockEnabled = !airLockEnabled;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.55F, airLockEnabled ? 1.5F : 1.0F);
            mc.player.displayClientMessage(Component.literal(
                    airLockEnabled ? "Air-Lock ON: Target follows ghost Y level" : "Air-Lock OFF: Raycasting terrain + air fallback"), true);
        }
    }

    public static void rotateFacing() {
        if (!isActive() || isWallMode()) return;
        facing = facing.getClockWise();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.55F, 1.3F);
        }
    }

    public static ClientAreaSelectionManager.AimTarget resolveAimTarget() {
        Minecraft mc = Minecraft.getInstance();
        if (!isActive() || mc.level == null || mc.player == null) return null;

        Vec3 eyePos = ghostEntity != null ? ghostEntity.position() : mc.player.getEyePosition();
        Vec3 lookDir = Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot());

        if (!airLockEnabled) {
            Vec3 end = eyePos.add(lookDir.scale(GhostAreaSelectionMath.RAYCAST_REACH));
            BlockHitResult bhr = mc.level.clip(new ClipContext(
                    eyePos, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            if (bhr.getType() == HitResult.Type.BLOCK) {
                // Place on top of targeted ground face when aiming at terrain top, or at targeted block
                BlockPos hitPos = bhr.getDirection() == Direction.UP
                        ? bhr.getBlockPos().above().immutable()
                        : bhr.getBlockPos().immutable();
                return new ClientAreaSelectionManager.AimTarget(hitPos, false, isInsideBrightAura(hitPos), null);
            }
        }

        int airY = GhostAreaSelectionMath.computeAirTargetPlaneY(eyePos.y);
        BlockPos airPos = GhostAreaSelectionMath.resolveAirTarget(
                eyePos,
                lookDir,
                airY,
                GhostAreaSelectionMath.DEFAULT_AIR_REACH,
                GhostAreaSelectionMath.MAX_AIR_PLANE_REACH
        );
        BlockPos groundBelow = findGroundBelow(mc.level, airPos);
        return new ClientAreaSelectionManager.AimTarget(airPos, true, isInsideBrightAura(airPos), groundBelow);
    }

    private static BlockPos findGroundBelow(Level level, BlockPos from) {
        if (level == null || from == null) return null;
        int minY = Math.max(level.getMinBuildHeight(), from.getY() - 64);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(from.getX(), from.getY() - 1, from.getZ());
        while (cursor.getY() >= minY) {
            if (!level.getBlockState(cursor).isAir()) {
                return cursor.immutable();
            }
            cursor.move(0, -1, 0);
        }
        return null;
    }

    public static boolean isInsideBrightAura(BlockPos pos) {
        if (pos == null) return false;
        return BrightAuraService.isInsideBrightAura(ClientSettlementCache.get(), dimension, pos);
    }

    public static BlockPos resolvePreviewOrigin() {
        if (isWallMode()) {
            if (originPos != null) return originPos;
            ClientAreaSelectionManager.AimTarget aim = resolveAimTarget();
            return aim != null ? aim.pos() : null;
        }
        if (originPos != null) return originPos;
        ClientAreaSelectionManager.AimTarget aim = resolveAimTarget();
        return aim != null ? aim.pos().above(yOffset) : null;
    }

    public static BlockPos resolvePreviewWallEnd() {
        if (!isWallMode()) return null;
        if (wallEndPos != null) return wallEndPos;
        ClientAreaSelectionManager.AimTarget aim = resolveAimTarget();
        if (originPos != null && aim != null) return aim.pos();
        return resolvePreviewOrigin();
    }

    public static TaskSettings buildPreviewTaskSettings() {
        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(preset);
        s.setBuildWidth(buildWidth);
        s.setBuildHeight(buildHeight);
        s.setBuildDepth(buildDepth);
        s.setBuildRoomSolid(buildRoomSolid);
        s.setBuildBlockId(buildBlockId);
        s.setWallEndPos(isWallMode() ? resolvePreviewWallEnd() : null);
        s.clampValues();
        return s;
    }

    public static BuildingPresets.Bounds getPreviewBounds() {
        BlockPos origin = resolvePreviewOrigin();
        if (origin == null) return null;
        return BuildingPresets.computeBounds(origin, facing, buildPreviewTaskSettings());
    }

    public static List<PlanStep> getPreviewSteps() {
        BlockPos origin = resolvePreviewOrigin();
        if (origin == null) return List.of();
        return BuildingPresets.generatePlacementSteps(origin, facing, buildPreviewTaskSettings());
    }

    public static boolean isPreviewInsideBrightAura() {
        BuildingPresets.Bounds b = getPreviewBounds();
        if (b == null) return false;
        return BrightAuraService.isWorkAreaCovered(ClientSettlementCache.get(), dimension, b.min(), b.max());
    }

    public static boolean handleLeftClick() {
        if (!isActive()) return false;
        ClientAreaSelectionManager.AimTarget target = resolveAimTarget();
        if (target == null) return true;
        Minecraft mc = Minecraft.getInstance();
        BlockPos chosen = isWallMode() ? target.pos() : target.pos().above(yOffset);
        if (!isInsideBrightAura(chosen)) {
            reject(mc, "Target must be inside Bright Aura!");
            return true;
        }
        originPos = chosen;
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.25F);
        }
        return true;
    }

    public static boolean handleRightClick() {
        if (!isActive()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!isWallMode()) {
            rotateFacing();
            return true;
        }
        ClientAreaSelectionManager.AimTarget target = resolveAimTarget();
        if (target == null) return true;
        if (!target.inBrightAura()) {
            reject(mc, "Wall End must be inside Bright Aura!");
            return true;
        }
        if (originPos == null) {
            originPos = target.pos();
        } else {
            wallEndPos = target.pos();
        }
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.45F);
        }
        return true;
    }

    public static boolean handleScroll(double scrollDelta, boolean shiftDown) {
        if (!isActive()) return false;
        int step = scrollDelta > 0 ? 1 : -1;
        if (isWallMode() || (preset == TaskSettings.BuildingPreset.CUSTOM_ROOM && shiftDown)) {
            int minH = preset == TaskSettings.BuildingPreset.WALL ? 1 : (buildRoomSolid ? 1 : 3);
            buildHeight = Math.max(minH, Math.min(15, buildHeight + step));
        } else {
            yOffset = Math.max(-4, Math.min(12, yOffset + step));
            if (originPos != null) {
                originPos = originPos.above(step);
            }
        }
        return true;
    }

    public static boolean confirmPlacement() {
        if (!isActive()) return false;
        Minecraft mc = Minecraft.getInstance();

        BlockPos finalOrigin = resolvePreviewOrigin();
        BlockPos finalEnd = isWallMode() ? resolvePreviewWallEnd() : null;

        if (isWallMode() && (originPos == null || finalEnd == null)) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("Set both Wall Start (LMB) and Wall End (RMB) first!"), true);
            }
            return true;
        }
        if (finalOrigin == null) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("Aim inside Bright Aura to place blueprint!"), true);
            }
            return true;
        }

        TaskSettings s = new TaskSettings();
        s.setBuildingPreset(preset);
        s.setBuildWidth(buildWidth);
        s.setBuildHeight(buildHeight);
        s.setBuildDepth(buildDepth);
        s.setBuildRoomSolid(buildRoomSolid);
        s.setBuildBlockId(buildBlockId);
        s.setWallEndPos(finalEnd);
        s.clampValues();

        BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(finalOrigin, facing, s);
        if (!BrightAuraService.isWorkAreaCovered(ClientSettlementCache.get(), dimension, bounds.min(), bounds.max())) {
            reject(mc, "Blueprint must stay completely inside Bright Aura!");
            return true;
        }

        PacketDistributor.sendToServer(C2SWorkStationActionPacket.setBlueprint(
                stationPos,
                areaId,
                finalOrigin,
                finalEnd,
                facing,
                preset.ordinal(),
                s.getBuildWidth(),
                s.getBuildHeight(),
                s.getBuildDepth(),
                s.isBuildRoomSolid(),
                s.getBuildBlockId()
        ));
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.75F, 1.2F);
        }
        clear();
        return true;
    }

    public static void cancelPlacement() {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("Blueprint placement cancelled."), true);
        }
        clear();
    }

    private static void reject(Minecraft mc, String message) {
        if (mc != null && mc.player != null) {
            mc.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.7F);
            mc.player.displayClientMessage(Component.literal(message), true);
        }
    }
}
