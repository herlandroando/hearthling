package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.ClientAreaSelectionManager;
import com.greenmine.hearthling.client.ClientBlueprintPlacementManager;
import com.greenmine.hearthling.client.ClientSettlementCache;
import com.greenmine.hearthling.earthling.task.BuildingPresets;
import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.PlanStep;
import com.greenmine.hearthling.earthling.task.StairTaskPlanner;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;
import java.util.UUID;

/**
 * Renders in-world 3D overlays whenever the player holds a Rune Stone, Bright Torch,
 * or Hearthling Totem:
 * - Bright Aura boundary rings (64m Totem + 24m Bright Torches + ghost placement preview)
 * - Work Area 3D wireframes colored by role
 * - Active Earthling Build/Way/Stair/Quarry task boxes & Linked Chest highlights
 */
public final class BuildingPreviewRenderer {
    private BuildingPreviewRenderer() {}

    private static boolean isOverlayItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.getItem() instanceof RuneStoneItem
                || stack.is(ModItems.BRIGHT_TORCH.get())
                || stack.is(ModItems.HEARTHLING_TOTEM.get());
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        ItemStack main = mc.player.getMainHandItem();
        ItemStack off = mc.player.getOffhandItem();
        boolean selectingArea = ClientAreaSelectionManager.isActive();
        boolean placingBlueprint = ClientBlueprintPlacementManager.isActive();
        if (!selectingArea && !placingBlueprint && !isOverlayItem(main) && !isOverlayItem(off)) return;

        boolean holdingBrightTorch = main.is(ModItems.BRIGHT_TORCH.get()) || off.is(ModItems.BRIGHT_TORCH.get());

        List<EarthlingEntity> nearby = mc.level.getEntitiesOfClass(
                EarthlingEntity.class,
                mc.player.getBoundingBox().inflate(48.0),
                e -> e.isAlive() && isOwnedBy(e, mc.player.getUUID())
        );

        Vec3 camPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer quads = buffers.getBuffer(RenderType.debugQuads());
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);

        // 0b. Live Blueprint Ghost View (Wall) / Building Shadow (other presets) during placement
        if (placingBlueprint) {
            renderActiveBlueprintPlacement(mc, poseStack, quads, lines);
        }

        // 0. Live 3D In-World Area Selection preview (always visible while selecting)
        if (selectingArea) {
            BlockPos pMin = ClientAreaSelectionManager.getPreviewMin();
            BlockPos pMax = ClientAreaSelectionManager.getPreviewMax();
            int argb = ClientAreaSelectionManager.getStationType().getMapColor();
            float r = ((argb >> 16) & 0xFF) / 255.0F;
            float g = ((argb >> 8) & 0xFF) / 255.0F;
            float b = (argb & 0xFF) / 255.0F;
            if (pMin != null && pMax != null) {
                boolean insideAura = ClientAreaSelectionManager.isPreviewInsideBrightAura();
                AABB selBox = new AABB(
                        pMin.getX(), pMin.getY(), pMin.getZ(),
                        pMax.getX() + 1.0, pMax.getY() + 1.0, pMax.getZ() + 1.0
                );
                if (insideAura) {
                    LevelRenderer.renderLineBox(poseStack, lines, selBox, r, g, b, 1.0F);
                    LevelRenderer.renderLineBox(poseStack, lines, selBox.inflate(0.03), 1.0F, 1.0F, 1.0F, 0.55F);
                } else {
                    LevelRenderer.renderLineBox(poseStack, lines, selBox, 1.0F, 0.25F, 0.25F, 1.0F);
                    LevelRenderer.renderLineBox(poseStack, lines, selBox.inflate(0.03), 1.0F, 0.55F, 0.2F, 0.65F);
                }
            }

            ClientAreaSelectionManager.AimTarget aimTarget = ClientAreaSelectionManager.resolveAimTarget();
            if (aimTarget != null) {
                float tr = !aimTarget.inBrightAura() ? 1.0F : (aimTarget.isAir() ? 0.35F : 0.75F);
                float tg = !aimTarget.inBrightAura() ? 0.22F : (aimTarget.isAir() ? 0.92F : 1.0F);
                float tb = !aimTarget.inBrightAura() ? 0.22F : 1.0F;
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(aimTarget.pos()).inflate(0.025), tr, tg, tb, 1.0F);

                if (aimTarget.isAir() && aimTarget.groundBelow() != null) {
                    BlockPos ground = aimTarget.groundBelow();
                    float cx = aimTarget.pos().getX() + 0.5F;
                    float cz = aimTarget.pos().getZ() + 0.5F;
                    float topY = aimTarget.pos().getY();
                    float botY = ground.getY() + 1.0F;
                    if (topY > botY) {
                        PoseStack.Pose pose = poseStack.last();
                        lines.addVertex(pose, cx, topY, cz).setColor(tr, tg, tb, 0.75F).setNormal(pose, 0.0F, 1.0F, 0.0F);
                        lines.addVertex(pose, cx, botY, cz).setColor(tr, tg, tb, 0.75F).setNormal(pose, 0.0F, 1.0F, 0.0F);
                    }
                    AABB footprint = new AABB(
                            ground.getX() + 0.12, ground.getY() + 1.01, ground.getZ() + 0.12,
                            ground.getX() + 0.88, ground.getY() + 1.02, ground.getZ() + 0.88
                    );
                    LevelRenderer.renderLineBox(poseStack, lines, footprint, tr, tg, tb, 0.75F);
                }
            }

            BlockPos c1 = ClientAreaSelectionManager.getCorner1();
            if (c1 != null) {
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(c1).inflate(0.04), 0.25F, 1.0F, 0.45F, 1.0F);
            }
            BlockPos c2 = ClientAreaSelectionManager.getCorner2();
            if (c2 != null) {
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(c2).inflate(0.04), 1.0F, 0.85F, 0.25F, 1.0F);
            }
            BlockPos stPos = ClientAreaSelectionManager.getStationPos();
            if (stPos != null) {
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(stPos).inflate(0.05), r, g, b, 1.0F);
            }
        }

        // 1. Settlement Bright Aura Rings & Work Area 3D Wireframes
        PlayerSettlement settlement = ClientSettlementCache.get();
        String dim = mc.level.dimension().location().toString();
        double playerRingY = selectingArea
                ? ClientAreaSelectionManager.getGhostPos().y - 1.5
                : (placingBlueprint
                        ? ClientBlueprintPlacementManager.getGhostPos().y - 1.5
                        : mc.player.getY() + 0.12);
        if (settlement != null) {
            if (settlement.hasPlacedTotem() && dim.equals(settlement.getTotemDimension())) {
                BlockPos tp = settlement.getTotemPos();
                renderHorizontalCircle(poseStack, lines, tp.getX() + 0.5, tp.getY() + 0.15, tp.getZ() + 0.5,
                        BrightAuraService.TOTEM_AURA_RADIUS, 72, 0.72F, 0.42F, 1.0F, 0.85F);
                if (Math.abs(playerRingY - (tp.getY() + 0.15)) > 3.0) {
                    renderHorizontalCircle(poseStack, lines, tp.getX() + 0.5, playerRingY, tp.getZ() + 0.5,
                            BrightAuraService.TOTEM_AURA_RADIUS, 72, 0.72F, 0.42F, 1.0F, 0.42F);
                }
            }

            for (BrightTorchRecord torch : settlement.getBrightTorches()) {
                if (torch.isDestroyed() || !dim.equals(torch.getDimension())) continue;
                BlockPos bp = torch.getPos();
                int effRadius = torch.getEffectiveRadius();
                boolean lowFuel = torch.getHp() <= torch.getMaxHp() * 0.5f;
                float rCol = lowFuel ? 1.0F : 1.0F;
                float gCol = lowFuel ? 0.45F : 0.78F;
                float bCol = lowFuel ? 0.18F : 0.25F;
                renderHorizontalCircle(poseStack, lines, bp.getX() + 0.5, bp.getY() + 0.15, bp.getZ() + 0.5,
                        effRadius, 48, rCol, gCol, bCol, 0.80F);
                if (Math.abs(playerRingY - (bp.getY() + 0.15)) > 3.0 && bp.distSqr(mc.player.blockPosition()) <= 64.0 * 64.0) {
                    renderHorizontalCircle(poseStack, lines, bp.getX() + 0.5, playerRingY, bp.getZ() + 0.5,
                            effRadius, 48, rCol, gCol, bCol, 0.35F);
                }
            }

            for (WorkArea area : settlement.getWorkAreas()) {
                if (!dim.equals(area.getDimension())) continue;
                if (area.getType() == WorkAreaType.BUILDING) {
                    if (area.isBlueprintConfigured() && !area.isBlueprintCompleted() && area.getBlueprintOrigin() != null) {
                        TaskSettings bpSettings = area.createBlueprintTaskSettings();
                        List<PlanStep> steps = BuildingPresets.generatePlacementSteps(
                                area.getBlueprintOrigin(), area.getBlueprintFacing(), bpSettings);
                        BuildingPresets.Bounds bounds = BuildingPresets.computeBounds(
                                area.getBlueprintOrigin(), area.getBlueprintFacing(), bpSettings);
                        boolean isWall = bpSettings.getBuildingPreset() == TaskSettings.BuildingPreset.WALL;
                        renderBlueprintGeometry(
                                mc, poseStack, quads, lines,
                                steps, bounds, area.getBlueprintOrigin(), area.getBlueprintFacing(),
                                isWall, true, true
                        );
                    }
                    continue;
                }
                int argb = area.getType().getMapColor();
                float r = ((argb >> 16) & 0xFF) / 255.0F;
                float g = ((argb >> 8) & 0xFF) / 255.0F;
                float b = (argb & 0xFF) / 255.0F;
                AABB box = new AABB(
                        area.getMinPos().getX(), area.getMinPos().getY(), area.getMinPos().getZ(),
                        area.getMaxPos().getX() + 1.0, area.getMaxPos().getY() + 1.0, area.getMaxPos().getZ() + 1.0
                );
                LevelRenderer.renderLineBox(poseStack, lines, box, r, g, b, 0.82F);
            }
        }

        // 2. Live ghost 24m Bright Aura preview when aiming with Bright Torch (+ mobile ring if offhand)
        if (holdingBrightTorch) {
            if (mc.hitResult instanceof BlockHitResult bhr && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                BlockPos placePos = bhr.getBlockPos().relative(bhr.getDirection());
                renderHorizontalCircle(poseStack, lines, placePos.getX() + 0.5, placePos.getY() + 0.15, placePos.getZ() + 0.5,
                        BrightAuraService.BRIGHT_TORCH_RADIUS, 48, 0.35F, 0.95F, 0.85F, 0.85F);
                LevelRenderer.renderLineBox(poseStack, lines, new AABB(placePos).inflate(0.01), 0.35F, 0.95F, 0.85F, 0.85F);
            }
            if (off.is(ModItems.BRIGHT_TORCH.get())) {
                renderHorizontalCircle(poseStack, lines, mc.player.getX(), playerRingY, mc.player.getZ(),
                        EarthlingServerConfig.getMobileBrightTorchRadius(), 36, 0.45F, 0.92F, 1.0F, 0.55F);
            }
        }

        // 3. Nearby Earthling task previews & linked chest highlights
        for (EarthlingEntity e : nearby) {
            TaskSettings settings = e.getClientSyncedTaskSettings();
            EarthlingTaskMode mode = e.getActiveTaskMode();
            if (mode != EarthlingTaskMode.IDLE_FOLLOW && mode != EarthlingTaskMode.BUILD) {
                BlockPos origin = e.getWorkOrigin();
                if (!origin.equals(BlockPos.ZERO)) {
                    Direction dir = e.getWorkDirection();
                    AABB box = computePreviewBox(origin, dir, mode, settings);
                    if (box != null) {
                        LevelRenderer.renderLineBox(poseStack, lines, box, 0.15F, 0.85F, 1.0F, 0.85F);
                    }
                }
            }

            BlockPos chest = e.getLinkedChestPos();
            if (chest != null) {
                AABB chestBox = new AABB(chest).inflate(0.02);
                LevelRenderer.renderLineBox(poseStack, lines, chestBox, 1.0F, 0.82F, 0.25F, 0.9F);
            }
        }

        poseStack.popPose();
        buffers.endBatch(RenderType.debugQuads());
        buffers.endBatch(RenderType.lines());
    }

    private static void renderActiveBlueprintPlacement(
            Minecraft mc,
            PoseStack poseStack,
            VertexConsumer quads,
            VertexConsumer lines
    ) {
        ClientAreaSelectionManager.AimTarget aim = ClientBlueprintPlacementManager.resolveAimTarget();
        if (aim != null) {
            float tr = !aim.inBrightAura() ? 1.0F : 0.35F;
            float tg = !aim.inBrightAura() ? 0.22F : 0.92F;
            float tb = !aim.inBrightAura() ? 0.22F : 1.0F;
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(aim.pos()).inflate(0.025), tr, tg, tb, 1.0F);

            if (aim.isAir() && aim.groundBelow() != null) {
                BlockPos ground = aim.groundBelow();
                float cx = aim.pos().getX() + 0.5F;
                float cz = aim.pos().getZ() + 0.5F;
                float topY = aim.pos().getY();
                float botY = ground.getY() + 1.0F;
                if (topY > botY) {
                    PoseStack.Pose pose = poseStack.last();
                    lines.addVertex(pose, cx, topY, cz).setColor(tr, tg, tb, 0.75F).setNormal(pose, 0.0F, 1.0F, 0.0F);
                    lines.addVertex(pose, cx, botY, cz).setColor(tr, tg, tb, 0.75F).setNormal(pose, 0.0F, 1.0F, 0.0F);
                }
            }
        }

        BlockPos start = ClientBlueprintPlacementManager.getOriginPos();
        if (start != null) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(start).inflate(0.045), 0.25F, 1.0F, 0.55F, 1.0F);
        }
        BlockPos end = ClientBlueprintPlacementManager.getWallEndPos();
        if (end != null) {
            LevelRenderer.renderLineBox(poseStack, lines, new AABB(end).inflate(0.045), 1.0F, 0.85F, 0.25F, 1.0F);
        }

        BlockPos previewOrigin = ClientBlueprintPlacementManager.resolvePreviewOrigin();
        BuildingPresets.Bounds bounds = ClientBlueprintPlacementManager.getPreviewBounds();
        List<PlanStep> steps = ClientBlueprintPlacementManager.getPreviewSteps();
        if (previewOrigin == null || bounds == null || steps.isEmpty()) return;

        boolean valid = ClientBlueprintPlacementManager.isPreviewInsideBrightAura();
        renderBlueprintGeometry(
                mc,
                poseStack,
                quads,
                lines,
                steps,
                bounds,
                previewOrigin,
                ClientBlueprintPlacementManager.getFacing(),
                ClientBlueprintPlacementManager.isWallMode(),
                valid,
                false
        );
    }

    private static void renderBlueprintGeometry(
            Minecraft mc,
            PoseStack poseStack,
            VertexConsumer quads,
            VertexConsumer lines,
            List<PlanStep> steps,
            BuildingPresets.Bounds bounds,
            BlockPos origin,
            Direction facing,
            boolean isWall,
            boolean validAura,
            boolean skipAlreadyBuilt
    ) {
        PoseStack.Pose pose = poseStack.last();

        if (!isWall && bounds != null) {
            // Ground footprint shadow pad for non-wall buildings
            float sx0 = bounds.min().getX();
            float sx1 = bounds.max().getX() + 1.0F;
            float sz0 = bounds.min().getZ();
            float sz1 = bounds.max().getZ() + 1.0F;
            float sy = bounds.min().getY() + 0.02F;
            float pr = validAura ? 0.04F : 0.45F;
            float pg = validAura ? 0.05F : 0.06F;
            float pb = validAura ? 0.11F : 0.08F;
            emitUpQuad(pose, quads, sx0, sy, sz0, sx1, sz1, pr, pg, pb, 0.44F);

            AABB outer = new AABB(
                    bounds.min().getX(), bounds.min().getY(), bounds.min().getZ(),
                    bounds.max().getX() + 1.0, bounds.max().getY() + 1.0, bounds.max().getZ() + 1.0
            );
            if (validAura) {
                LevelRenderer.renderLineBox(poseStack, lines, outer, 0.72F, 0.52F, 1.0F, 0.55F);
            } else {
                LevelRenderer.renderLineBox(poseStack, lines, outer, 1.0F, 0.25F, 0.25F, 0.90F);
            }

            // Front facing indicator arrow in front of origin
            if (!skipAlreadyBuilt && origin != null && facing != null) {
                float ox = origin.getX() + 0.5F;
                float oy = bounds.min().getY() + 0.15F;
                float oz = origin.getZ() + 0.5F;
                float fx = ox - facing.getStepX() * 1.15F;
                float fz = oz - facing.getStepZ() * 1.15F;
                lines.addVertex(pose, fx, oy, fz).setColor(0.35F, 0.95F, 1.0F, 0.95F).setNormal(pose, 0.0F, 1.0F, 0.0F);
                lines.addVertex(pose, ox, oy, oz).setColor(0.35F, 0.95F, 1.0F, 0.95F).setNormal(pose, 0.0F, 1.0F, 0.0F);
            }
        }

        int outlinedBlocks = 0;
        for (PlanStep step : steps) {
            BlockPos bp = step.pos();
            if (skipAlreadyBuilt && mc.level != null && mc.level.isLoaded(bp)) {
                BlockState existing = mc.level.getBlockState(bp);
                if (!existing.isAir() && !existing.canBeReplaced()) {
                    continue;
                }
            }

            if (isWall) {
                // Wall: bright translucent Ghost View blocks + crisp block grid edges
                float r = validAura ? 0.28F : 1.0F;
                float g = validAura ? 0.86F : 0.22F;
                float b = validAura ? 1.00F : 0.22F;
                emitFilledCube(pose, quads,
                        bp.getX() + 0.02F, bp.getY() + 0.02F, bp.getZ() + 0.02F,
                        bp.getX() + 0.98F, bp.getY() + 0.98F, bp.getZ() + 0.98F,
                        r, g, b, 0.34F);
                if (outlinedBlocks < 360) {
                    LevelRenderer.renderLineBox(poseStack, lines, new AABB(bp).deflate(0.015),
                            validAura ? 0.55F : 1.0F, validAura ? 0.95F : 0.35F, validAura ? 1.0F : 0.35F, 0.78F);
                    outlinedBlocks++;
                }
            } else if (step.materialHint() == PlanStep.MaterialHint.TORCH) {
                emitFilledCube(pose, quads,
                        bp.getX() + 0.38F, bp.getY() + 0.05F, bp.getZ() + 0.38F,
                        bp.getX() + 0.62F, bp.getY() + 0.65F, bp.getZ() + 0.62F,
                        validAura ? 1.0F : 1.0F, validAura ? 0.78F : 0.25F, validAura ? 0.22F : 0.25F, 0.58F);
            } else if (step.materialHint() == PlanStep.MaterialHint.GLASS) {
                emitFilledCube(pose, quads,
                        bp.getX() + 0.03F, bp.getY() + 0.03F, bp.getZ() + 0.03F,
                        bp.getX() + 0.97F, bp.getY() + 0.97F, bp.getZ() + 0.97F,
                        validAura ? 0.36F : 0.95F, validAura ? 0.52F : 0.25F, validAura ? 0.68F : 0.25F, 0.26F);
            } else {
                // Other structures: dark translucent 3D Building Shadow silhouette
                float r = validAura ? 0.08F : 0.85F;
                float g = validAura ? 0.10F : 0.18F;
                float b = validAura ? 0.19F : 0.18F;
                emitFilledCube(pose, quads,
                        bp.getX() + 0.02F, bp.getY() + 0.02F, bp.getZ() + 0.02F,
                        bp.getX() + 0.98F, bp.getY() + 0.98F, bp.getZ() + 0.98F,
                        r, g, b, 0.46F);
            }
        }
    }

    private static void emitUpQuad(
            PoseStack.Pose pose,
            VertexConsumer quads,
            float x0, float y, float z0, float x1, float z1,
            float r, float g, float b, float a
    ) {
        quads.addVertex(pose, x0, y, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y, z0).setColor(r, g, b, a);
    }

    private static void emitFilledCube(
            PoseStack.Pose pose,
            VertexConsumer quads,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float r, float g, float b, float a
    ) {
        // Bottom (-Y)
        quads.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y0, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y0, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y0, z1).setColor(r, g, b, a);
        // Top (+Y)
        quads.addVertex(pose, x0, y1, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y1, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z0).setColor(r, g, b, a);
        // North (-Z)
        quads.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y1, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y0, z0).setColor(r, g, b, a);
        // South (+Z)
        quads.addVertex(pose, x0, y0, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y0, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y1, z1).setColor(r, g, b, a);
        // West (-X)
        quads.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y0, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y1, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x0, y1, z0).setColor(r, g, b, a);
        // East (+X)
        quads.addVertex(pose, x1, y0, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z0).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        quads.addVertex(pose, x1, y0, z1).setColor(r, g, b, a);
    }

    private static void renderHorizontalCircle(
            PoseStack poseStack,
            VertexConsumer lines,
            double cx,
            double cy,
            double cz,
            double radius,
            int segments,
            float r,
            float g,
            float b,
            float a
    ) {
        PoseStack.Pose pose = poseStack.last();
        double step = (Math.PI * 2.0) / segments;
        for (int i = 0; i < segments; i++) {
            double a1 = i * step;
            double a2 = (i + 1) * step;
            float x1 = (float) (cx + Math.cos(a1) * radius);
            float z1 = (float) (cz + Math.sin(a1) * radius);
            float x2 = (float) (cx + Math.cos(a2) * radius);
            float z2 = (float) (cz + Math.sin(a2) * radius);
            float dx = x2 - x1;
            float dz = z2 - z1;
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            float nx = len > 1e-5f ? dx / len : 1.0f;
            float nz = len > 1e-5f ? dz / len : 0.0f;
            lines.addVertex(pose, x1, (float) cy, z1).setColor(r, g, b, a).setNormal(pose, nx, 0.0f, nz);
            lines.addVertex(pose, x2, (float) cy, z2).setColor(r, g, b, a).setNormal(pose, nx, 0.0f, nz);
        }
    }

    private static boolean isOwnedBy(EarthlingEntity entity, UUID playerUuid) {
        UUID owner = entity.getOwnerUuid();
        return owner == null || owner.equals(playerUuid);
    }

    private static AABB computePreviewBox(BlockPos origin, Direction dir, EarthlingTaskMode mode, TaskSettings s) {
        Direction forward = dir.getAxis().isHorizontal() ? dir : Direction.NORTH;
        Direction right = forward.getClockWise();

        return switch (mode) {
            case BUILD -> {
                BuildingPresets.Bounds b = BuildingPresets.computeBounds(origin, forward, s);
                yield new AABB(b.min().getX(), b.min().getY(), b.min().getZ(),
                        b.max().getX() + 1.0, b.max().getY() + 1.0, b.max().getZ() + 1.0);
            }
            case MAKE_WAY -> {
                if (s.getWayMode() == TaskSettings.WayMode.POINT_TO_POINT && s.hasSecondaryPoint()) {
                    BlockPos end = new BlockPos(s.getSecondaryX(), s.getSecondaryY(), s.getSecondaryZ());
                    yield new AABB(
                            Math.min(origin.getX(), end.getX()), Math.min(origin.getY(), end.getY()), Math.min(origin.getZ(), end.getZ()),
                            Math.max(origin.getX(), end.getX()) + 1.0, Math.max(origin.getY(), end.getY()) + s.getWayHeight(), Math.max(origin.getZ(), end.getZ()) + 1.0
                    );
                }
                int w = s.getWayWidth();
                int h = s.getWayHeight();
                int len = s.getWayLength();
                int minLat = -(w - 1) / 2;
                int maxLat = minLat + w - 1;
                BlockPos c1 = origin.relative(right, minLat);
                BlockPos c2 = origin.relative(right, maxLat).relative(forward, len - 1).above(h - 1);
                yield enclose(c1, c2);
            }
            case MAKE_STAIR -> {
                int steps = StairTaskPlanner.computeStepCount(origin, s);
                int w = s.getStairWidth();
                boolean up = s.getStairDirection() == TaskSettings.StairDirection.UP;
                int minLat = -(w - 1) / 2;
                int maxLat = minLat + w - 1;
                BlockPos c1 = origin.relative(right, minLat).above(up ? 0 : -(steps - 1));
                BlockPos c2 = origin.relative(right, maxLat).relative(forward, steps - 1)
                        .above((up ? (steps - 1) : 0) + StairTaskPlanner.HEADROOM_BLOCKS);
                yield enclose(c1, c2);
            }
            case MINE -> {
                if (s.getMineMode() == TaskSettings.MineMode.QUARRY_BOX) {
                    int w = s.getQuarryWidth();
                    int minLat = -(w - 1) / 2;
                    int maxLat = minLat + w - 1;
                    BlockPos c1 = origin.relative(right, minLat);
                    BlockPos c2 = origin.relative(right, maxLat).relative(forward, s.getQuarryDepth() - 1).above(s.getQuarryHeight() - 1);
                    yield enclose(c1, c2);
                }
                int r = Math.min(24, s.getMineRadius());
                yield new AABB(origin).inflate(r, 4.0, r);
            }
            default -> null;
        };
    }

    private static AABB enclose(BlockPos a, BlockPos b) {
        return new AABB(
                Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()) + 1.0, Math.max(a.getY(), b.getY()) + 1.0, Math.max(a.getZ(), b.getZ()) + 1.0
        );
    }
}
