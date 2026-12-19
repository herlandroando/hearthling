package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Custom non-mob renderer for Void Crack Portals:
 * - Reuses the shared GLSL {@code void_rift_parallax} shader for a deep billboarded cosmic nebula & starfield tear
 * - Frames the rift with 8 floating sculpted obsidian/verdigris monolith shards
 * - Grounds the rift with an additive radial fracture sigil on the Palace floor
 * - Crackles with tapered additive void-lightning veins escalating as seals break
 * - Renders the 3 orbiting Void Seal Anchor crystals tethered to the rift with glowing silk beams
 * - Smooth opening tear, recoil shake, and dramatic 16-tick rift implosion (no mob red-flash or corpse tilt)
 */
public final class VoidCrackPortalRenderer extends EntityRenderer<VoidCrackPortalEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/void_crack_portal.png");
    private static final RenderType BASE_TYPE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType GLOW_TYPE = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/void_crack_portal_glow.png"));

    private static final int RIFT_SEGMENTS = 24;
    private static final int VEIN_COUNT = 8;
    private static final int SHARD_COUNT = 8;
    private static final float RIFT_CENTER_Y = 1.48F;

    private final VoidCrackPortalModel model;

    public VoidCrackPortalRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = new VoidCrackPortalModel(ctx.bakeLayer(VoidCrackPortalModel.LAYER_LOCATION));
        this.shadowRadius = 0.0F;
    }

    @Override
    protected boolean shouldShowName(VoidCrackPortalEntity entity) {
        return false;
    }

    @Override
    public ResourceLocation getTextureLocation(VoidCrackPortalEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(VoidCrackPortalEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        float age = entity.tickCount + partialTick;
        float open = entity.getOpenProgress(partialTick);
        float implode = entity.getImplodeProgress(partialTick);
        float instability = entity.getInstability();
        float recoil = Math.max(0.0F, entity.getRecoilTicks() - partialTick) / (float) VoidWeaverPhaseLogic.CRACK_PORTAL_RECOIL_TICKS;
        int sealMask = entity.getSealMask();

        float openSmooth = smoothStep(0.0F, 1.0F, open);
        float collapseAlpha = Mth.clamp(1.0F - smoothStep(0.18F, 1.0F, implode), 0.0F, 1.0F);
        if (collapseAlpha <= 0.005F && implode >= 0.99F) {
            return;
        }

        // Scale shrinks subtly as seals break, then violently snaps inward on implosion
        float shakeFreq = 1.8F + instability * 2.4F + recoil * 5.0F;
        float shakeAmp = recoil * 0.14F + (entity.isImploding() ? 0.11F : instability * 0.025F);
        float shakeX = Mth.sin(age * shakeFreq) * shakeAmp;
        float shakeZ = Mth.cos(age * shakeFreq * 1.17F) * shakeAmp;

        float widthFactor = (0.14F + 0.86F * openSmooth) * (1.0F - 0.18F * instability)
                * (1.0F - smoothStep(0.0F, 0.95F, implode) * 0.94F);
        float heightFactor = (0.20F + 0.80F * smoothStep(0.06F, 1.0F, open))
                * (1.0F - 0.08F * instability)
                * (1.0F + smoothStep(0.0F, 0.45F, implode) * 0.22F - smoothStep(0.45F, 1.0F, implode) * 1.12F);
        widthFactor = Math.max(0.04F, widthFactor);
        heightFactor = Math.max(0.06F, heightFactor);

        // Compute horizontal camera-facing basis in entity-local space
        Vec3 camPos = this.entityRenderDispatcher.camera.getPosition();
        Vec3 portalWorldCenter = entity.getPosition(partialTick).add(shakeX, RIFT_CENTER_Y, shakeZ);
        Vec3 toCam = camPos.subtract(portalWorldCenter);
        double horizLen = Math.hypot(toCam.x, toCam.z);
        Vector3f normalLocal = horizLen > 0.05
                ? new Vector3f((float) (toCam.x / horizLen), 0.0F, (float) (toCam.z / horizLen))
                : new Vector3f(0.0F, 0.0F, 1.0F);
        Vector3f upLocal = new Vector3f(0.0F, 1.0F, 0.0F);
        Vector3f rightLocal = new Vector3f(upLocal).cross(normalLocal).normalize();

        Matrix4f entityMat = poseStack.last().pose();
        Vector3f centerRelCam = entityMat.transformPosition(new Vector3f(shakeX, RIFT_CENTER_Y, shakeZ));
        Vector3f rightRelCam = entityMat.transformDirection(new Vector3f(rightLocal)).normalize();
        Vector3f upRelCam = entityMat.transformDirection(new Vector3f(upLocal)).normalize();
        Vector3f normalRelCam = entityMat.transformDirection(new Vector3f(normalLocal)).normalize();

        // 1. Ground fracture energy sigil
        renderGroundSigil(entityMat, openSmooth, implode, instability, collapseAlpha, age);

        // 2. Parallax cosmic dimensional tear (reuses shared void_rift_parallax GLSL shader)
        renderParallaxRiftTear(entityMat, centerRelCam, rightRelCam, upRelCam, normalRelCam,
                shakeX, shakeZ, rightLocal, upLocal, normalLocal,
                widthFactor, heightFactor, openSmooth, collapseAlpha, instability, recoil, age);

        // 3. Branching additive void-lightning veins radiating out from the tear perimeter
        renderCrackLightningVeins(entityMat, shakeX, shakeZ, rightLocal, upLocal, normalLocal,
                widthFactor, heightFactor, openSmooth, collapseAlpha, instability, recoil, age, entity.getId());

        // 4. Sculpted 3D floating obsidian frame shards & Void Seal Anchors
        // Group strictly by RenderType: BufferSource flushes the previous buffer when getBuffer() switches types!
        VertexConsumer baseVc = bufferSource.getBuffer(BASE_TYPE);
        renderFrameShardsPass(poseStack, baseVc, packedLight, false,
                shakeX, shakeZ, rightLocal, upLocal, normalLocal, openSmooth, implode, instability, recoil, age, entity.getId());
        if (!entity.isImploding()) {
            renderSealAnchorsPass(poseStack, baseVc, false,
                    sealMask, age, openSmooth, instability);
        }

        // 5. Emissive glow overlays for frame shards & seal anchors
        VertexConsumer glowVc = bufferSource.getBuffer(GLOW_TYPE);
        renderFrameShardsPass(poseStack, glowVc, LightTexture.FULL_BRIGHT, true,
                shakeX, shakeZ, rightLocal, upLocal, normalLocal, openSmooth, implode, instability, recoil, age, entity.getId());
        if (!entity.isImploding()) {
            renderSealAnchorsPass(poseStack, glowVc, true,
                    sealMask, age, openSmooth, instability);
        }

        // 6. Glowing silk tethers connecting anchors to rift rim + upward tether toward hidden Void Weaver
        if (!entity.isImploding()) {
            VertexConsumer beamVc = bufferSource.getBuffer(RenderType.lightning());
            renderSealTethers(poseStack, beamVc, sealMask, age, openSmooth, instability, recoil, shakeX, shakeZ);
            if (openSmooth > 0.25F) {
                renderUpwardWeaverTether(poseStack, beamVc, shakeX, shakeZ, openSmooth, instability, age);
            }
        }
    }

    private void renderGroundSigil(Matrix4f mat, float open, float implode, float instab, float collapseAlpha, float age) {
        float scale = (0.35F + 0.65F * open) * (1.0F + instab * 0.12F) * (1.0F - implode * 0.85F);
        float half = 1.65F * scale;
        float pulse = (0.72F + 0.28F * Mth.sin(age * (0.14F + instab * 0.16F))) * collapseAlpha;
        if (pulse <= 0.02F) return;

        // Atlas bottom-right tile (258..510, 258..510) normalized to [0..1]
        float u0 = 258.0F / 512.0F, v0 = 258.0F / 512.0F;
        float u1 = 510.0F / 512.0F, v1 = 510.0F / 512.0F;
        float y = 0.04F;
        float rot = age * (0.015F + instab * 0.03F);
        float c = Mth.cos(rot), s = Mth.sin(rot);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURE);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float rCol = Mth.lerp(instab, 0.82F, 1.00F);
        float gCol = Mth.lerp(instab, 0.56F, 0.44F);
        float bCol = 1.00F;

        emitRotGroundVert(buf, mat, -half, -half, y, c, s, u0, v0, rCol, gCol, bCol, pulse);
        emitRotGroundVert(buf, mat, -half, half, y, c, s, u0, v1, rCol, gCol, bCol, pulse);
        emitRotGroundVert(buf, mat, half, half, y, c, s, u1, v1, rCol, gCol, bCol, pulse);
        emitRotGroundVert(buf, mat, half, -half, y, c, s, u1, v0, rCol, gCol, bCol, pulse);

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static void emitRotGroundVert(BufferBuilder buf, Matrix4f mat, float lx, float lz, float y,
                                          float c, float s, float u, float v, float r, float g, float b, float a) {
        buf.addVertex(mat, lx * c - lz * s, y, lx * s + lz * c).setUv(u, v).setColor(r, g, b, a);
    }

    private void renderParallaxRiftTear(
            Matrix4f mat,
            Vector3f centerRelCam, Vector3f rightRelCam, Vector3f upRelCam, Vector3f normalRelCam,
            float shakeX, float shakeZ,
            Vector3f rightLocal, Vector3f upLocal, Vector3f normalLocal,
            float widthFactor, float heightFactor,
            float openSmooth, float collapseAlpha,
            float instability, float recoil, float age
    ) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        ShaderInstance shader = VoidRiftSkyRenderer.getVoidRiftShader();
        if (shader != null) {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, VoidRiftSkyRenderer.getNebulaTexture());
            RenderSystem.setShaderTexture(1, VoidRiftSkyRenderer.getStarsTexture());

            var uCenter = shader.getUniform("RiftCenter");
            if (uCenter != null) uCenter.set(centerRelCam.x, centerRelCam.y, centerRelCam.z);
            var uRight = shader.getUniform("RiftRight");
            if (uRight != null) uRight.set(rightRelCam.x, rightRelCam.y, rightRelCam.z);
            var uUp = shader.getUniform("RiftUp");
            if (uUp != null) uUp.set(upRelCam.x, upRelCam.y, upRelCam.z);
            var uNorm = shader.getUniform("RiftNormal");
            if (uNorm != null) uNorm.set(normalRelCam.x, normalRelCam.y, normalRelCam.z);
            var uState = shader.getUniform("RiftState");
            if (uState != null) uState.set(openSmooth, collapseAlpha);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, VoidRiftSkyRenderer.getNebulaTexture());
        }

        // Rim shifts from royal amethyst -> hot magenta -> bright white-rose on recoil/instability
        float rimR = Mth.clamp(Mth.lerp(instability, 0.56F, 1.0F) + recoil * 0.45F, 0.0F, 1.0F);
        float rimG = Mth.clamp(Mth.lerp(instability, 0.22F, 0.52F) + recoil * 0.55F, 0.0F, 1.0F);
        float rimB = 1.0F;

        Vector3f[] innerPts = new Vector3f[RIFT_SEGMENTS];
        Vector3f[] midPts = new Vector3f[RIFT_SEGMENTS];
        Vector3f[] outerPts = new Vector3f[RIFT_SEGMENTS];

        float baseRx = 0.78F * widthFactor;
        float baseRy = 1.48F * heightFactor;

        for (int i = 0; i < RIFT_SEGMENTS; i++) {
            float ang = (float) ((Math.PI * 2.0 * i) / RIFT_SEGMENTS);
            float cos = Mth.cos(ang);
            float sin = Mth.sin(ang);

            // Sleek pointed vertical fissure silhouette with subtle asymmetric cracks (no bent hourglass pinch)
            float archWidth = 0.30F + 0.70F * (float) Math.pow(Math.max(0.0F, 1.0F - sin * sin), 0.55F);
            float jag = 0.88F + 0.14F * Mth.sin(ang * 5.0F + 0.4F)
                    + 0.08F * Mth.cos(ang * 7.0F - 0.8F + age * 0.05F);
            float lx = cos * baseRx * archWidth * jag;
            float ly = sin * baseRy * (0.94F + 0.07F * Mth.sin(ang * 4.0F + 0.3F));

            innerPts[i] = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, lx * 0.68F, ly * 0.68F, 0.0F);
            midPts[i] = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, lx * 0.94F, ly * 0.94F, 0.0F);
            outerPts[i] = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, lx * 1.18F, ly * 1.18F, 0.0F);
        }

        Vector3f centerLocal = new Vector3f(shakeX, RIFT_CENTER_Y, shakeZ);
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);

        for (int i = 0; i < RIFT_SEGMENTS; i++) {
            int next = (i + 1) % RIFT_SEGMENTS;
            // Deeper interior vertex colors so swirling stars & violet nebula read vividly against the glowing rim
            emitTriTex(buf, mat,
                    centerLocal, 0.5F, 0.5F, 0.08F, 0.04F, 0.18F, 1.0F,
                    innerPts[i], 0.8F, 0.5F, rimR * 0.36F, rimG * 0.18F, 0.58F, 1.0F,
                    innerPts[next], 0.8F, 0.8F, rimR * 0.36F, rimG * 0.18F, 0.58F, 1.0F);

            emitQuadTexAsTris(buf, mat,
                    innerPts[i], rimR * 0.36F, rimG * 0.18F, 0.58F, 1.0F,
                    innerPts[next], rimR * 0.36F, rimG * 0.18F, 0.58F, 1.0F,
                    midPts[next], rimR * 0.88F, rimG * 0.72F, rimB, 0.78F,
                    midPts[i], rimR * 0.88F, rimG * 0.72F, rimB, 0.78F);

            emitQuadTexAsTris(buf, mat,
                    midPts[i], rimR * 0.88F, rimG * 0.72F, rimB, 0.78F,
                    midPts[next], rimR * 0.88F, rimG * 0.72F, rimB, 0.78F,
                    outerPts[next], rimR, rimG, rimB, 0.0F,
                    outerPts[i], rimR, rimG, rimB, 0.0F);
        }

        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private void renderCrackLightningVeins(
            Matrix4f mat, float shakeX, float shakeZ,
            Vector3f rightLocal, Vector3f upLocal, Vector3f normalLocal,
            float widthFactor, float heightFactor,
            float openSmooth, float collapseAlpha,
            float instability, float recoil, float age, int entityId
    ) {
        if (openSmooth <= 0.05F || collapseAlpha <= 0.02F) return;

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float seedOff = (entityId & 15) * 0.93F;

        for (int b = 0; b < VEIN_COUNT; b++) {
            float baseAng = (float) ((Math.PI * 2.0 * b) / VEIN_COUNT) + 0.25F * Mth.sin(b * 3.1F + seedOff);
            float pulse = (0.72F + 0.28F * Mth.sin(age * (0.28F + instability * 0.35F) + b * 1.9F))
                    * collapseAlpha * (1.0F + recoil * 0.55F);
            float totalLen = (0.62F + (b % 3) * 0.22F + instability * 0.28F) * openSmooth;

            int segs = 5;
            Vector3f[] spine = new Vector3f[segs + 1];
            float px = Mth.cos(baseAng) * 0.38F * widthFactor;
            float py = Mth.sin(baseAng) * 0.88F * heightFactor;
            spine[0] = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, px, py, 0.03F);
            float curAng = baseAng;
            float step = totalLen / segs;

            for (int s = 1; s <= segs; s++) {
                curAng += Mth.sin(b * 6.7F + s * 2.8F + seedOff + age * 0.04F) * 0.42F;
                px += Mth.cos(curAng) * step;
                py += Mth.sin(curAng) * step * 0.85F;
                spine[s] = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, px, py, 0.03F);
            }

            float rOuter = Mth.lerp(instability, 0.78F, 1.00F);
            float gOuter = Mth.lerp(instability, 0.24F, 0.34F);
            emitTaperedChain(buf, mat, normalLocal, spine, 0.085F + recoil * 0.04F, rOuter, gOuter, 1.00F, 0.58F * pulse);
            emitTaperedChain(buf, mat, normalLocal, spine, 0.028F + recoil * 0.015F, 1.00F, 0.90F, 1.00F, 0.95F * pulse);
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

    private void renderFrameShardsPass(
            PoseStack poseStack, VertexConsumer vc, int light, boolean emissivePass,
            float shakeX, float shakeZ,
            Vector3f rightLocal, Vector3f upLocal, Vector3f normalLocal,
            float openSmooth, float implode, float instability, float recoil, float age, int entityId
    ) {
        float scaleFactor = (0.28F + 0.72F * openSmooth) * (1.0F - smoothStep(0.15F, 1.0F, implode) * 0.92F);
        if (scaleFactor <= 0.05F) return;

        float seedOff = (entityId & 31) * 0.37F;
        for (int i = 0; i < SHARD_COUNT; i++) {
            float ang = (float) ((Math.PI * 2.0 * i) / SHARD_COUNT) + 0.14F * Mth.sin(i * 2.3F + seedOff);
            float radX = (0.76F + (i % 2) * 0.14F + recoil * 0.18F) * (1.0F - implode * 0.78F);
            float radY = (1.28F + (i % 3) * 0.12F) * (1.0F - implode * 0.72F);
            float bob = Mth.sin(age * (0.09F + instability * 0.08F) + i * 1.4F) * 0.08F;
            float zOff = ((i % 2 == 0) ? 0.12F : -0.10F) + Mth.cos(age * 0.07F + i) * 0.04F;

            float lx = Mth.cos(ang) * radX;
            float ly = Mth.sin(ang) * radY + bob;
            Vector3f pos = localTearPoint(shakeX, shakeZ, rightLocal, upLocal, normalLocal, lx, ly, zOff);

            // ChibiMeshBuilder already applies MODEL_SCALE (1/16), so ~0.62-0.78 gives crisp 0.4-0.65 block obsidian chunks
            float shardScale = (0.58F + (i % 3) * 0.11F) * scaleFactor;
            boolean wide = (i % 2 == 1);

            poseStack.pushPose();
            poseStack.translate(pos.x, pos.y, pos.z);
            // Tilt shards slightly toward the rift core like reality torn outward
            float faceYaw = (float) Math.atan2(normalLocal.x, normalLocal.z);
            poseStack.mulPose(Axis.YP.rotation(faceYaw + Mth.sin(age * 0.04F + i) * 0.28F));
            poseStack.mulPose(Axis.ZP.rotation((float) (ang - Math.PI * 0.5) * 0.42F + Mth.sin(age * 0.08F + i) * 0.08F));
            poseStack.mulPose(Axis.XP.rotation(0.18F * (i % 2 == 0 ? 1.0F : -1.0F)));
            poseStack.scale(shardScale, shardScale, shardScale);

            if (emissivePass) {
                float glowPulse = 0.78F + 0.22F * Mth.sin(age * 0.18F + i);
                this.model.renderFrameShard(poseStack, vc, light, OverlayTexture.NO_OVERLAY, wide,
                        Mth.lerp(instability, 0.85F, 1.0F) * glowPulse,
                        Mth.lerp(instability, 0.55F, 0.42F) * glowPulse,
                        1.0F, 1.0F);
            } else {
                this.model.renderFrameShard(poseStack, vc, light, OverlayTexture.NO_OVERLAY, wide, 1.0F, 1.0F, 1.0F, 1.0F);
            }
            poseStack.popPose();
        }
    }

    private void renderSealAnchorsPass(
            PoseStack poseStack, VertexConsumer vc, boolean emissivePass,
            int sealMask, float age, float openSmooth, float instability
    ) {
        for (int i = 0; i < VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT; i++) {
            if (!VoidWeaverPhaseLogic.isSealIntact(sealMask, i)) {
                continue;
            }
            double[] offset = VoidWeaverPhaseLogic.computeSealAnchorOffset(i, age, openSmooth, instability);
            float ax = (float) offset[0];
            float ay = (float) offset[1];
            float az = (float) offset[2];

            // ChibiMeshBuilder already applies MODEL_SCALE (1/16), so ~0.92 gives a crisp ~0.72-block seal crystal matching its hitbox
            float crystalScale = (0.82F + 0.14F * openSmooth) * (1.0F + 0.06F * Mth.sin(age * 0.22F + i * 2.0F));
            poseStack.pushPose();
            poseStack.translate(ax, ay, az);
            poseStack.scale(crystalScale, crystalScale, crystalScale);

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotation(age * (0.07F + instability * 0.09F) + i * 2.0F));
            if (emissivePass) {
                this.model.renderSealCrystal(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        Mth.lerp(instability, 0.90F, 1.0F),
                        Mth.lerp(instability, 0.66F, 0.48F),
                        1.0F, 1.0F);
            } else {
                this.model.renderSealCrystal(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            }
            poseStack.popPose();

            if (!emissivePass) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.ZP.rotation(0.45F + i * 0.7F));
                poseStack.mulPose(Axis.YP.rotation(-age * (0.14F + instability * 0.16F)));
                this.model.renderSealRing(poseStack, vc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
                poseStack.popPose();
            }

            poseStack.popPose();
        }
    }

    private void renderSealTethers(
            PoseStack poseStack, VertexConsumer beamVc,
            int sealMask, float age, float openSmooth, float instability, float recoil,
            float shakeX, float shakeZ
    ) {
        float beamPulse = 0.82F + 0.18F * Mth.sin(age * (0.28F + instability * 0.25F));
        int outerR = Math.round(Mth.lerp(instability, 192.0F, 255.0F));
        int outerG = Math.round(Mth.lerp(instability, 82.0F, 68.0F));
        int outerB = 255;

        for (int i = 0; i < VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT; i++) {
            if (!VoidWeaverPhaseLogic.isSealIntact(sealMask, i)) {
                continue;
            }
            double[] offset = VoidWeaverPhaseLogic.computeSealAnchorOffset(i, age, openSmooth, instability);
            float ax = (float) offset[0];
            float ay = (float) offset[1];
            float az = (float) offset[2];

            // Glowing silk tether connecting the anchor crystal directly into the rift core
            drawGlowBeam(poseStack, beamVc,
                    shakeX, RIFT_CENTER_Y, shakeZ,
                    ax, ay, az,
                    0.032F * beamPulse + recoil * 0.015F,
                    outerR, outerG, outerB, 175);
            drawGlowBeam(poseStack, beamVc,
                    shakeX, RIFT_CENTER_Y, shakeZ,
                    ax, ay, az,
                    0.011F * beamPulse,
                    255, 228, 255, 240);
        }
    }

    private static void renderUpwardWeaverTether(PoseStack poseStack, VertexConsumer vc,
                                                 float shakeX, float shakeZ,
                                                 float openSmooth, float instability, float age) {
        float alpha = (0.30F + 0.15F * Mth.sin(age * 0.18F)) * openSmooth;
        drawGlowBeam(poseStack, vc,
                shakeX, RIFT_CENTER_Y + 1.05F, shakeZ,
                0.0F, 8.2F, 0.0F,
                0.032F + instability * 0.015F,
                168, 72, 255, Math.round(alpha * 255.0F));
    }

    private static Vector3f localTearPoint(float shakeX, float shakeZ,
                                           Vector3f right, Vector3f up, Vector3f normal,
                                           float lx, float ly, float lz) {
        return new Vector3f(
                shakeX + right.x * lx + up.x * ly + normal.x * lz,
                RIFT_CENTER_Y + right.y * lx + up.y * ly + normal.y * lz,
                shakeZ + right.z * lx + up.z * ly + normal.z * lz
        );
    }

    private static void emitTriTex(BufferBuilder buf, Matrix4f mat,
                                   Vector3f a, float au, float av, float ar, float ag, float ab, float aa,
                                   Vector3f b, float bu, float bv, float br, float bg, float bb, float ba,
                                   Vector3f c, float cu, float cv, float cr, float cg, float cb, float ca) {
        buf.addVertex(mat, a.x, a.y, a.z).setUv(au, av).setColor(ar, ag, ab, aa);
        buf.addVertex(mat, b.x, b.y, b.z).setUv(bu, bv).setColor(br, bg, bb, ba);
        buf.addVertex(mat, c.x, c.y, c.z).setUv(cu, cv).setColor(cr, cg, cb, ca);
    }

    private static void emitQuadTexAsTris(BufferBuilder buf, Matrix4f mat,
                                          Vector3f a, float ar, float ag, float ab, float aa,
                                          Vector3f b, float br, float bg, float bb, float ba,
                                          Vector3f c, float cr, float cg, float cb, float ca,
                                          Vector3f d, float dr, float dg, float db, float da) {
        emitTriTex(buf, mat,
                a, 0.0F, 0.0F, ar, ag, ab, aa,
                b, 1.0F, 0.0F, br, bg, bb, ba,
                c, 1.0F, 1.0F, cr, cg, cb, ca);
        emitTriTex(buf, mat,
                a, 0.0F, 0.0F, ar, ag, ab, aa,
                c, 1.0F, 1.0F, cr, cg, cb, ca,
                d, 0.0F, 1.0F, dr, dg, db, da);
    }

    private static void emitTaperedChain(BufferBuilder buf, Matrix4f mat, Vector3f normal,
                                         Vector3f[] spine, float baseHalfW,
                                         float r, float g, float b, float baseAlpha) {
        int n = spine.length;
        if (n < 2) return;
        Vector3f[] left = new Vector3f[n];
        Vector3f[] right = new Vector3f[n];
        float[] alphas = new float[n];

        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            float taper = 1.0F - t;
            float halfW = baseHalfW * taper * (0.45F + 0.55F * taper);
            alphas[i] = baseAlpha * taper * taper;

            Vector3f tangent = new Vector3f();
            if (i == 0) tangent.set(spine[1]).sub(spine[0]);
            else if (i == n - 1) tangent.set(spine[n - 1]).sub(spine[n - 2]);
            else tangent.set(spine[i + 1]).sub(spine[i - 1]);
            if (tangent.lengthSquared() < 1.0E-5F) tangent.set(1, 0, 0);
            else tangent.normalize();

            Vector3f perp = new Vector3f(tangent).cross(normal);
            if (perp.lengthSquared() < 1.0E-5F) perp.set(0, 1, 0);
            else perp.normalize();

            left[i] = new Vector3f(spine[i]).add(perp.x * halfW, perp.y * halfW, perp.z * halfW);
            right[i] = new Vector3f(spine[i]).sub(perp.x * halfW, perp.y * halfW, perp.z * halfW);
        }

        for (int i = 0; i < n - 1; i++) {
            float a0 = alphas[i], a1 = alphas[i + 1];
            buf.addVertex(mat, left[i].x, left[i].y, left[i].z).setColor(r, g, b, a0);
            buf.addVertex(mat, right[i].x, right[i].y, right[i].z).setColor(r, g, b, a0);
            buf.addVertex(mat, right[i + 1].x, right[i + 1].y, right[i + 1].z).setColor(r, g, b, a1);

            buf.addVertex(mat, left[i].x, left[i].y, left[i].z).setColor(r, g, b, a0);
            buf.addVertex(mat, right[i + 1].x, right[i + 1].y, right[i + 1].z).setColor(r, g, b, a1);
            buf.addVertex(mat, left[i + 1].x, left[i + 1].y, left[i + 1].z).setColor(r, g, b, a1);
        }
    }

    private static void drawGlowBeam(PoseStack poseStack, VertexConsumer vc,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float radius, int r, int g, int b, int a) {
        Vector3f dir = new Vector3f(x1 - x0, y1 - y0, z1 - z0);
        if (dir.lengthSquared() < 1e-6F) return;
        dir.normalize();
        Vector3f up = Math.abs(dir.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f sideA = new Vector3f(dir).cross(up).normalize().mul(radius);
        Vector3f sideB = new Vector3f(dir).cross(sideA).normalize().mul(radius);

        Matrix4f mat = poseStack.last().pose();
        int argb = FastColor.ARGB32.color(a, r, g, b);
        emitQuadBeam(vc, mat, x0 - sideA.x, y0 - sideA.y, z0 - sideA.z,
                x0 + sideA.x, y0 + sideA.y, z0 + sideA.z,
                x1 + sideA.x, y1 + sideA.y, z1 + sideA.z,
                x1 - sideA.x, y1 - sideA.y, z1 - sideA.z, argb);
        emitQuadBeam(vc, mat, x0 - sideB.x, y0 - sideB.y, z0 - sideB.z,
                x0 + sideB.x, y0 + sideB.y, z0 + sideB.z,
                x1 + sideB.x, y1 + sideB.y, z1 + sideB.z,
                x1 - sideB.x, y1 - sideB.y, z1 - sideB.z, argb);
    }

    private static void emitQuadBeam(VertexConsumer vc, Matrix4f mat,
                                     float x0, float y0, float z0,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float x3, float y3, float z3, int argb) {
        vc.addVertex(mat, x0, y0, z0).setColor(argb);
        vc.addVertex(mat, x1, y1, z1).setColor(argb);
        vc.addVertex(mat, x2, y2, z2).setColor(argb);
        vc.addVertex(mat, x3, y3, z3).setColor(argb);

        vc.addVertex(mat, x3, y3, z3).setColor(argb);
        vc.addVertex(mat, x2, y2, z2).setColor(argb);
        vc.addVertex(mat, x1, y1, z1).setColor(argb);
        vc.addVertex(mat, x0, y0, z0).setColor(argb);
    }

    private static float smoothStep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / Math.max(1.0E-4F, edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
