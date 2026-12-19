package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientWardenImpactState;
import com.greenmine.hearthling.client.ClientWardenImpactState.TrailSample;
import com.greenmine.hearthling.client.ClientWardenImpactState.WardenVisualTrack;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import com.greenmine.hearthling.entity.enemy.WardenKinematics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Iterator;

/**
 * Renderer for the Tier 3 Mini-Boss Eclipse Warden using sculpted 4x-density armor & halberd meshes,
 * double-sided cutout tattered cape, reactive emissive runes, and a world-space 3D additive slash ribbon trail.
 */
public final class EclipseWardenRenderer extends MobRenderer<EclipseWardenEntity, EclipseWardenModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/eclipse_warden.png");
    private static final RenderType GLOW = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/eclipse_warden_glow.png"));

    private final Vector3f scratchBase = new Vector3f();
    private final Vector3f scratchTip = new Vector3f();
    private final Matrix4f scratchWorldMat = new Matrix4f();

    public EclipseWardenRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new EclipseWardenModel(ctx.bakeLayer(EclipseWardenModel.LAYER_LOCATION)), 0.72F);
        this.addLayer(new EclipseWardenGlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(EclipseWardenEntity entity) {
        return TEXTURE;
    }

    @Override
    protected RenderType getRenderType(EclipseWardenEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        ResourceLocation tex = this.getTextureLocation(entity);
        if (translucent) {
            return RenderType.itemEntityTranslucentCull(tex);
        }
        if (bodyVisible) {
            return RenderType.entityCutoutNoCull(tex);
        }
        return glowing ? RenderType.outline(tex) : null;
    }

    @Override
    protected void scale(EclipseWardenEntity entity, PoseStack poseStack, float partialTick) {
        float overdriveScale = entity.isOverdriveActive() ? 1.04F : 1.0F;
        poseStack.scale(0.25F * overdriveScale, 0.25F * overdriveScale, 0.25F * overdriveScale);
    }

    @Override
    public void render(EclipseWardenEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        float ageInTicks = entity.tickCount + partialTick;
        ActionState action = entity.getActionState();
        boolean overdrive = entity.isOverdriveActive();
        WardenVisualTrack track = ClientWardenImpactState.observeEntity(entity, ageInTicks);

        int dur = Math.max(1, EclipseWardenLogic.getStateDurationTicks(action, overdrive));
        float smoothProg = (action == ActionState.IDLE)
                ? 0.0F
                : Mth.clamp((entity.getActionTicks() - 1.0F + partialTick) / dur, 0.0F, 1.0F);
        float trailEnv = WardenKinematics.computeTrailIntensity(action, smoothProg);

        // Compute exact world-space blade segment matching LivingEntityRenderer's transform stack
        if (this.model.copyLastBladePoints(scratchBase, scratchTip)) {
            double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
            double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
            double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
            float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            float s = 0.25F * (overdrive ? 1.04F : 1.0F);

            scratchWorldMat.identity()
                    .translate((float) ex, (float) ey, (float) ez)
                    .rotate(Axis.YP.rotationDegrees(180.0F - bodyYaw))
                    .scale(-s, -s, s)
                    .translate(0.0F, -1.501F, 0.0F);

            scratchWorldMat.transformPosition(scratchBase);
            scratchWorldMat.transformPosition(scratchTip);

            boolean emit = trailEnv > 0.02F;
            ClientWardenImpactState.recordBladeSample(track, scratchBase, scratchTip, ageInTicks, overdrive, emit);

            if (!track.samples.isEmpty()) {
                renderSlashRibbon(poseStack, buffer, track, ex, ey, ez, ageInTicks, overdrive, trailEnv);
            }
            if (trailEnv > 0.15F) {
                renderBladeLeadingGlow(poseStack, buffer, ex, ey, ez, scratchBase, scratchTip, overdrive, trailEnv);
            }
        }
    }

    private void renderSlashRibbon(PoseStack poseStack, MultiBufferSource buffer,
                                   WardenVisualTrack track,
                                   double ex, double ey, double ez,
                                   float ageInTicks, boolean overdrive, float env) {
        if (track.samples.size() < 2) return;

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();
        float maxAge = ClientWardenImpactState.getMaxTrailAgeTicks();

        // Base color: electric amethyst (Phase 1) vs crimson-magenta (Phase 2 Overdrive)
        int outerR = overdrive ? 255 : 185;
        int outerG = overdrive ? 55 : 85;
        int outerB = overdrive ? 155 : 255;
        int coreR = 255;
        int coreG = overdrive ? 225 : 238;
        int coreB = 255;

        Iterator<TrailSample> it = track.samples.iterator();
        TrailSample prev = it.next();
        while (it.hasNext()) {
            TrailSample curr = it.next();
            float a0 = Mth.clamp(1.0F - (ageInTicks - prev.age) / maxAge, 0.0F, 1.0F);
            float a1 = Mth.clamp(1.0F - (ageInTicks - curr.age) / maxAge, 0.0F, 1.0F);

            // Convert world sample coords to current render poseStack origin (entity feet)
            float pbx = prev.bx - (float) ex;
            float pby = prev.by - (float) ey;
            float pbz = prev.bz - (float) ez;
            float ptx = prev.tx - (float) ex;
            float pty = prev.ty - (float) ey;
            float ptz = prev.tz - (float) ez;

            float cbx = curr.bx - (float) ex;
            float cby = curr.by - (float) ey;
            float cbz = curr.bz - (float) ez;
            float ctx = curr.tx - (float) ex;
            float cty = curr.ty - (float) ey;
            float ctz = curr.tz - (float) ez;

            float alphaScale = Math.max(env, 0.55F);
            int tipA0 = Math.round(a0 * a0 * 195.0F * alphaScale);
            int tipA1 = Math.round(a1 * a1 * 195.0F * alphaScale);
            int baseA0 = Math.round(a0 * a0 * 28.0F * alphaScale);
            int baseA1 = Math.round(a1 * a1 * 28.0F * alphaScale);

            // Outer translucent violet/crimson ribbon (double-sided)
            emitDoubleSidedQuad(vc, mat,
                    pbx, pby, pbz, outerR, outerG, outerB, baseA0,
                    ptx, pty, ptz, outerR, outerG, outerB, tipA0,
                    ctx, cty, ctz, outerR, outerG, outerB, tipA1,
                    cbx, cby, cbz, outerR, outerG, outerB, baseA1);

            // Tight white-hot outer-edge core streak for crisp blade readability
            float pmx = Mth.lerp(0.68F, pbx, ptx);
            float pmy = Mth.lerp(0.68F, pby, pty);
            float pmz = Mth.lerp(0.68F, pbz, ptz);
            float cmx = Mth.lerp(0.68F, cbx, ctx);
            float cmy = Mth.lerp(0.68F, cby, cty);
            float cmz = Mth.lerp(0.68F, cbz, ctz);

            int cTipA0 = Math.round(a0 * 235.0F * alphaScale);
            int cTipA1 = Math.round(a1 * 235.0F * alphaScale);
            emitDoubleSidedQuad(vc, mat,
                    pmx, pmy, pmz, coreR, coreG, coreB, Math.round(a0 * 32.0F * alphaScale),
                    ptx, pty, ptz, coreR, coreG, coreB, cTipA0,
                    ctx, cty, ctz, coreR, coreG, coreB, cTipA1,
                    cmx, cmy, cmz, coreR, coreG, coreB, Math.round(a1 * 32.0F * alphaScale));

            prev = curr;
        }
    }

    private void renderBladeLeadingGlow(PoseStack poseStack, MultiBufferSource buffer,
                                        double ex, double ey, double ez,
                                        Vector3f worldBase, Vector3f worldTip,
                                        boolean overdrive, float env) {
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();

        float bx = worldBase.x - (float) ex;
        float by = worldBase.y - (float) ey;
        float bz = worldBase.z - (float) ez;
        float tx = worldTip.x - (float) ex;
        float ty = worldTip.y - (float) ey;
        float tz = worldTip.z - (float) ez;

        float width = 0.085F * env;
        int r = overdrive ? 255 : 225;
        int g = overdrive ? 110 : 165;
        int b = 255;
        int a = Math.round(180.0F * env);

        emitDoubleSidedQuad(vc, mat,
                bx, by - width, bz, r, g, b, a / 3,
                tx, ty - width, tz, 255, 240, 255, a,
                tx, ty + width, tz, 255, 240, 255, a,
                bx, by + width, bz, r, g, b, a / 3);
    }

    private static void emitDoubleSidedQuad(VertexConsumer vc, Matrix4f mat,
                                            float x0, float y0, float z0, int r0, int g0, int b0, int a0,
                                            float x1, float y1, float z1, int r1, int g1, int b1, int a1,
                                            float x2, float y2, float z2, int r2, int g2, int b2, int a2,
                                            float x3, float y3, float z3, int r3, int g3, int b3, int a3) {
        vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
        vc.addVertex(mat, x1, y1, z1).setColor(r1, g1, b1, a1);
        vc.addVertex(mat, x2, y2, z2).setColor(r2, g2, b2, a2);
        vc.addVertex(mat, x3, y3, z3).setColor(r3, g3, b3, a3);

        vc.addVertex(mat, x3, y3, z3).setColor(r3, g3, b3, a3);
        vc.addVertex(mat, x2, y2, z2).setColor(r2, g2, b2, a2);
        vc.addVertex(mat, x1, y1, z1).setColor(r1, g1, b1, a1);
        vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
    }

    private static final class EclipseWardenGlowLayer extends RenderLayer<EclipseWardenEntity, EclipseWardenModel> {
        EclipseWardenGlowLayer(RenderLayerParent<EclipseWardenEntity, EclipseWardenModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           EclipseWardenEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            ActionState action = entity.getActionState();
            float pulse = 0.78F + 0.16F * Mth.sin(ageInTicks * 0.14F);
            float r = pulse;
            float g = pulse * 0.65F;
            float b = 1.0F;
            float a = 0.92F;

            if (action == ActionState.STAGGERED) {
                r = 0.35F;
                g = 0.25F;
                b = 0.45F;
                a = 0.45F;
            } else if (entity.isOverdriveActive()) {
                float odPulse = 0.80F + 0.20F * Mth.sin(ageInTicks * 0.36F);
                r = 1.0F;
                g = EclipseWardenLogic.isStrikeTrailState(action) ? 0.55F : 0.28F * odPulse;
                b = 0.92F;
                a = 1.0F;
            } else if (EclipseWardenLogic.isStrikeTrailState(action)) {
                r = 1.0F;
                g = 0.88F;
                b = 1.0F;
                a = 1.0F;
            } else if (action != ActionState.IDLE || entity.isShadowVeilActive()) {
                r = 0.98F;
                g = 0.74F;
                b = 1.0F;
                a = 1.0F;
            }

            VertexConsumer vc = buffer.getBuffer(GLOW);
            this.getParentModel().renderToBuffer(
                    poseStack, vc, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.colorFromFloat(a, r, g, b)
            );
        }
    }
}
