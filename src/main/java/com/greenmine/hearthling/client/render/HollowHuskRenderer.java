package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.WeakHashMap;

/**
 * Renderer for sculpted chibi Hollow Husks (and Hollow Mystic mini-bosses) with:
 * - Double-sided alpha cutout for twin-tails, tattered skirt hems, and head sprout
 * - Dynamic emissive amethyst crystal, glowing eye crack, and upgrade-tier aura
 * - Equipped Bow / Sword / Axe / Mystic Staff via ItemInHandLayer
 * - 3D Shadow-Vine Rope tendril rendering during grapple & target yank
 */
public class HollowHuskRenderer<T extends HollowHuskEntity> extends MobRenderer<T, HollowHuskModel<T>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/hollow_husk.png");
    private static final ResourceLocation GLOW_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/hollow_husk_glow.png");
    private static final ResourceLocation VINE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/hollow_husk_vine.png");

    private static final int[] TIER_ACCENT_COLORS = {
            0xFFB8A9C9, // Tier 0: Muted Slate-Violet
            0xFFF59E0B, // Tier 1: Copper-Amber
            0xFF10B981, // Tier 2: Emerald-Teal
            0xFFC084FC, // Tier 3: Arcane Amethyst
            0xFFF43F5E, // Tier 4: Crimson-Violet
            0xFFFACC15  // Tier 5: Radiant Void-Gold
    };
    private static final int MYSTIC_ACCENT_COLOR = 0xFFE879F9;
    private static final double BADGE_NEAR_DIST_SQ = 16.0D * 16.0D;
    private static final double BADGE_AIM_DIST_SQ = 28.0D * 28.0D;
    private static final WeakHashMap<HollowHuskEntity, HollowHuskAnimState> ANIM_STATES = new WeakHashMap<>();

    public static HollowHuskAnimState getAnimState(HollowHuskEntity entity) {
        synchronized (ANIM_STATES) {
            return ANIM_STATES.computeIfAbsent(entity, ignored -> new HollowHuskAnimState());
        }
    }

    public static void clearAnimCaches() {
        synchronized (ANIM_STATES) {
            ANIM_STATES.clear();
        }
    }

    private final float modelScale;

    public HollowHuskRenderer(EntityRendererProvider.Context ctx) {
        this(ctx, 0.25F, 0.42F);
    }

    protected HollowHuskRenderer(EntityRendererProvider.Context ctx, float modelScale, float shadowRadius) {
        super(ctx, new HollowHuskModel<>(ctx.bakeLayer(HollowHuskModel.LAYER_LOCATION)), shadowRadius);
        this.modelScale = modelScale;
        this.addLayer(new ChibiItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
        this.addLayer(new HollowHuskGlowLayer<>(this));
    }

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return TEXTURE;
    }

    @Override
    protected RenderType getRenderType(T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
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
    protected void scale(T entity, PoseStack poseStack, float partialTick) {
        float s = computeEntityScale(entity);
        poseStack.scale(s, s, s);
    }

    private float computeEntityScale(T entity) {
        float tierScale = entity.isMiniBoss() ? 1.0F : 1.0F + Math.min(5, Math.max(0, entity.getMaxUpgradeTier())) * 0.03F;
        return modelScale * tierScale;
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        if (entity.isGrappleActive()) {
            renderShadowVineTendril(entity, partialTick, poseStack, buffer, packedLight);
        }
        if (entity.isAlive() && !entity.isInvisible()) {
            renderTierBadge(entity, poseStack, buffer);
        }
    }

    private void renderTierBadge(T entity, PoseStack poseStack, MultiBufferSource buffer) {
        double distSq = this.entityRenderDispatcher.distanceToSqr(entity);
        if (distSq > BADGE_AIM_DIST_SQ) {
            return;
        }
        boolean aimedAt = isPlayerAimingAt(entity);
        if (distSq > BADGE_NEAR_DIST_SQ && !aimedAt) {
            return;
        }

        int maxTier = Math.max(0, Math.min(5, entity.getMaxUpgradeTier()));
        int hp = Math.max(0, Math.round(entity.getHealth()));
        int maxHp = Math.max(1, Math.round(entity.getMaxHealth()));
        String hpText = hp < maxHp ? (hp + "/" + maxHp + " HP") : (maxHp + " HP");
        String prefix = entity.isMiniBoss() ? "Mystic Lv." : "Lv.";
        String badge = aimedAt
                ? String.format("%s%d · %s [V%d H%d A%d]",
                        prefix, maxTier, hpText, entity.getVitalityTier(), entity.getHasteTier(), entity.getAegisTier())
                : String.format("%s%d · %s", prefix, maxTier, hpText);

        int textColor = getTierAccentColor(maxTier, entity.isMiniBoss());

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 0.36D, 0.0D);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.022F, -0.022F, 0.022F);

        Matrix4f mat = poseStack.last().pose();
        Font font = this.getFont();
        float halfW = font.width(badge) / 2.0F;
        font.drawInBatch(badge, -halfW, 0.0F, textColor, false, mat, buffer,
                Font.DisplayMode.NORMAL, 0xB80E1019, 0xF000F0);
        poseStack.popPose();
    }

    private static boolean isPlayerAimingAt(HollowHuskEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.crosshairPickEntity == entity) {
            return true;
        }
        Entity cam = mc.getCameraEntity();
        if (cam == null) {
            return false;
        }
        Vec3 eye = cam.getEyePosition();
        Vec3 look = cam.getViewVector(1.0F);
        Vec3 toEntity = entity.getBoundingBox().getCenter().subtract(eye);
        double len = toEntity.length();
        if (len < 1.0E-4D) {
            return true;
        }
        return toEntity.scale(1.0D / len).dot(look) >= 0.965D;
    }

    static int getTierAccentColor(int maxTier, boolean isMiniBoss) {
        if (isMiniBoss) {
            return MYSTIC_ACCENT_COLOR;
        }
        int idx = Math.max(0, Math.min(TIER_ACCENT_COLORS.length - 1, maxTier));
        return TIER_ACCENT_COLORS[idx];
    }

    private void renderShadowVineTendril(T entity, float partialTick,
                                         PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Vec3 anchor = entity.getGrappleAnchor();
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

        float yawDeg = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float sc = computeEntityScale(entity);
        Vector3f fist = this.getModel().computeHandPointInEntitySpace(
                HumanoidArm.LEFT, sc, sc, yawDeg, 0.0F, 0.0F, 0.0F);
        Vec3 startLocal = new Vec3(fist.x, fist.y, fist.z);
        Vec3 endLocal = new Vec3(anchor.x - ex, anchor.y - ey, anchor.z - ez);
        if (endLocal.distanceToSqr(startLocal) < 0.04) return;

        poseStack.pushPose();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(VINE_TEXTURE));

        final int segments = 12;
        final float halfWidth = 0.11F;
        float time = (entity.tickCount + partialTick) * 0.18F;

        Vec3 prev = startLocal;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3 p = startLocal.lerp(endLocal, t);
            float sag = Mth.sin(t * (float) Math.PI);
            p = p.add(
                    Mth.sin(time + t * 4.0F) * 0.045F * sag,
                    -0.14F * sag,
                    Mth.cos(time + t * 3.5F) * 0.045F * sag
            );
            addCrossedVineSegment(vc, poseStack.last(), prev, p, halfWidth, t - (1.0F / segments), t, packedLight);
            prev = p;
        }
        poseStack.popPose();
    }

    private static void addCrossedVineSegment(VertexConsumer vc, PoseStack.Pose pose,
                                              Vec3 a, Vec3 b, float r, float v0, float v1, int light) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 fwd = dir.normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize().scale(r);
        Vec3 ortho = fwd.cross(right).normalize().scale(r);

        emitQuad(vc, pose, a, b, right, v0, v1, light);
        emitQuad(vc, pose, a, b, ortho, v0, v1, light);
    }

    private static void emitQuad(VertexConsumer vc, PoseStack.Pose pose,
                                 Vec3 a, Vec3 b, Vec3 offset, float v0, float v1, int light) {
        float ax1 = (float) (a.x - offset.x), ay1 = (float) (a.y - offset.y), az1 = (float) (a.z - offset.z);
        float ax2 = (float) (a.x + offset.x), ay2 = (float) (a.y + offset.y), az2 = (float) (a.z + offset.z);
        float bx1 = (float) (b.x - offset.x), by1 = (float) (b.y - offset.y), bz1 = (float) (b.z - offset.z);
        float bx2 = (float) (b.x + offset.x), by2 = (float) (b.y + offset.y), bz2 = (float) (b.z + offset.z);

        vc.addVertex(pose, ax1, ay1, az1).setColor(255, 255, 255, 255).setUv(0.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, ax2, ay2, az2).setColor(255, 255, 255, 255).setUv(1.0F, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, bx2, by2, bz2).setColor(255, 255, 255, 255).setUv(1.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
        vc.addVertex(pose, bx1, by1, bz1).setColor(255, 255, 255, 255).setUv(0.0F, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static final class HollowHuskGlowLayer<E extends HollowHuskEntity> extends RenderLayer<E, HollowHuskModel<E>> {
        private static final RenderType GLOW = RenderType.eyes(GLOW_TEXTURE);

        HollowHuskGlowLayer(RenderLayerParent<E, HollowHuskModel<E>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           E entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int maxTier = entity.getMaxUpgradeTier();
            float pulse = 0.78F + 0.16F * Mth.sin(ageInTicks * 0.14F);
            if (entity.getCastingTicks() > 0 || entity.isMiniBoss()) {
                pulse = 0.88F + 0.12F * Mth.sin(ageInTicks * 0.35F);
            }
            int accent = getTierAccentColor(maxTier, entity.isMiniBoss());
            float r = ((accent >> 16) & 0xFF) / 255.0F * pulse;
            float g = ((accent >> 8) & 0xFF) / 255.0F * pulse;
            float b = (accent & 0xFF) / 255.0F * pulse;
            float a = Math.min(1.0F, 0.86F + Math.min(5, maxTier) * 0.025F);

            VertexConsumer vc = buffer.getBuffer(GLOW);
            this.getParentModel().renderToBuffer(
                    poseStack, vc, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.colorFromFloat(a, r, g, b)
            );
        }
    }
}
