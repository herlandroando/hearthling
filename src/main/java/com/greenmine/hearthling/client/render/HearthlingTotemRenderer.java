package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.entity.HearthlingTotemBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Renders the 3x3x4 Hearthling Totem mossy shrine with an animated floating amethyst crystal,
 * counter-rotating copper rune halo, and fullbright emissive glow pass.
 */
public final class HearthlingTotemRenderer implements BlockEntityRenderer<HearthlingTotemBlockEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            HearthlingMod.MOD_ID, "textures/entity/hearthling_totem.png"
    );
    private static final RenderType GLOW_RENDER_TYPE = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/hearthling_totem_glow.png")
    );

    private final HearthlingTotemModel model;

    public HearthlingTotemRenderer(BlockEntityRendererProvider.Context context) {
        this.model = new HearthlingTotemModel(context.bakeLayer(HearthlingTotemModel.LAYER_LOCATION));
    }

    @Override
    public void render(HearthlingTotemBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float ageTicks = 0.0F;
        if (blockEntity.getLevel() != null) {
            ageTicks = (blockEntity.getLevel().getGameTime() % 24000L) + partialTick;
        }

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.0D, 0.5D);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        VertexConsumer baseConsumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        model.render(poseStack, baseConsumer, packedLight, OverlayTexture.NO_OVERLAY, -1, ageTicks);

        float pulse = 0.84F + 0.16F * Mth.sin(ageTicks * 0.10F);
        int glowColor = FastColor.ARGB32.colorFromFloat(0.95F, pulse, pulse * 0.85F, 1.0F);
        VertexConsumer glowConsumer = bufferSource.getBuffer(GLOW_RENDER_TYPE);
        model.render(poseStack, glowConsumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowColor, ageTicks);

        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(HearthlingTotemBlockEntity blockEntity) {
        BlockPos pos = blockEntity.getBlockPos();
        return new AABB(
                pos.getX() - 1.5D, pos.getY(), pos.getZ() - 1.5D,
                pos.getX() + 2.5D, pos.getY() + 4.5D, pos.getZ() + 2.5D
        );
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
