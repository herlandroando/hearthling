package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.settlement.WorkAreaType;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Matrix4f;

/**
 * Renders subtle Dark-Astral floating nameplates above named Job Tool Blocks when the player
 * is nearby or directly targeting the block, without replacing static baked block models.
 */
public final class WorkStationRenderer implements BlockEntityRenderer<WorkStationBlockEntity> {
    public WorkStationRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(WorkStationBlockEntity blockEntity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        String name = blockEntity.getStationName();
        if (name == null || name.isBlank()) return;

        WorkAreaType type = blockEntity.getStationType();
        int accent = type != null ? type.getMapColor() : 0xFF67E8F9;
        String label = blockEntity.isCopperBoostActive() ? (name + " [Cu]") : name;
        renderFloatingNameplate(blockEntity.getBlockPos(), label, accent, nameplateYOffset(type), poseStack, bufferSource);
    }

    public static double nameplateYOffset(WorkAreaType type) {
        if (type == null) return 1.32D;
        return switch (type) {
            case BARN -> 1.08D;
            case BLACKSMITH, FORESTRY -> 1.24D;
            case STORAGE, FARM -> 1.32D;
            case BUILDING -> 1.38D;
            case SHRINE -> 1.60D;
            case COOK, FISHING, GUARD -> 1.70D;
        };
    }

    public static void renderFloatingNameplate(BlockPos pos, String label, int textColor, double yOffset,
                                               PoseStack poseStack, MultiBufferSource bufferSource) {
        if (pos == null || label == null || label.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        double distSqr = mc.player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        boolean lookedAt = mc.hitResult instanceof BlockHitResult bhr && pos.equals(bhr.getBlockPos());
        if (distSqr > (lookedAt ? 100.0D : 30.25D)) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5D, yOffset, 0.5D);
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        poseStack.scale(-0.022F, -0.022F, 0.022F);

        Matrix4f mat = poseStack.last().pose();
        Font font = mc.font;
        Component comp = Component.literal(label);
        float halfW = font.width(comp) / 2.0F;
        font.drawInBatch(comp, -halfW, 0.0F, textColor, false, mat, bufferSource,
                Font.DisplayMode.NORMAL, 0xB80E1019, 0xF000F0);
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(WorkStationBlockEntity blockEntity) {
        BlockPos pos = blockEntity.getBlockPos();
        return new AABB(
                pos.getX() - 0.5D, pos.getY(), pos.getZ() - 0.5D,
                pos.getX() + 1.5D, pos.getY() + 2.0D, pos.getZ() + 1.5D
        );
    }

    @Override
    public int getViewDistance() {
        return 32;
    }
}
