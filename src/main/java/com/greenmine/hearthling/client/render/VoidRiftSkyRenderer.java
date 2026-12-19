package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientVoidPalaceState;
import com.greenmine.hearthling.client.ClientVoidPalaceState.PalaceVisualEntry;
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
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;

/**
 * Renders the dimensional Void Crack sky-rift backdrop behind and above active Void Palaces:
 * - Multi-layer GLSL parallax cosmic void & swirling nebula tear (rendered after translucent/clouds
 *   with depthTest ON and depthMask OFF so solid Citadel towers silhouette cleanly in front)
 * - 3D branching sky-crack lightning veins that fracture outward over the 10-second ritual
 * - Volumetric light beams & hovering fractured obsidian/deepslate debris chunks
 * - Local twilight violet fog tinting and ambient/ritual void particles
 */
public final class VoidRiftSkyRenderer {
    private static final ResourceLocation NEBULA_TEX =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/effect/void_nebula_layer.png");
    private static final ResourceLocation STARS_TEX =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/effect/void_stars_layer.png");

    private static final double MAX_RENDER_RANGE_SQ = 230.0 * 230.0;
    private static final int RIFT_SEGMENTS = 32;
    private static final int VEIN_COUNT = 14;
    private static final int SHARD_COUNT = 20;

    @Nullable
    private static ShaderInstance voidRiftShader;

    private VoidRiftSkyRenderer() {}

    @Nullable
    public static ShaderInstance getVoidRiftShader() {
        return voidRiftShader;
    }

    public static ResourceLocation getNebulaTexture() {
        return NEBULA_TEX;
    }

    public static ResourceLocation getStarsTexture() {
        return STARS_TEX;
    }

    public static void onRegisterShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_rift_parallax"),
                            DefaultVertexFormat.POSITION_TEX_COLOR
                    ),
                    instance -> voidRiftShader = instance
            );
        } catch (IOException e) {
            throw new RuntimeException("Failed to register Hearthling void_rift_parallax shader", e);
        }
    }

    public static void onClientTick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        List<PalaceVisualEntry> palaces = ClientVoidPalaceState.getActivePalaces();
        if (palaces.isEmpty()) return;

        long gameTime = mc.level.getGameTime();
        RandomSource rand = mc.level.random;
        Vec3 playerPos = mc.player.position();

        for (PalaceVisualEntry entry : palaces) {
            double distSq = playerPos.distanceToSqr(
                    entry.palaceCenter().getX() + 0.5,
                    entry.palaceCenter().getY(),
                    entry.palaceCenter().getZ() + 0.5
            );
            if (distSq > 170.0 * 170.0) continue;

            float open = ClientVoidPalaceState.computeOpenProgress(entry, gameTime, 0.0F);
            float collapse = ClientVoidPalaceState.computeCollapseMultiplier(entry, gameTime, 0.0F);

            if (!entry.ritualComplete()) {
                for (int i = 0; i < 6; i++) {
                    double ang = rand.nextDouble() * Math.PI * 2.0;
                    double rad = 2.0 + rand.nextDouble() * 7.5;
                    mc.level.addParticle(
                            i % 2 == 0 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.WITCH,
                            entry.riftBase().getX() + 0.5 + Math.cos(ang) * rad,
                            entry.riftBase().getY() + 0.6 + rand.nextDouble() * 2.2,
                            entry.riftBase().getZ() + 0.5 + Math.sin(ang) * rad,
                            0.0, 0.06 + rand.nextDouble() * 0.08, 0.0
                    );
                }
                if (open > 0.35F) {
                    float stairProgress = Mth.clamp((open - 0.35F) / 0.40F, 0.0F, 1.0F);
                    double frontierDist = 4.0 + stairProgress * 38.0;
                    double frontierY = entry.riftBase().getY() + 1.0 + stairProgress * 32.0;
                    double fx = entry.riftBase().getX() + 0.5 + entry.forward().getStepX() * frontierDist;
                    double fz = entry.riftBase().getZ() + 0.5 + entry.forward().getStepZ() * frontierDist;
                    for (int i = 0; i < 4; i++) {
                        mc.level.addParticle(ParticleTypes.ENCHANT,
                                fx + (rand.nextDouble() - 0.5) * 5.0,
                                frontierY + rand.nextDouble() * 2.5,
                                fz + (rand.nextDouble() - 0.5) * 5.0,
                                0.0, 0.12, 0.0);
                    }
                }
            } else if (mc.player.tickCount % 2 == 0 && collapse > 0.25F) {
                double sx = entry.skyRiftAnchor().getX() + 0.5 + (rand.nextDouble() - 0.5) * 38.0;
                double sy = entry.skyRiftAnchor().getY() + (rand.nextDouble() - 0.5) * 18.0;
                double sz = entry.skyRiftAnchor().getZ() + 0.5 + (rand.nextDouble() - 0.5) * 38.0;
                mc.level.addParticle(
                        rand.nextInt(3) == 0 ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL,
                        sx, sy, sz, 0.0, -0.04, 0.0
                );
            }
        }
    }

    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float weight = computeLocalVoidAtmosphereWeight(mc, (float) event.getPartialTick());
        if (weight <= 0.005F) return;

        float r = Mth.lerp(weight, event.getRed(), 0.12F);
        float g = Mth.lerp(weight, event.getGreen(), 0.04F);
        float b = Mth.lerp(weight, event.getBlue(), 0.24F);
        event.setRed(r);
        event.setGreen(g);
        event.setBlue(b);
    }

    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float weight = computeLocalVoidAtmosphereWeight(mc, (float) event.getPartialTick());
        if (weight <= 0.05F) return;
        float far = event.getFarPlaneDistance();
        float targetNear = Math.min(event.getNearPlaneDistance(), far * 0.18F);
        event.setNearPlaneDistance(Mth.lerp(weight * 0.45F, event.getNearPlaneDistance(), targetNear));
        event.setCanceled(true);
    }

    private static float computeLocalVoidAtmosphereWeight(Minecraft mc, float partialTick) {
        List<PalaceVisualEntry> palaces = ClientVoidPalaceState.getActivePalaces();
        if (palaces.isEmpty()) return 0.0F;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        long gameTime = mc.level.getGameTime();
        float best = 0.0F;
        for (PalaceVisualEntry entry : palaces) {
            double distSq = cam.distanceToSqr(
                    entry.palaceCenter().getX() + 0.5,
                    entry.palaceCenter().getY(),
                    entry.palaceCenter().getZ() + 0.5
            );
            if (distSq > 160.0 * 160.0) continue;
            float distFade = (float) Mth.clamp(1.0 - Math.sqrt(distSq) / 160.0, 0.0, 1.0);
            float open = ClientVoidPalaceState.computeOpenProgress(entry, gameTime, partialTick);
            float collapse = ClientVoidPalaceState.computeCollapseMultiplier(entry, gameTime, partialTick);
            best = Math.max(best, distFade * (0.30F + 0.70F * open) * collapse * 0.65F);
        }
        return best;
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        List<PalaceVisualEntry> palaces = ClientVoidPalaceState.getActivePalaces();
        if (palaces.isEmpty()) return;

        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long gameTime = mc.level.getGameTime();
        float timeSec = (gameTime + partialTick) / 20.0F;
        PoseStack poseStack = event.getPoseStack();

        for (PalaceVisualEntry entry : palaces) {
            double distSq = camPos.distanceToSqr(
                    entry.skyRiftAnchor().getX() + 0.5,
                    entry.skyRiftAnchor().getY() + 0.5,
                    entry.skyRiftAnchor().getZ() + 0.5
            );
            if (distSq > MAX_RENDER_RANGE_SQ) continue;

            float open = ClientVoidPalaceState.computeOpenProgress(entry, gameTime, partialTick);
            float collapse = ClientVoidPalaceState.computeCollapseMultiplier(entry, gameTime, partialTick);
            if (collapse <= 0.01F) continue;

            RiftBasis basis = buildRiftBasis(entry, camPos);

            // Render in order: 1) Parallax void tear, 2) Branching lightning veins,
            // 3) Volumetric light rays, 4) Hovering 3D fractured stone chunks.
            // Depth test stays ON so solid Citadel towers/spires occlude the sky rift behind them!
            renderParallaxRiftTear(poseStack, basis, open, collapse);
            renderBranchingCrackVeins(poseStack, basis, open, collapse, timeSec);
            renderVolumetricLightRays(poseStack, basis, open, collapse, timeSec);
            renderHoveringRockShards(poseStack, basis, open, collapse, timeSec);
        }
    }

    private record RiftBasis(Vec3 centerRelCam, Vector3f right, Vector3f up, Vector3f normal, long seed) {}

    private static RiftBasis buildRiftBasis(PalaceVisualEntry entry, Vec3 camPos) {
        Vec3 anchor = new Vec3(
                entry.skyRiftAnchor().getX() + 0.5,
                entry.skyRiftAnchor().getY() + 4.0,
                entry.skyRiftAnchor().getZ() + 0.5
        );
        Vec3 toCam = camPos.subtract(anchor);
        // Orient horizontal facing smoothly toward the viewer (with fallback to forward.getOpposite())
        double horizLen = Math.sqrt(toCam.x * toCam.x + toCam.z * toCam.z);
        Vector3f flatNormal;
        if (horizLen > 2.0) {
            flatNormal = new Vector3f((float) (toCam.x / horizLen), 0.0F, (float) (toCam.z / horizLen));
        } else {
            var toPlayer = entry.forward().getOpposite();
            flatNormal = new Vector3f(toPlayer.getStepX(), 0.0F, toPlayer.getStepZ()).normalize();
        }
        // Tilt downward ~16 deg so the breach looms down over the Citadel & stairs
        Vector3f normal = new Vector3f(flatNormal.x * 0.961F, -0.276F, flatNormal.z * 0.961F).normalize();
        Vector3f worldUp = new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f right = new Vector3f(worldUp).cross(normal).normalize();
        Vector3f up = new Vector3f(normal).cross(right).normalize();

        return new RiftBasis(anchor.subtract(camPos), right, up, normal, entry.riftBase().asLong());
    }

    private static void renderParallaxRiftTear(
            PoseStack poseStack,
            RiftBasis basis,
            float open,
            float collapse
    ) {
        float widthScale = Mth.clamp(0.28F + 0.72F * smoothStep(0.04F, 0.92F, open), 0.12F, 1.0F);
        float heightScale = Mth.clamp(0.08F + 0.92F * smoothStep(0.18F, 0.98F, open), 0.05F, 1.0F);
        float shrink = 0.25F + 0.75F * collapse;
        widthScale *= shrink;
        heightScale *= shrink;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        ShaderInstance shader = voidRiftShader;
        if (shader != null) {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, NEBULA_TEX);
            RenderSystem.setShaderTexture(1, STARS_TEX);

            var uCenter = shader.getUniform("RiftCenter");
            if (uCenter != null) {
                uCenter.set((float) basis.centerRelCam.x, (float) basis.centerRelCam.y, (float) basis.centerRelCam.z);
            }
            var uRight = shader.getUniform("RiftRight");
            if (uRight != null) uRight.set(basis.right.x, basis.right.y, basis.right.z);
            var uUp = shader.getUniform("RiftUp");
            if (uUp != null) uUp.set(basis.up.x, basis.up.y, basis.up.z);
            var uNorm = shader.getUniform("RiftNormal");
            if (uNorm != null) uNorm.set(basis.normal.x, basis.normal.y, basis.normal.z);
            var uState = shader.getUniform("RiftState");
            if (uState != null) uState.set(open, collapse);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, NEBULA_TEX);
        }

        Matrix4f mat = poseStack.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);

        Vector3f[] innerPts = new Vector3f[RIFT_SEGMENTS];
        Vector3f[] midPts = new Vector3f[RIFT_SEGMENTS];
        Vector3f[] outerPts = new Vector3f[RIFT_SEGMENTS];

        for (int i = 0; i < RIFT_SEGMENTS; i++) {
            float angle = (float) ((Math.PI * 2.0 * i) / RIFT_SEGMENTS);
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            float notch = 0.72F + 0.28F * Mth.sin(angle * 5.0F + 0.6F)
                    + 0.16F * Mth.cos(angle * 9.0F - 1.1F);
            float archLift = (cos * cos) * 4.5F;
            float rx = 38.0F * notch * widthScale;
            float ry = 22.0F * notch * heightScale;

            float lx = cos * rx;
            float ly = sin * ry + archLift;

            innerPts[i] = offsetPoint(basis, lx * 0.58F, ly * 0.58F, 0.0F);
            midPts[i] = offsetPoint(basis, lx * 0.88F, ly * 0.88F, 0.0F);
            outerPts[i] = offsetPoint(basis, lx * 1.16F, ly * 1.16F, 0.0F);
        }

        Vector3f center = new Vector3f(
                (float) basis.centerRelCam.x,
                (float) basis.centerRelCam.y,
                (float) basis.centerRelCam.z
        );

        for (int i = 0; i < RIFT_SEGMENTS; i++) {
            int next = (i + 1) % RIFT_SEGMENTS;

            emitTri(buf, mat,
                    center, 0.5F, 0.5F, 0.2F, 0.2F, 0.4F, 1.0F,
                    innerPts[i], 0.8F, 0.5F, 0.55F, 0.25F, 0.75F, 1.0F,
                    innerPts[next], 0.8F, 0.8F, 0.55F, 0.25F, 0.75F, 1.0F);

            emitQuadAsTris(buf, mat,
                    innerPts[i], 0.55F, 0.25F, 0.75F, 1.0F,
                    innerPts[next], 0.55F, 0.25F, 0.75F, 1.0F,
                    midPts[next], 1.00F, 0.55F, 1.0F, 0.65F,
                    midPts[i], 1.00F, 0.55F, 1.0F, 0.65F);

            emitQuadAsTris(buf, mat,
                    midPts[i], 1.00F, 0.55F, 1.0F, 0.65F,
                    midPts[next], 1.00F, 0.55F, 1.0F, 0.65F,
                    outerPts[next], 1.00F, 0.55F, 1.0F, 0.0F,
                    outerPts[i], 1.00F, 0.55F, 1.0F, 0.0F);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void renderBranchingCrackVeins(
            PoseStack poseStack,
            RiftBasis basis,
            float open,
            float collapse,
            float timeSec
    ) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float[] branchAngles = {
                -0.14F, 0.14F, 0.42F, 0.85F, 1.32F, 1.75F, 2.22F,
                2.68F, 3.00F, 3.26F, 3.65F, -0.52F, -1.55F, -2.58F
        };

        for (int b = 0; b < VEIN_COUNT; b++) {
            float reveal = Mth.clamp(open * 1.65F - (b % 4) * 0.09F, 0.0F, 1.0F);
            if (reveal <= 0.02F) continue;

            float baseAngle = branchAngles[b];
            float totalLen = (28.0F + (b % 3) * 11.0F) * reveal * (0.35F + 0.65F * collapse);
            float pulse = (0.82F + 0.18F * Mth.sin(timeSec * 3.1F + b * 1.7F)) * collapse;

            int segments = 7;
            Vector3f[] spine = new Vector3f[segments + 1];
            float px = Mth.cos(baseAngle) * 10.5F * reveal;
            float py = Mth.sin(baseAngle) * 6.0F * reveal;
            spine[0] = offsetPoint(basis, px, py, 0.45F);
            float curAngle = baseAngle;
            float segStep = totalLen / segments;

            for (int s = 1; s <= segments; s++) {
                float kink = Mth.sin(b * 7.3F + s * 2.9F) * 0.32F;
                curAngle += kink;
                px += Mth.cos(curAngle) * segStep;
                py += Mth.sin(curAngle) * segStep * 0.72F;
                spine[s] = offsetPoint(basis, px, py, 0.45F);

                if (s == 3 || s == 5) {
                    float forkAng = curAngle + (b % 2 == 0 ? 0.56F : -0.56F);
                    float fx1 = px + Mth.cos(forkAng) * (segStep * 1.55F);
                    float fy1 = py + Mth.sin(forkAng) * (segStep * 1.15F);
                    Vector3f fp1 = offsetPoint(basis, fx1, fy1, 0.45F);
                    float forkW = (1.0F - (s / (float) segments)) * 1.15F;
                    emitTaperedChain(buf, mat, basis, new Vector3f[]{spine[s], fp1}, forkW * 1.8F,
                            0.84F, 0.32F, 1.00F, 0.60F * pulse);
                    emitTaperedChain(buf, mat, basis, new Vector3f[]{spine[s], fp1}, forkW * 0.55F,
                            1.00F, 0.90F, 1.00F, 0.92F * pulse);
                }
            }

            // Continuous joined crack chain tapering smoothly to a razor-sharp tip (0.0 width at end)
            emitTaperedChain(buf, mat, basis, spine, 2.55F,
                    0.80F, 0.24F, 1.00F, 0.52F * pulse);
            emitTaperedChain(buf, mat, basis, spine, 0.85F,
                    1.00F, 0.88F, 1.00F, 0.94F * pulse);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void renderHoveringRockShards(
            PoseStack poseStack,
            RiftBasis basis,
            float open,
            float collapse,
            float timeSec
    ) {
        float scaleFactor = smoothStep(0.14F, 0.90F, open) * collapse;
        if (scaleFactor <= 0.05F) return;

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int i = 0; i < SHARD_COUNT; i++) {
            float angle = (float) ((Math.PI * 2.0 * i) / SHARD_COUNT) + 0.18F * (i % 3);
            float radial = (25.0F + (i % 4) * 6.0F) * (0.55F + 0.45F * open);
            float bob = Mth.sin(timeSec * (0.75F + (i % 3) * 0.25F) + i * 1.9F) * 1.35F;
            float rx = Mth.cos(angle) * radial;
            float ry = Mth.sin(angle) * (radial * 0.56F) + bob;
            float rz = ((i % 5) - 2) * 2.8F;

            Vector3f c = offsetPoint(basis, rx, ry, rz);
            float size = (0.85F + (i % 3) * 0.55F) * scaleFactor;
            float rot = timeSec * (0.35F + (i % 4) * 0.12F) + i;
            emitRotatingObsidianBlock(buf, mat, c, size, size * (1.25F + (i % 2) * 0.4F), size * 0.9F, rot);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void renderVolumetricLightRays(
            PoseStack poseStack,
            RiftBasis basis,
            float open,
            float collapse,
            float timeSec
    ) {
        float intensity = smoothStep(0.08F, 0.88F, open) * collapse;
        if (intensity <= 0.02F) return;

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f mat = poseStack.last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float[] rayOffsets = {-24.0F, -13.0F, -4.0F, 4.0F, 13.0F, 24.0F};
        for (int i = 0; i < rayOffsets.length; i++) {
            float topX = rayOffsets[i];
            float topY = 4.0F + (i % 2) * 4.0F;
            float botX = topX * 1.45F;
            float botY = -48.0F;
            float botZ = 24.0F;

            float pulse = (0.76F + 0.24F * Mth.sin(timeSec * 1.3F + i * 1.2F)) * intensity;
            float topW = 3.0F;
            float botW = 8.6F;

            Vector3f tl = offsetPoint(basis, topX - topW, topY, 0.6F);
            Vector3f tr = offsetPoint(basis, topX + topW, topY, 0.6F);
            Vector3f br = offsetPoint(basis, botX + botW, botY, botZ);
            Vector3f bl = offsetPoint(basis, botX - botW, botY, botZ);

            float topAlpha = 0.20F * pulse;
            emitTriCol(buf, mat,
                    tl, 0.82F, 0.48F, 1.00F, topAlpha,
                    tr, 0.82F, 0.48F, 1.00F, topAlpha,
                    br, 0.58F, 0.22F, 0.94F, 0.0F);
            emitTriCol(buf, mat,
                    tl, 0.82F, 0.48F, 1.00F, topAlpha,
                    br, 0.58F, 0.22F, 0.94F, 0.0F,
                    bl, 0.58F, 0.22F, 0.94F, 0.0F);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static Vector3f offsetPoint(RiftBasis basis, float x, float y, float z) {
        return new Vector3f(
                (float) basis.centerRelCam.x + basis.right.x * x + basis.up.x * y + basis.normal.x * z,
                (float) basis.centerRelCam.y + basis.right.y * x + basis.up.y * y + basis.normal.y * z,
                (float) basis.centerRelCam.z + basis.right.z * x + basis.up.z * y + basis.normal.z * z
        );
    }

    private static void emitTri(
            BufferBuilder buf, Matrix4f mat,
            Vector3f a, float au, float av, float ar, float ag, float ab, float aa,
            Vector3f b, float bu, float bv, float br, float bg, float bb, float ba,
            Vector3f c, float cu, float cv, float cr, float cg, float cb, float ca
    ) {
        buf.addVertex(mat, a.x, a.y, a.z).setUv(au, av).setColor(ar, ag, ab, aa);
        buf.addVertex(mat, b.x, b.y, b.z).setUv(bu, bv).setColor(br, bg, bb, ba);
        buf.addVertex(mat, c.x, c.y, c.z).setUv(cu, cv).setColor(cr, cg, cb, ca);
    }

    private static void emitQuadAsTris(
            BufferBuilder buf, Matrix4f mat,
            Vector3f a, float ar, float ag, float ab, float aa,
            Vector3f b, float br, float bg, float bb, float ba,
            Vector3f c, float cr, float cg, float cb, float ca,
            Vector3f d, float dr, float dg, float db, float da
    ) {
        emitTri(buf, mat,
                a, 0.0F, 0.0F, ar, ag, ab, aa,
                b, 1.0F, 0.0F, br, bg, bb, ba,
                c, 1.0F, 1.0F, cr, cg, cb, ca);
        emitTri(buf, mat,
                a, 0.0F, 0.0F, ar, ag, ab, aa,
                c, 1.0F, 1.0F, cr, cg, cb, ca,
                d, 0.0F, 1.0F, dr, dg, db, da);
    }

    private static void emitTriCol(
            BufferBuilder buf, Matrix4f mat,
            Vector3f a, float ar, float ag, float ab, float aa,
            Vector3f b, float br, float bg, float bb, float ba,
            Vector3f c, float cr, float cg, float cb, float ca
    ) {
        buf.addVertex(mat, a.x, a.y, a.z).setColor(ar, ag, ab, aa);
        buf.addVertex(mat, b.x, b.y, b.z).setColor(br, bg, bb, ba);
        buf.addVertex(mat, c.x, c.y, c.z).setColor(cr, cg, cb, ca);
    }

    private static void emitTaperedChain(
            BufferBuilder buf, Matrix4f mat, RiftBasis basis,
            Vector3f[] spine, float baseHalfW,
            float r, float g, float b, float baseAlpha
    ) {
        int n = spine.length;
        if (n < 2) return;
        Vector3f[] left = new Vector3f[n];
        Vector3f[] right = new Vector3f[n];
        float[] alphas = new float[n];

        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            float taper = (1.0F - t);
            float halfW = Math.max(baseHalfW * 0.14F, baseHalfW * taper * (0.45F + 0.55F * taper));
            alphas[i] = baseAlpha * taper * taper;

            Vector3f tangent = new Vector3f();
            if (i == 0) {
                tangent.set(spine[1]).sub(spine[0]);
            } else if (i == n - 1) {
                tangent.set(spine[n - 1]).sub(spine[n - 2]);
            } else {
                tangent.set(spine[i + 1]).sub(spine[i - 1]);
            }
            if (tangent.lengthSquared() < 1.0E-5F) {
                tangent.set(basis.right);
            } else {
                tangent.normalize();
            }
            Vector3f perp = new Vector3f(tangent).cross(basis.normal);
            if (perp.lengthSquared() < 1.0E-5F) {
                perp.set(basis.up);
            } else {
                perp.normalize();
            }
            left[i] = new Vector3f(spine[i]).add(perp.x * halfW, perp.y * halfW, perp.z * halfW);
            right[i] = new Vector3f(spine[i]).sub(perp.x * halfW, perp.y * halfW, perp.z * halfW);
        }

        for (int i = 0; i < n - 1; i++) {
            float a0 = alphas[i];
            float a1 = alphas[i + 1];
            emitTriCol(buf, mat,
                    left[i], r, g, b, a0,
                    right[i], r, g, b, a0,
                    right[i + 1], r, g, b, a1);
            emitTriCol(buf, mat,
                    left[i], r, g, b, a0,
                    right[i + 1], r, g, b, a1,
                    left[i + 1], r, g, b, a1);
        }
    }

    private static void emitRotatingObsidianBlock(
            BufferBuilder buf, Matrix4f mat,
            Vector3f center, float hx, float hy, float hz, float yaw
    ) {
        float c = Mth.cos(yaw);
        float s = Mth.sin(yaw);
        Vector3f[] corners = new Vector3f[8];
        int idx = 0;
        for (int sy : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                for (int sx : new int[]{-1, 1}) {
                    float x = sx * hx;
                    float y = sy * hy;
                    float z = sz * hz;
                    float rx = x * c - z * s;
                    float rz = x * s + z * c;
                    corners[idx++] = new Vector3f(center.x + rx, center.y + y, center.z + rz);
                }
            }
        }
        emitFace(buf, mat, corners[4], corners[5], corners[7], corners[6], 0.34F, 0.22F, 0.48F);
        emitFace(buf, mat, corners[2], corners[3], corners[1], corners[0], 0.08F, 0.05F, 0.14F);
        emitFace(buf, mat, corners[0], corners[1], corners[5], corners[4], 0.20F, 0.12F, 0.32F);
        emitFace(buf, mat, corners[3], corners[2], corners[6], corners[7], 0.16F, 0.10F, 0.26F);
        emitFace(buf, mat, corners[2], corners[0], corners[4], corners[6], 0.24F, 0.15F, 0.36F);
        emitFace(buf, mat, corners[1], corners[3], corners[7], corners[5], 0.15F, 0.09F, 0.24F);
    }

    private static void emitFace(
            BufferBuilder buf, Matrix4f mat,
            Vector3f a, Vector3f b, Vector3f c, Vector3f d,
            float r, float g, float bCol
    ) {
        buf.addVertex(mat, a.x, a.y, a.z).setColor(r, g, bCol, 1.0F);
        buf.addVertex(mat, b.x, b.y, b.z).setColor(r, g, bCol, 1.0F);
        buf.addVertex(mat, c.x, c.y, c.z).setColor(r, g, bCol, 1.0F);
        buf.addVertex(mat, d.x, d.y, d.z).setColor(r, g, bCol, 1.0F);
    }

    private static float smoothStep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(1.0E-4F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
