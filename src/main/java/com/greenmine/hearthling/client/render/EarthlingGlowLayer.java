package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/**
 * Emissive layer illuminating the Earthling's amethyst eyes, front crystal bang shimmer,
 * and collar amethyst gem softly in dark caves, pulsing brighter during Copper-Spring Resonance.
 */
public final class EarthlingGlowLayer extends RenderLayer<EarthlingEntity, EarthlingModel> {
    private static final RenderType GLOW_RENDER_TYPE = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/earthling_glow.png")
    );

    public EarthlingGlowLayer(RenderLayerParent<EarthlingEntity, EarthlingModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       EarthlingEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        GolemLiftMode lift = entity.getLiftMode();
        float pulse = 0.58F + 0.14F * Mth.sin(ageInTicks * 0.10F);
        if (lift == GolemLiftMode.SPRING_COIL || lift == GolemLiftMode.SPRING_BOUNCE) {
            pulse = 0.95F;
        } else if (entity.getActionAnim() == EarthlingActionAnim.CAST) {
            pulse = 0.96F;
        } else if (entity.getActionAnim() == EarthlingActionAnim.HAPPY || entity.getActionAnim() == EarthlingActionAnim.EAT) {
            pulse = 0.86F + 0.10F * Mth.sin(ageInTicks * 0.28F);
        } else if (entity.getWorkState() == EarthlingWorkState.RESTING) {
            pulse = 0.44F + 0.08F * Mth.sin(ageInTicks * 0.06F);
        } else if (entity.getWorkState() == EarthlingWorkState.PAUSED_LOW_MOOD) {
            pulse = 0.30F;
        }
        VertexConsumer consumer = buffer.getBuffer(GLOW_RENDER_TYPE);
        float r = pulse;
        float g = pulse * 0.78F;
        float b = 1.0F;
        float a = 0.85F;

        if (entity.isGuardAlertActive()) {
            // Bright pulsing RED enemy signal glow!
            float redPulse = 0.75F + 0.25F * Mth.sin(ageInTicks * 0.55F);
            r = 1.0F;
            g = 0.10F * redPulse;
            b = 0.10F * redPulse;
            a = 0.98F;
        } else if (entity.isScared()) {
            // Flickering cold blue glow when scared in darkness
            float bluePulse = 0.55F + 0.25F * Mth.sin(ageInTicks * 0.45F);
            r = 0.30F;
            g = 0.50F * bluePulse;
            b = 1.0F;
            a = 0.85F;
        } else if (entity.getActionAnim() == EarthlingActionAnim.CAST) {
            float castPulse = 0.78F + 0.22F * Mth.sin(ageInTicks * 0.45F);
            r = 0.85F * castPulse;
            g = 0.55F * castPulse;
            b = 1.0F;
            a = 0.95F;
        } else if (entity.hasAnyMysticBuff()) {
            float buffPulse = 0.65F + 0.15F * Mth.sin(ageInTicks * 0.22F);
            r = 0.72F * buffPulse;
            g = 0.92F * buffPulse;
            b = 1.0F;
            a = 0.88F;
        }

        this.getParentModel().renderToBuffer(
                poseStack,
                consumer,
                0xF000F0,
                OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.colorFromFloat(a, r, g, b)
        );
    }
}
