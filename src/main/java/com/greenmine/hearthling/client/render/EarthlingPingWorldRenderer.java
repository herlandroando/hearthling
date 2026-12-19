package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.EarthlingPingManager;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Renders a through-wall glowing vertical beacon and pulsing highlight box around pinged Earthlings.
 */
public final class EarthlingPingWorldRenderer {
    private static final float BEACON_HEIGHT = 48.0f;

    private EarthlingPingWorldRenderer() {}

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        List<EarthlingPingManager.PingEntry> pings = EarthlingPingManager.getActivePings();
        if (pings.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        EarthlingPingManager.updateCameraMatrices(poseStack.last().pose(), event.getProjectionMatrix(), camPos);

        long now = System.currentTimeMillis();
        float pulse = (float) (0.72 + 0.28 * Math.sin(now * 0.008));

        Tesselator tesselator = Tesselator.getInstance();

        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // Pass 1: Additive glowing vertical beacon columns & soft entity aura
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (EarthlingPingManager.PingEntry entry : pings) {
            float alpha = entry.computeAlpha(now);
            if (alpha <= 0.01f) continue;

            Vec3 pos = EarthlingPingManager.resolveWorldPos(mc.level, entry, partialTick);
            float rx = (float) (pos.x - camPos.x);
            float ry = (float) (pos.y - camPos.y);
            float rz = (float) (pos.z - camPos.z);

            poseStack.pushPose();
            poseStack.translate(rx, ry, rz);
            Matrix4f mat = poseStack.last().pose();

            // Outer soft cyan halo column
            emitBeaconColumn(buffer, mat, 0.30f, BEACON_HEIGHT, 0.16f, 0.90f, 0.85f, 0.22f * alpha * pulse, 0.0f);
            // Inner bright emerald-aqua core column
            emitBeaconColumn(buffer, mat, 0.11f, BEACON_HEIGHT, 0.35f, 1.00f, 0.78f, 0.52f * alpha * pulse, 0.02f * alpha);

            poseStack.popPose();
        }
        MeshData quadMesh = buffer.build();
        if (quadMesh != null) {
            BufferUploader.drawWithShader(quadMesh);
        }

        // Pass 2: Crisp pulsing outline box around the Earthling
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.lineWidth(2.5f);
        BufferBuilder lineBuf = tesselator.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);

        for (EarthlingPingManager.PingEntry entry : pings) {
            float alpha = entry.computeAlpha(now);
            if (alpha <= 0.01f) continue;

            Vec3 pos = EarthlingPingManager.resolveWorldPos(mc.level, entry, partialTick);
            float rx = (float) (pos.x - camPos.x);
            float ry = (float) (pos.y - camPos.y);
            float rz = (float) (pos.z - camPos.z);

            float expand = 0.04f + 0.06f * pulse;
            float hw = 0.44f + expand;
            float h = 1.35f + expand;

            poseStack.pushPose();
            poseStack.translate(rx, ry, rz);
            PoseStack.Pose pose = poseStack.last();

            emitLineBox(lineBuf, pose, -hw, -0.02f, -hw, hw, h, hw,
                    0.24f, 0.95f, 0.75f, 0.95f * alpha);

            poseStack.popPose();
        }
        MeshData lineMesh = lineBuf.build();
        if (lineMesh != null) {
            BufferUploader.drawWithShader(lineMesh);
        }

        RenderSystem.lineWidth(1.0f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void emitBeaconColumn(
            BufferBuilder buf, Matrix4f mat, float halfW, float height,
            float r, float g, float b, float bottomAlpha, float topAlpha
    ) {
        // North (-Z)
        quad(buf, mat, -halfW, 0, -halfW, halfW, 0, -halfW, halfW, height, -halfW, -halfW, height, -halfW, r, g, b, bottomAlpha, topAlpha);
        // South (+Z)
        quad(buf, mat, -halfW, 0, halfW, halfW, 0, halfW, halfW, height, halfW, -halfW, height, halfW, r, g, b, bottomAlpha, topAlpha);
        // West (-X)
        quad(buf, mat, -halfW, 0, -halfW, -halfW, 0, halfW, -halfW, height, halfW, -halfW, height, -halfW, r, g, b, bottomAlpha, topAlpha);
        // East (+X)
        quad(buf, mat, halfW, 0, -halfW, halfW, 0, halfW, halfW, height, halfW, halfW, height, -halfW, r, g, b, bottomAlpha, topAlpha);
    }

    private static void quad(
            BufferBuilder buf, Matrix4f mat,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4,
            float r, float g, float b, float aBot, float aTop
    ) {
        buf.addVertex(mat, x1, y1, z1).setColor(r, g, b, aBot);
        buf.addVertex(mat, x2, y2, z2).setColor(r, g, b, aBot);
        buf.addVertex(mat, x3, y3, z3).setColor(r, g, b, aTop);
        buf.addVertex(mat, x4, y4, z4).setColor(r, g, b, aTop);
    }

    private static void emitLineBox(
            BufferBuilder buf, PoseStack.Pose pose,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ,
            float r, float g, float b, float a
    ) {
        // Bottom 4 edges
        line(buf, pose, minX, minY, minZ, maxX, minY, minZ, r, g, b, a);
        line(buf, pose, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, a);
        line(buf, pose, maxX, minY, maxZ, minX, minY, maxZ, r, g, b, a);
        line(buf, pose, minX, minY, maxZ, minX, minY, minZ, r, g, b, a);
        // Top 4 edges
        line(buf, pose, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, a);
        line(buf, pose, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, a);
        line(buf, pose, maxX, maxY, maxZ, minX, maxY, maxZ, r, g, b, a);
        line(buf, pose, minX, maxY, maxZ, minX, maxY, minZ, r, g, b, a);
        // Vertical 4 edges
        line(buf, pose, minX, minY, minZ, minX, maxY, minZ, r, g, b, a);
        line(buf, pose, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, a);
        line(buf, pose, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, a);
        line(buf, pose, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, a);
    }

    private static void line(
            BufferBuilder buf, PoseStack.Pose pose,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float r, float g, float b, float a
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float nx = len > 1e-5f ? dx / len : 0.0f;
        float ny = len > 1e-5f ? dy / len : 1.0f;
        float nz = len > 1e-5f ? dz / len : 0.0f;
        buf.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        buf.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
    }
}
