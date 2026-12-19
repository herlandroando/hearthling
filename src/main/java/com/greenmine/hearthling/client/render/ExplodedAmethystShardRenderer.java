package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.enemy.ExplodedAmethystShardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Renders spinning, full-bright {@link ExplodedAmethystShardEntity} projectiles along their trajectory.
 */
public final class ExplodedAmethystShardRenderer extends EntityRenderer<ExplodedAmethystShardEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/exploded_amethyst_shard.png");

    public ExplodedAmethystShardRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
    }

    @Override
    public ResourceLocation getTextureLocation(ExplodedAmethystShardEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(ExplodedAmethystShardEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.15F, 0.0F);

        Vec3 vel = entity.getDeltaMovement();
        if (vel.lengthSqr() > 1.0E-5D) {
            float yaw = (float) (Mth.atan2(vel.x, vel.z) * (180.0 / Math.PI));
            double horiz = Math.sqrt(vel.x * vel.x + vel.z * vel.z);
            float pitch = (float) (Mth.atan2(vel.y, horiz) * (180.0 / Math.PI));
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - pitch));
        }

        poseStack.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * 24.0F));
        poseStack.scale(0.55F, 0.55F, 0.55F);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        ExplodedAmethystShardModel.render(poseStack, vc, 0xF000F0, OverlayTexture.NO_OVERLAY);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
