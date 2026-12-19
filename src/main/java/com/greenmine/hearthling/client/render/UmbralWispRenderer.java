package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.RushState;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

/**
 * Renderer for Tier 1 Umbral Wisp with detailed stepped-voxel geometry,
 * emissive notched amethyst eyes, tendril aura, and Rush skill glow flare.
 */
public final class UmbralWispRenderer extends MobRenderer<UmbralWispEntity, UmbralWispModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/umbral_wisp.png");
    private static final RenderType GLOW = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/umbral_wisp_glow.png"));

    public UmbralWispRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new UmbralWispModel(ctx.bakeLayer(UmbralWispModel.LAYER_LOCATION)), 0.40F);
        this.addLayer(new WispGlowLayer(this));
    }

    @Override
    protected void scale(UmbralWispEntity entity, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.84F, 0.84F, 0.84F);
    }

    @Override
    public ResourceLocation getTextureLocation(UmbralWispEntity entity) {
        return TEXTURE;
    }

    private static final class WispGlowLayer extends RenderLayer<UmbralWispEntity, UmbralWispModel> {
        WispGlowLayer(RenderLayerParent<UmbralWispEntity, UmbralWispModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           UmbralWispEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            RushState rush = entity.getRushState();
            float r = 0.88F + 0.12F * Mth.sin(ageInTicks * 0.12F);
            float g = 0.72F;
            float b = 1.0F;
            float a = 0.90F;

            if (rush == RushState.WINDUP) {
                float pulse = 0.75F + 0.25F * Mth.sin(ageInTicks * 0.85F);
                r = 1.0F;
                g = 0.55F * pulse;
                b = 1.0F;
                a = 1.0F;
            } else if (rush == RushState.DASHING) {
                r = 1.0F;
                g = 0.88F;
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
