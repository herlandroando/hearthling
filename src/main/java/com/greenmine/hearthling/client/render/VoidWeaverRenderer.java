package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.ActionState;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.Phase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/**
 * Renderer for Final Boss The Void Weaver:
 * - Sculpted 4x-density obsidian, verdigris-copper, tattered robe & crystal rig
 * - Emissive 3-eyed mask, chest rift, halo glow, palm sparks, and faceted crystals
 * - Dynamic glowing purple cat's-cradle silk threads between all 4 hands
 * - World-space violet tether strands linking to bound targets during Area Weave Bind
 */
public final class VoidWeaverRenderer extends MobRenderer<VoidWeaverEntity, VoidWeaverModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/void_weaver.png");
    private static final RenderType GLOW = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/void_weaver_glow.png"));

    public VoidWeaverRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new VoidWeaverModel(ctx.bakeLayer(VoidWeaverModel.LAYER_LOCATION)), 1.05F);
        this.addLayer(new VoidWeaverGlowAndThreadsLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(VoidWeaverEntity entity) {
        return TEXTURE;
    }

    @Override
    protected RenderType getRenderType(VoidWeaverEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        ResourceLocation tex = this.getTextureLocation(entity);
        if (entity.isHiddenInCracks()) {
            return null;
        }
        if (translucent) {
            return RenderType.itemEntityTranslucentCull(tex);
        }
        if (bodyVisible) {
            return RenderType.entityCutoutNoCull(tex);
        }
        return glowing ? RenderType.outline(tex) : null;
    }

    @Override
    protected float getFlipDegrees(VoidWeaverEntity entity) {
        // Keep upright during the Ender-Dragon-style hovering death disintegration
        return 0.0F;
    }

    @Override
    protected void scale(VoidWeaverEntity entity, PoseStack poseStack, float partialTick) {
        if (entity.isHiddenInCracks()) {
            poseStack.scale(0.0F, 0.0F, 0.0F);
            return;
        }
        float base = 0.25F;
        if (entity.getActionState() == ActionState.AWAKENING) {
            float p = VoidWeaverPhaseLogic.computeAwakeningProgress(entity.getAwakenTicks());
            base = 0.25F * (0.78F + 0.22F * p);
        } else if (entity.getActionState() == ActionState.PHASE_TRANSITION) {
            base = 0.25F * (1.06F + 0.04F * Mth.sin((entity.tickCount + partialTick) * 0.8F));
        } else if (entity.getActionState() == ActionState.DYING) {
            float p = VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            base = 0.25F * (1.0F + p * 0.14F);
        }
        poseStack.scale(base, base, base);
    }

    @Override
    public void render(VoidWeaverEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (!entity.isHiddenInCracks()) {
            super.render(entity, entityYaw, partialTicks, poseStack, bufferSource, packedLight);
        }
        renderWorldBoundTethers(entity, partialTicks, poseStack, bufferSource);
        renderDramaticVfx(entity, partialTicks, poseStack, bufferSource);
    }

    private void renderDramaticVfx(VoidWeaverEntity entity, float partialTicks,
                                   PoseStack poseStack, MultiBufferSource bufferSource) {
        ActionState action = entity.getActionState();
        float age = entity.tickCount + partialTicks;
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());

        if (action == ActionState.AWAKENING || action == ActionState.PHASE_TRANSITION) {
            boolean isAwaken = action == ActionState.AWAKENING;
            boolean phase3 = entity.getCurrentPhase() == Phase.PHASE_3_ECLIPSE_ABYSS;
            float progress = isAwaken
                    ? VoidWeaverPhaseLogic.computeAwakeningProgress(entity.getAwakenTicks())
                    : VoidWeaverPhaseLogic.computeSequenceProgress(
                            entity.getTransitionTicks(), VoidWeaverPhaseLogic.PHASE_TRANSITION_DURATION_TICKS);
            int r = phase3 ? 255 : 195;
            int g = phase3 ? 65 : 85;
            int b = phase3 ? 130 : 255;

            // Vertical sky-to-boss void pillar beam
            float beamRadius = (0.36F - progress * 0.14F) * (0.9F + 0.15F * Mth.sin(age * 0.9F));
            drawGlowBeam(poseStack, vc, 0.0F, -1.2F, 0.0F, 0.0F, 26.0F, 0.0F, beamRadius, r, g, b, 130);
            drawGlowBeam(poseStack, vc, 0.0F, -1.2F, 0.0F, 0.0F, 26.0F, 0.0F, beamRadius * 0.38F, 255, 235, 255, 220);

            // Expanding glowing shockwave halo ring around the floor
            float ringR = VoidWeaverPhaseLogic.computeShockwaveRadius(progress, phase3 ? 10.5F : 8.2F);
            int ringAlpha = Math.round((1.0F - progress * 0.45F) * 185.0F);
            drawHorizontalRing(poseStack, vc, ringR, 0.22F, 0.10F, r, g, b, ringAlpha, 28);
            drawHorizontalRing(poseStack, vc, ringR, 0.22F, 0.038F, 255, 230, 255, ringAlpha, 28);
        } else if (action == ActionState.CRYSTAL_NOVA) {
            float p = VoidWeaverPhaseLogic.computeSequenceProgress(entity.getActionTicks(), 22);
            float ringR = 6.5F * (1.0F - p * 0.45F);
            drawHorizontalRing(poseStack, vc, ringR, 0.18F, 0.09F, 210, 85, 255, 195, 24);
        } else if (action == ActionState.DYING) {
            // Ender-Dragon-style radiant shatter beams bursting from the chest rift
            float deathP = VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            int beamCount = 6 + Math.round(deathP * 14.0F);
            float coreY = 1.9F;
            float maxLen = 3.5F + deathP * 12.5F;
            int alpha = Math.min(230, Math.round(85.0F + deathP * 145.0F));
            for (int i = 0; i < beamCount; i++) {
                float seed = i * 2.39996F;
                float spin = age * (0.04F + deathP * 0.12F) * ((i % 2 == 0) ? 1.0F : -1.0F);
                float yaw = seed + spin;
                float pitch = Mth.sin(seed * 1.7F + age * 0.05F) * 1.15F;
                float len = maxLen * (0.65F + 0.35F * Mth.sin(seed * 3.1F + age * 0.2F));
                float dx = Mth.cos(yaw) * Mth.cos(pitch) * len;
                float dy = Mth.sin(pitch) * len;
                float dz = Mth.sin(yaw) * Mth.cos(pitch) * len;
                float rad = 0.08F + deathP * 0.18F;
                drawGlowBeam(poseStack, vc, 0.0F, coreY, 0.0F, dx, coreY + dy, dz, rad, 195, 85, 255, alpha);
                drawGlowBeam(poseStack, vc, 0.0F, coreY, 0.0F, dx, coreY + dy, dz, rad * 0.35F, 255, 240, 255, alpha);
            }
            float haloR = 1.2F + deathP * 6.8F;
            drawHorizontalRing(poseStack, vc, haloR, coreY, 0.12F, 245, 205, 255, Math.round(140.0F + deathP * 85.0F), 28);
        }
    }

    private static void drawHorizontalRing(PoseStack poseStack, VertexConsumer vc, float radius, float y,
                                           float thickness, int r, int g, int b, int a, int segments) {
        if (radius <= 0.05F || a <= 0) return;
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0D * i) / segments;
            double a1 = (Math.PI * 2.0D * (i + 1)) / segments;
            drawGlowBeam(poseStack, vc,
                    (float) (Math.cos(a0) * radius), y, (float) (Math.sin(a0) * radius),
                    (float) (Math.cos(a1) * radius), y, (float) (Math.sin(a1) * radius),
                    thickness, r, g, b, a);
        }
    }

    private void renderWorldBoundTethers(VoidWeaverEntity entity, float partialTicks,
                                         PoseStack poseStack, MultiBufferSource bufferSource) {
        List<Integer> boundIds = entity.getSyncedBoundEntityIds();
        if (boundIds.isEmpty()) return;

        Vec3 bossOrigin = entity.getPosition(partialTicks).add(0.0, 1.9, 0.0);
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        float pulse = 0.80F + 0.20F * Mth.sin((entity.tickCount + partialTicks) * 0.35F);

        for (int id : boundIds) {
            Entity target = entity.level().getEntity(id);
            if (target == null || !target.isAlive()) continue;
            Vec3 targetPos = target.getPosition(partialTicks).add(0.0, target.getBbHeight() * 0.55, 0.0);
            Vec3 rel = targetPos.subtract(entity.getPosition(partialTicks));
            Vec3 start = bossOrigin.subtract(entity.getPosition(partialTicks));

            drawGlowBeam(poseStack, vc,
                    (float) start.x, (float) start.y, (float) start.z,
                    (float) rel.x, (float) rel.y, (float) rel.z,
                    0.065F * pulse,
                    205, 90, 255, 210);
            drawGlowBeam(poseStack, vc,
                    (float) start.x, (float) start.y, (float) start.z,
                    (float) rel.x, (float) rel.y, (float) rel.z,
                    0.025F,
                    255, 220, 255, 245);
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

        // Two crossed ribbon planes so the beam looks volumetric from every camera angle
        emitQuad(vc, mat,
                x0 - sideA.x, y0 - sideA.y, z0 - sideA.z,
                x0 + sideA.x, y0 + sideA.y, z0 + sideA.z,
                x1 + sideA.x, y1 + sideA.y, z1 + sideA.z,
                x1 - sideA.x, y1 - sideA.y, z1 - sideA.z, argb);
        emitQuad(vc, mat,
                x0 - sideB.x, y0 - sideB.y, z0 - sideB.z,
                x0 + sideB.x, y0 + sideB.y, z0 + sideB.z,
                x1 + sideB.x, y1 + sideB.y, z1 + sideB.z,
                x1 - sideB.x, y1 - sideB.y, z1 - sideB.z, argb);
    }

    private static void emitQuad(VertexConsumer vc, Matrix4f mat,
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

    private static final class VoidWeaverGlowAndThreadsLayer extends RenderLayer<VoidWeaverEntity, VoidWeaverModel> {
        VoidWeaverGlowAndThreadsLayer(RenderLayerParent<VoidWeaverEntity, VoidWeaverModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                           VoidWeaverEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (entity.isHiddenInCracks()) {
                return;
            }

            // 1. Emissive eyes, chest rift, halo inner rim, palm sparks & crystals
            VertexConsumer glowVc = bufferSource.getBuffer(GLOW);
            ActionState action = entity.getActionState();
            int tint = switch (action) {
                case DYING -> FastColor.ARGB32.color(255, 255, 215, 255);
                case PHASE_TRANSITION -> FastColor.ARGB32.color(255, 255, 165, 215);
                default -> entity.getCurrentPhase() == Phase.PHASE_3_ECLIPSE_ABYSS
                        ? FastColor.ARGB32.color(255, 255, 185, 225)
                        : FastColor.ARGB32.color(255, 255, 255, 255);
            };
            this.getParentModel().renderToBuffer(poseStack, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tint);

            // 2. Dynamic cat's-cradle glowing purple silk weave threads between all 4 palms
            Vector3f ur = new Vector3f();
            Vector3f ul = new Vector3f();
            Vector3f lr = new Vector3f();
            Vector3f ll = new Vector3f();
            this.getParentModel().samplePalmPositions(poseStack, ur, ul, lr, ll);

            PoseStack identityStack = new PoseStack();
            VertexConsumer threadVc = bufferSource.getBuffer(RenderType.lightning());
            float pulse = (action == ActionState.SILK_LANCE || action == ActionState.WEAVE_CAST
                    || action == ActionState.AWAKENING || action == ActionState.PHASE_TRANSITION)
                    ? 1.40F
                    : 0.85F + 0.15F * Mth.sin(ageInTicks * 0.2F);

            drawSilkStrand(identityStack, threadVc, ur, ll, pulse);
            drawSilkStrand(identityStack, threadVc, ul, lr, pulse);
            drawSilkStrand(identityStack, threadVc, ur, lr, pulse);
            drawSilkStrand(identityStack, threadVc, ul, ll, pulse);
            drawSilkStrand(identityStack, threadVc, lr, ll, pulse * 0.85F);
            if (action == ActionState.SILK_LANCE || action == ActionState.WEAVE_CAST) {
                drawSilkStrand(identityStack, threadVc, ur, ul, pulse);
            }
        }

        private static void drawSilkStrand(PoseStack stack, VertexConsumer vc, Vector3f a, Vector3f b, float pulse) {
            // Outer magenta-violet aura thread + bright white-violet core thread
            drawGlowBeam(stack, vc, a.x, a.y, a.z, b.x, b.y, b.z, 0.026F * pulse, 188, 88, 255, 175);
            drawGlowBeam(stack, vc, a.x, a.y, a.z, b.x, b.y, b.z, 0.010F * pulse, 250, 226, 255, 240);
        }
    }
}
