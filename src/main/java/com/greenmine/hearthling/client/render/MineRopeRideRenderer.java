package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.MineRopeRideEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Renders the copper-and-oak pulley trolley clamped to the overhead Mineshaft Rope
 * while a player zips along the shaft.
 */
public final class MineRopeRideRenderer extends EntityRenderer<MineRopeRideEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "mine_rope_ride"),
            "main"
    );
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            HearthlingMod.MOD_ID, "textures/block/ws_copper_trim.png"
    );

    private final ModelPart pulleyWheel;
    private final ModelPart gripHandle;

    public MineRopeRideRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        ModelPart root = ctx.bakeLayer(LAYER_LOCATION);
        this.pulleyWheel = root.getChild("pulley_wheel");
        this.gripHandle = root.getChild("grip_handle");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild(
                "pulley_wheel",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5F, -2.5F, -2.5F, 5.0F, 5.0F, 5.0F),
                PartPose.ZERO
        );
        root.addOrReplaceChild(
                "grip_handle",
                CubeListBuilder.create()
                        .texOffs(0, 6).addBox(-5.0F, 2.5F, -1.0F, 10.0F, 2.0F, 2.0F),
                PartPose.ZERO
        );
        return LayerDefinition.create(mesh, 16, 16);
    }

    @Override
    public ResourceLocation getTextureLocation(MineRopeRideEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(MineRopeRideEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // Position the pulley trolley right at overhead rope height above the riding player
        poseStack.translate(0.0F, 1.95F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getDescentDir().toYRot()));

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.gripHandle.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY);

        float spin = (entity.tickCount + partialTick) * 32.0F * entity.getTravelDir();
        poseStack.mulPose(Axis.XP.rotationDegrees(spin));
        this.pulleyWheel.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
