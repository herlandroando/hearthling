package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.sim.SimActivity;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders the chibi anime Earthling golem girl with emissive amethyst accents, held tool,
 * smooth spring/landing squash-and-stretch, and 3D curved mossy vine tendrils when grappling.
 */
public final class EarthlingRenderer extends MobRenderer<EarthlingEntity, EarthlingModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/earthling.png");
    private static final ResourceLocation VINE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/earthling_vine.png");
    private static final ResourceLocation FISHING_HOOK_TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");

    public EarthlingRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new EarthlingModel(ctx.bakeLayer(EarthlingModel.LAYER_LOCATION)), 0.42F);
        this.addLayer(new EarthlingItemInHandLayer(this, ctx.getItemInHandRenderer()));
        this.addLayer(new EarthlingRoleAccessoryLayer(this));
        this.addLayer(new EarthlingGlowLayer(this));
    }

    private static final class EarthlingItemInHandLayer extends ChibiItemInHandLayer<EarthlingEntity, EarthlingModel> {
        EarthlingItemInHandLayer(RenderLayerParent<EarthlingEntity, EarthlingModel> parent,
                                 ItemInHandRenderer itemInHandRenderer) {
            super(parent, itemInHandRenderer);
        }

        @Override
        protected ItemStack resolveRightHandItem(EarthlingEntity entity) {
            boolean carryingOrb = entity.getSimActivity() == SimActivity.TRANSPORTING_MOB;
            return carryingOrb ? ItemStack.EMPTY : entity.getMainHandItem();
        }

        @Override
        protected ItemStack resolveLeftHandItem(EarthlingEntity entity) {
            if (entity.getActionAnim() == EarthlingActionAnim.EAT && !entity.getActionAnimItem().isEmpty()) {
                return entity.getActionAnimItem();
            }
            if (entity.getSimActivity() == SimActivity.TRANSPORTING_MOB) {
                return new ItemStack(ModItems.MOB_CAPTURE_ORB.get());
            }
            if (entity.getSimActivity() == SimActivity.MANAGING_STORAGE && !entity.getCarriedStorageDisplayItem().isEmpty()) {
                return entity.getCarriedStorageDisplayItem();
            }
            return entity.getOffhandItem();
        }
    }

    @Override
    public ResourceLocation getTextureLocation(EarthlingEntity entity) {
        return TEXTURE;
    }

    @Override
    protected RenderType getRenderType(EarthlingEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        ResourceLocation tex = this.getTextureLocation(entity);
        if (translucent) {
            return RenderType.itemEntityTranslucentCull(tex);
        }
        if (bodyVisible) {
            // Double-sided alpha cutout so feathered hair ribbons, ahoge, and 3D vine leaves render cleanly from all angles
            return RenderType.entityCutoutNoCull(tex);
        }
        return glowing ? RenderType.outline(tex) : null;
    }

    @Override
    protected void scale(EarthlingEntity entity, PoseStack poseStack, float partialTick) {
        // Model is built at 4x texel density (512x512 atlas); scale by 0.25 to exact chibi world size
        float[] sc = computeEntityScale(entity, partialTick);
        poseStack.scale(sc[0], sc[1], sc[0]);
    }

    private static float[] computeEntityScale(EarthlingEntity entity, float partialTick) {
        EarthlingAnimState anim = entity.getAnimState();
        float coil = anim.getSpringCoilWeight(partialTick);
        float land = anim.getLandingSquash(partialTick);
        float air = anim.getAirborneWeight(partialTick);
        float happy = anim.getHappyWeight(partialTick);
        float happyPhase = anim.getHappyPhase(partialTick);
        float rest = anim.getRestingWeight(partialTick);

        float squash = Math.max(Math.max(coil * 0.14F, land * 0.16F), rest * 0.04F);
        float happyStretch = happy * Math.abs(Mth.sin(happyPhase * 10.0F)) * 0.05F;
        float stretch = air * 0.06F + happyStretch;

        float sy = 0.25F * (1.0F - squash + stretch);
        float sxz = 0.25F * (1.0F + squash * 0.55F - stretch * 0.4F);
        return new float[]{sxz, sy};
    }

    @Override
    public void render(EarthlingEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);

        if (entity.isGrappleActive()) {
            renderMossyVineTendril(entity, partialTick, poseStack, buffer, packedLight);
        }
        if (entity.isFishingBobberActive()) {
            renderFishingLineAndBobber(entity, partialTick, poseStack, buffer, packedLight);
        }
        if (entity.hasActiveSpeechBubble()) {
            renderSpeechBubble(entity, poseStack, buffer, packedLight);
        }
    }

    private void renderSpeechBubble(EarthlingEntity entity, PoseStack poseStack,
                                    MultiBufferSource buffer, int packedLight) {
        String text = entity.getSpeechBubbleText();
        if (text == null || text.isEmpty()) return;
        double distSq = this.entityRenderDispatcher.distanceToSqr(entity);
        if (distSq > 48.0 * 48.0) return;

        EarthlingEntity.SpeechStyle style = entity.getSpeechBubbleStyle();
        int bgColor = switch (style) {
            case ALERT_RED -> 0xCC7F1D1D;
            case SCARED_BLUE -> 0xCC1E3A5F;
            case NORMAL -> 0xCC1E2430;
        };
        int textColor = switch (style) {
            case ALERT_RED -> 0xFFFFE4E6;
            case SCARED_BLUE -> 0xFFBAE6FD;
            case NORMAL -> 0xFFFEF3C7;
        };

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 0.92D, 0.0D);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.024F, -0.024F, 0.024F);

        Matrix4f mat = poseStack.last().pose();
        net.minecraft.client.gui.Font font = this.getFont();
        float halfW = font.width(text) / 2.0F;
        font.drawInBatch(text, -halfW, 0.0F, textColor, false, mat, buffer,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL, bgColor, 0xF000F0);
        poseStack.popPose();
    }

    private void renderFishingLineAndBobber(EarthlingEntity entity, float partialTick,
                                            PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Vec3 bobberWorld = entity.getFishingBobberPos();
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

        float yawDeg = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float[] sc = computeEntityScale(entity, partialTick);
        // Track the animated right hand + forward-upward rod tip inside forearm space
        Vector3f tip = this.getModel().computeHandPointInEntitySpace(
                HumanoidArm.RIGHT, sc[0], sc[1], yawDeg, 0.0F, 0.0F, -1.85F);
        Vec3 startLocal = new Vec3(tip.x, tip.y, tip.z);
        float bob = Mth.sin((entity.tickCount + partialTick) * 0.14F) * 0.03F;
        Vec3 endLocal = new Vec3(bobberWorld.x - ex, bobberWorld.y - ey + bob, bobberWorld.z - ez);
        if (endLocal.distanceToSqr(startLocal) < 0.04D) return;

        // 1. Curved fishing line
        poseStack.pushPose();
        VertexConsumer lineVc = buffer.getBuffer(RenderType.lineStrip());
        PoseStack.Pose linePose = poseStack.last();
        final int segments = 12;
        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3 p = startLocal.lerp(endLocal, t);
            float sag = Mth.sin(t * (float) Math.PI) * 0.14F;
            lineVc.addVertex(linePose, (float) p.x, (float) (p.y - sag), (float) p.z)
                    .setColor(24, 24, 28, 255)
                    .setNormal(linePose, 0.0F, 1.0F, 0.0F);
        }
        poseStack.popPose();

        // 2. Billboarded vanilla fishing bobber sprite at water surface
        poseStack.pushPose();
        poseStack.translate(endLocal.x, endLocal.y, endLocal.z);
        poseStack.scale(0.45F, 0.45F, 0.45F);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose bobPose = poseStack.last();
        VertexConsumer bobVc = buffer.getBuffer(RenderType.entityCutout(FISHING_HOOK_TEXTURE));
        bobVc.addVertex(bobPose, -0.5F, -0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(bobPose, 0.0F, 1.0F, 0.0F);
        bobVc.addVertex(bobPose, 0.5F, -0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 1.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(bobPose, 0.0F, 1.0F, 0.0F);
        bobVc.addVertex(bobPose, 0.5F, 0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(1.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(bobPose, 0.0F, 1.0F, 0.0F);
        bobVc.addVertex(bobPose, -0.5F, 0.5F, 0.0F).setColor(255, 255, 255, 255).setUv(0.0F, 0.0F)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(packedLight).setNormal(bobPose, 0.0F, 1.0F, 0.0F);
        poseStack.popPose();
    }

    private void renderMossyVineTendril(EarthlingEntity entity, float partialTick,
                                        PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Vec3 anchor = entity.getGrappleAnchor();
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

        // Anchor vine start cleanly at the animated left stone fist center
        float yawDeg = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float[] sc = computeEntityScale(entity, partialTick);
        Vector3f fist = this.getModel().computeHandPointInEntitySpace(
                HumanoidArm.LEFT, sc[0], sc[1], yawDeg, 0.0F, 0.0F, 0.0F);
        Vec3 startLocal = new Vec3(fist.x, fist.y, fist.z);
        Vec3 endLocal = new Vec3(anchor.x - ex, anchor.y - ey, anchor.z - ez);
        if (endLocal.distanceToSqr(startLocal) < 0.04) return;

        poseStack.pushPose();
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(VINE_TEXTURE));
        Matrix4f poseMat = poseStack.last().pose();
        Matrix3f normMat = poseStack.last().normal();

        final int segments = 12;
        final float halfWidth = 0.11F;
        float time = (entity.tickCount + partialTick) * 0.16F;

        Vec3 prev = startLocal;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3 p = startLocal.lerp(endLocal, t);
            // Gentle catenary sag + organic vine sway in middle
            float sag = Mth.sin(t * (float) Math.PI);
            p = p.add(
                    Mth.sin(time + t * 4.0F) * 0.045F * sag,
                    -0.16F * sag,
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

    @Override
    protected boolean shouldShowName(EarthlingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return false;
        return entity.distanceToSqr(mc.player) <= 144.0
                && (entity == mc.crosshairPickEntity || entity.getWorkState().isPausedError() || entity.hasCustomName());
    }

    @Override
    protected void renderNameTag(EarthlingEntity entity, Component displayName, PoseStack poseStack,
                                 MultiBufferSource buffer, int packedLight, float partialTick) {
        EarthlingWorkState state = entity.getWorkState();
        SimActivity simActivity = entity.getSimActivity();
        int mood = Math.round(entity.getMood());
        ChatFormatting color = state.isPausedError()
                ? ChatFormatting.GOLD
                : (mood < 30 ? ChatFormatting.YELLOW : ChatFormatting.GREEN);

        String stateKey = (!state.isPausedError() && entity.getActiveTaskMode().isBaseAutomationMode() && simActivity != SimActivity.NONE)
                ? simActivity.getTranslationKey()
                : state.getTranslationKey();

        String namePrefix = entity.hasCustomName() ? (entity.getCustomName().getString() + " ") : "";
        Component stateComp = entity.isGuardAlertActive()
                ? Component.literal("ALERT!").withStyle(ChatFormatting.RED)
                : (entity.isScared()
                    ? Component.literal("SCARED!").withStyle(ChatFormatting.AQUA)
                    : Component.translatable(stateKey).withStyle(ChatFormatting.WHITE));
        Component badge = Component.literal(namePrefix)
                .withStyle(entity.isGuardAlertActive() ? ChatFormatting.RED : ChatFormatting.AQUA)
                .append(Component.literal("[" + mood + "%] ").withStyle(color))
                .append(stateComp);
        super.renderNameTag(entity, badge, poseStack, buffer, packedLight, partialTick);
    }
}
