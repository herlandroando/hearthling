package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.Locale;

/**
 * Renders the destructible Amethyst Rift Crystal spires with pulsing emissive glow,
 * emergence pop-in scale, and an overhead countdown timer indicating imminent shard detonation.
 */
public final class AmethystCrystalRenderer extends LivingEntityRenderer<AmethystCrystalEntity, AmethystCrystalModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/amethyst_crystal.png");
    private static final RenderType GLOW = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/amethyst_crystal_glow.png"));

    public AmethystCrystalRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new AmethystCrystalModel(ctx.bakeLayer(AmethystCrystalModel.LAYER_LOCATION)), 0.42F);
        this.addLayer(new CrystalGlowLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(AmethystCrystalEntity entity) {
        return TEXTURE;
    }

    @Override
    protected boolean shouldShowName(AmethystCrystalEntity entity) {
        return false;
    }

    @Override
    protected void scale(AmethystCrystalEntity entity, PoseStack poseStack, float partialTick) {
        float emerge = Mth.clamp((entity.tickCount + partialTick) / 8.0F, 0.15F, 1.0F);
        int rem = entity.getRemainingTicks();
        int total = entity.getTotalTicks();
        float frac = 1.0F - (rem / (float) Math.max(1, total));
        float pulse = (frac > 0.5F)
                ? 1.0F + Mth.sin((entity.tickCount + partialTick) * (0.35F + frac * 0.45F)) * 0.09F * frac
                : 1.0F;
        float sxz = 0.48F * emerge * pulse;
        float sy = 0.48F * emerge * (1.0F + (pulse - 1.0F) * 0.6F);
        poseStack.scale(sxz, sy, sxz);
    }

    @Override
    public void render(AmethystCrystalEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        renderCountdownBadge(entity, partialTick, poseStack, buffer);
    }

    private void renderCountdownBadge(AmethystCrystalEntity entity, float partialTick,
                                      PoseStack poseStack, MultiBufferSource buffer) {
        if (this.entityRenderDispatcher.distanceToSqr(entity) > 40.0D * 40.0D) return;
        int rem = Math.max(0, entity.getRemainingTicks());
        float secs = Math.max(0.0F, (rem - partialTick) / 20.0F);
        String text = String.format(Locale.ROOT, "%.1fs", secs);

        boolean urgent = rem <= 30;
        int bgColor = urgent ? 0xCC7F1D1D : 0xCC2E1065;
        int textColor = urgent ? 0xFFFCA5A5 : 0xFFE9D5FF;

        poseStack.pushPose();
        poseStack.translate(0.0D, entity.getBbHeight() + 0.35D, 0.0D);
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        poseStack.scale(-0.025F, -0.025F, 0.025F);

        Matrix4f mat = poseStack.last().pose();
        Font font = this.getFont();
        float halfW = font.width(text) / 2.0F;
        font.drawInBatch(text, -halfW, 0.0F, textColor, false, mat, buffer,
                Font.DisplayMode.NORMAL, bgColor, 0xF000F0);
        poseStack.popPose();
    }

    private static final class CrystalGlowLayer extends RenderLayer<AmethystCrystalEntity, AmethystCrystalModel> {
        CrystalGlowLayer(RenderLayerParent<AmethystCrystalEntity, AmethystCrystalModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           AmethystCrystalEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            int rem = entity.getRemainingTicks();
            int total = entity.getTotalTicks();
            float urgency = 1.0F - (rem / (float) Math.max(1, total));
            float pulse = 0.72F + 0.28F * Mth.sin(ageInTicks * (0.20F + urgency * 0.50F));

            float r = Mth.lerp(urgency, 0.75F, 1.0F) * pulse;
            float g = Mth.lerp(urgency, 0.45F, 0.28F) * pulse;
            float b = Mth.lerp(urgency, 1.0F, 0.75F);

            VertexConsumer vc = buffer.getBuffer(GLOW);
            this.getParentModel().renderToBuffer(
                    poseStack, vc, 0xF000F0, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.colorFromFloat(0.95F, r, g, b)
            );
        }
    }
}
