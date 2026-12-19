package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.block.MineShaftGateBlock;
import com.greenmine.hearthling.block.entity.MineShaftGateBlockEntity;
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
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Renders the 3x3x3 timber-and-deepslate Mine Shaft Gate entrance archway with
 * an emissive amethyst keystone crest and gently swaying warm brass lantern.
 */
public final class MineShaftGateRenderer implements BlockEntityRenderer<MineShaftGateBlockEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            HearthlingMod.MOD_ID, "textures/entity/mine_shaft_gate.png"
    );
    private static final RenderType GLOW_RENDER_TYPE = RenderType.eyes(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/mine_shaft_gate_glow.png")
    );

    private final MineShaftGateModel model;

    public MineShaftGateRenderer(BlockEntityRendererProvider.Context context) {
        this.model = new MineShaftGateModel(context.bakeLayer(MineShaftGateModel.LAYER_LOCATION));
    }

    @Override
    public void render(MineShaftGateBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        float ageTicks = 0.0F;
        if (blockEntity.getLevel() != null) {
            ageTicks = (blockEntity.getLevel().getGameTime() % 24000L) + partialTick;
        }

        Direction facing = Direction.NORTH;
        if (blockEntity.getBlockState().hasProperty(MineShaftGateBlock.FACING)) {
            facing = blockEntity.getBlockState().getValue(MineShaftGateBlock.FACING);
        }

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.0D, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));

        VertexConsumer baseConsumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        model.render(poseStack, baseConsumer, packedLight, OverlayTexture.NO_OVERLAY, -1, ageTicks);

        float pulse = 0.88F + 0.12F * Mth.sin(ageTicks * 0.09F);
        int glowColor = FastColor.ARGB32.colorFromFloat(0.95F, pulse, pulse, 1.0F);
        VertexConsumer glowConsumer = bufferSource.getBuffer(GLOW_RENDER_TYPE);
        model.render(poseStack, glowConsumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowColor, ageTicks);

        poseStack.popPose();

        String gateName = blockEntity.getGateName();
        if (gateName != null && !gateName.isBlank()) {
            WorkStationRenderer.renderFloatingNameplate(
                    blockEntity.getBlockPos(), gateName, 0xFF38BDF8, 2.90D, poseStack, bufferSource);
        }
    }

    @Override
    public AABB getRenderBoundingBox(MineShaftGateBlockEntity blockEntity) {
        BlockPos pos = blockEntity.getBlockPos();
        return new AABB(
                pos.getX() - 2.0D, pos.getY(), pos.getZ() - 2.0D,
                pos.getX() + 3.0D, pos.getY() + 3.5D, pos.getZ() + 3.0D
        );
    }

    @Override
    public int getViewDistance() {
        return 80;
    }
}
