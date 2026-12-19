package com.greenmine.hearthling.client;

import com.greenmine.hearthling.network.C2SWorkStationActionPacket;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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

import java.util.UUID;

/**
 * Client-only state machine for selecting a Job Station's bound Work Area
 * using a detached Ghost Freecam inside the real 3D Minecraft viewport.
 *
 * Controls while active:
 * - WASD / Space / Left Shift (+ Sprint): Fly Ghost camera inside Bright Aura (real player stays still)
 * - F: Toggle Air-Lock (target mid-air plane following ghost Y movement)
 * - Left-click: Set Corner 1 (must be inside Bright Aura)
 * - Right-click: Set Corner 2 (must be inside Bright Aura)
 * - Mouse Wheel / Shift + Mouse Wheel: Adjust top / bottom Y padding (within Bright Aura)
 * - Enter: Confirm & save area bounds to server
 * - Escape: Cancel selection without opening Pause Menu
 */
public final class ClientAreaSelectionManager {
    private static final int MAX_AREA_SPAN = 64;

    public record AimTarget(BlockPos pos, boolean isAir, boolean inBrightAura, BlockPos groundBelow) {}

    private static boolean active = false;
    private static UUID areaId = null;
    private static BlockPos stationPos = null;
    private static String stationName = "";
    private static WorkAreaType stationType = WorkAreaType.FARM;
    private static String dimension = "minecraft:overworld";
    private static BlockPos corner1 = null;
    private static BlockPos corner2 = null;
    private static int extraTopY = 3;
    private static int extraBottomY = 0;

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

    private ClientAreaSelectionManager() {}

    public static void begin(UUID id, BlockPos pos, String name, WorkAreaType type, String dim,
                             BlockPos existingMin, BlockPos existingMax, boolean alreadyConfigured) {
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

        // Clean up any prior ghost session before starting a fresh one
        if (ClientBlueprintPlacementManager.isActive()) {
            ClientBlueprintPlacementManager.clear();
        }
        if (active) {
            restoreCameraAndPlayer(mc);
        }

        active = true;
        areaId = id;
        stationPos = pos != null ? pos.immutable() : BlockPos.ZERO;
        stationName = name != null ? name : "";
        stationType = type != null ? type : WorkAreaType.FARM;
        dimension = activeDim;
        extraTopY = 3;
        extraBottomY = 0;
        airLockEnabled = false;
        clearGhostInputs();

        if (alreadyConfigured && existingMin != null && existingMax != null) {
            corner1 = existingMin.immutable();
            corner2 = existingMax.immutable();
            extraTopY = 0;
            extraBottomY = 0;
        } else {
            corner1 = null;
            corner2 = null;
        }

        savedCameraType = mc.options.getCameraType();
        savedPlayerYaw = mc.player.getYRot();
        savedPlayerPitch = mc.player.getXRot();
        mc.options.setCameraType(CameraType.FIRST_PERSON);

        Vec3 candidateGhost = GhostAreaSelectionMath.computeInitialGhostPos(
                stationPos, savedPlayerYaw, mc.level.getMinBuildHeight(), mc.level.getMaxBuildHeight());
        if (!GhostAreaSelectionMath.isNearBrightAura(
                settlement, dimension, BlockPos.containing(candidateGhost), GhostAreaSelectionMath.GHOST_VIEW_MARGIN)) {
            BlockPos fallbackAnchor = BrightAuraService.isInsideBrightAura(settlement, dimension, stationPos)
                    ? stationPos
                    : BrightAuraService.findNearestSafePoint(settlement, dimension, stationPos);
            if (fallbackAnchor != null) {
                candidateGhost = new Vec3(fallbackAnchor.getX() + 0.5D, fallbackAnchor.getY() + 4.5D, fallbackAnchor.getZ() + 0.5D);
            }
        }

        ghostPos = candidateGhost;
        prevGhostPos = candidateGhost;

        Vec3 toStation = Vec3.atCenterOf(stationPos).subtract(ghostPos);
        double horiz = Math.hypot(toStation.x, toStation.z);
        float initYaw = horiz > 1.0E-4D
                ? (float) Math.toDegrees(Math.atan2(-toStation.x, toStation.z))
                : savedPlayerYaw;
        float initPitch = (float) Math.toDegrees(-Math.atan2(toStation.y, Math.max(0.1D, horiz)));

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
        mc.player.displayClientMessage(Component.literal(
                "Ghost 3D Select (Bright Aura Only): WASD/Space/Shift Fly | F Air-Lock | LMB C1 | RMB C2 | Enter Save | Esc Cancel"), true);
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
        corner1 = null;
        corner2 = null;
        extraTopY = 3;
        extraBottomY = 0;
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

    public static UUID getAreaId() { return areaId; }
    public static BlockPos getStationPos() { return stationPos; }
    public static String getStationName() { return stationName; }
    public static WorkAreaType getStationType() { return stationType; }
    public static BlockPos getCorner1() { return corner1; }
    public static BlockPos getCorner2() { return corner2; }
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
            mc.player.displayClientMessage(Component.literal("Bright Aura lost — 3D area selection cancelled."), true);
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

    public static AimTarget resolveAimTarget() {
        Minecraft mc = Minecraft.getInstance();
        if (!isActive() || mc.level == null || mc.player == null) return null;

        Vec3 eyePos = ghostEntity != null ? ghostEntity.position() : mc.player.getEyePosition();
        Vec3 lookDir = Vec3.directionFromRotation(mc.player.getXRot(), mc.player.getYRot());

        if (!airLockEnabled) {
            Vec3 end = eyePos.add(lookDir.scale(GhostAreaSelectionMath.RAYCAST_REACH));
            BlockHitResult bhr = mc.level.clip(new ClipContext(
                    eyePos, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            if (bhr.getType() == HitResult.Type.BLOCK) {
                BlockPos hitPos = bhr.getBlockPos().immutable();
                return new AimTarget(hitPos, false, isInsideBrightAura(hitPos), null);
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
        return new AimTarget(airPos, true, isInsideBrightAura(airPos), groundBelow);
    }

    public static BlockPos resolveAimedBlock() {
        AimTarget target = resolveAimTarget();
        return target != null ? target.pos() : null;
    }

    public static boolean isInsideBrightAura(BlockPos pos) {
        if (pos == null) return false;
        return BrightAuraService.isInsideBrightAura(ClientSettlementCache.get(), dimension, pos);
    }

    public static boolean isPreviewInsideBrightAura() {
        BlockPos min = getPreviewMin();
        BlockPos max = getPreviewMax();
        if (min == null || max == null) return false;
        return BrightAuraService.isWorkAreaCovered(ClientSettlementCache.get(), dimension, min, max);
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

    public static BlockPos getPreviewMin() {
        BlockPos p1 = corner1 != null ? corner1 : resolveAimedBlock();
        BlockPos p2 = corner2 != null ? corner2 : (corner1 != null ? resolveAimedBlock() : p1);
        if (p1 == null || p2 == null) return null;
        int minX = Math.min(p1.getX(), p2.getX());
        int minY = Math.min(p1.getY(), p2.getY()) - extraBottomY;
        int minZ = Math.min(p1.getZ(), p2.getZ());
        return new BlockPos(minX, minY, minZ);
    }

    public static BlockPos getPreviewMax() {
        BlockPos p1 = corner1 != null ? corner1 : resolveAimedBlock();
        BlockPos p2 = corner2 != null ? corner2 : (corner1 != null ? resolveAimedBlock() : p1);
        if (p1 == null || p2 == null) return null;
        int maxX = Math.max(p1.getX(), p2.getX());
        int maxY = Math.max(p1.getY(), p2.getY()) + extraTopY;
        int maxZ = Math.max(p1.getZ(), p2.getZ());
        return new BlockPos(maxX, maxY, maxZ);
    }

    public static boolean handleLeftClick() {
        if (!isActive()) return false;
        AimTarget target = resolveAimTarget();
        if (target == null) return true;
        Minecraft mc = Minecraft.getInstance();
        if (!target.inBrightAura()) {
            rejectOutsideBrightAura(mc, "Target must be inside Bright Aura!");
            return true;
        }
        corner1 = target.pos();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.25F);
        }
        return true;
    }

    public static boolean handleRightClick() {
        if (!isActive()) return false;
        AimTarget target = resolveAimTarget();
        if (target == null) return true;
        Minecraft mc = Minecraft.getInstance();
        if (!target.inBrightAura()) {
            rejectOutsideBrightAura(mc, "Target must be inside Bright Aura!");
            return true;
        }
        if (corner1 == null) {
            corner1 = target.pos();
        } else {
            corner2 = target.pos();
        }
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.6F, 1.45F);
        }
        return true;
    }

    public static boolean handleScroll(double scrollDelta, boolean shiftDown) {
        if (!isActive()) return false;
        int step = scrollDelta > 0 ? 1 : -1;
        int nextTop = shiftDown ? extraTopY : Math.max(0, Math.min(32, extraTopY + step));
        int nextBottom = shiftDown ? Math.max(0, Math.min(32, extraBottomY + step)) : extraBottomY;

        if (step > 0 && corner1 != null && corner2 != null) {
            BlockPos min = new BlockPos(
                    Math.min(corner1.getX(), corner2.getX()),
                    Math.min(corner1.getY(), corner2.getY()) - nextBottom,
                    Math.min(corner1.getZ(), corner2.getZ())
            );
            BlockPos max = new BlockPos(
                    Math.max(corner1.getX(), corner2.getX()),
                    Math.max(corner1.getY(), corner2.getY()) + nextTop,
                    Math.max(corner1.getZ(), corner2.getZ())
            );
            if (!BrightAuraService.isWorkAreaCovered(ClientSettlementCache.get(), dimension, min, max)) {
                rejectOutsideBrightAura(Minecraft.getInstance(), "Height limit reached: must stay inside Bright Aura!");
                return true;
            }
        }

        extraTopY = nextTop;
        extraBottomY = nextBottom;
        return true;
    }

    public static boolean confirmSelection() {
        if (!isActive()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (corner1 == null || corner2 == null) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("Set both Corner 1 (LMB) and Corner 2 (RMB) first!"), true);
            }
            return true;
        }
        BlockPos min = getPreviewMin();
        BlockPos max = getPreviewMax();
        if (min == null || max == null) return true;
        int spanX = max.getX() - min.getX() + 1;
        int spanY = max.getY() - min.getY() + 1;
        int spanZ = max.getZ() - min.getZ() + 1;
        if (spanX > MAX_AREA_SPAN || spanY > MAX_AREA_SPAN || spanZ > MAX_AREA_SPAN) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal(
                        "Area too large (" + spanX + "x" + spanY + "x" + spanZ + "). Max span is " + MAX_AREA_SPAN + " blocks."), true);
            }
            return true;
        }

        if (!BrightAuraService.isWorkAreaCovered(ClientSettlementCache.get(), dimension, min, max)) {
            rejectOutsideBrightAura(mc, "Area must be completely inside Bright Aura!");
            return true;
        }

        PacketDistributor.sendToServer(C2SWorkStationActionPacket.setAreaBounds(stationPos, areaId, min, max));
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 1.2F);
        }
        clear();
        return true;
    }

    public static void cancelSelection() {
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("Area selection cancelled."), true);
        }
        clear();
    }

    private static void rejectOutsideBrightAura(Minecraft mc, String message) {
        if (mc != null && mc.player != null) {
            mc.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.7F);
            mc.player.displayClientMessage(Component.literal(message), true);
        }
    }
}
