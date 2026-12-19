package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiAnimCurves.ToolSwingStyle;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.GripTransform;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.ItemGripStyle;
import com.greenmine.hearthling.item.MysticStaffItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;

/**
 * Shared held-item render layer for sculpted chibi rigs ({@link EarthlingModel} and
 * {@link HollowHuskModel}). Replaces vanilla {@code ItemInHandLayer} so that scaling
 * held tools up for readability never multiplies vanilla's {@code -0.625F} arm-pivot shift
 * and drags the weapon out of the sculpted stone fist.
 */
public class ChibiItemInHandLayer<T extends LivingEntity, M extends EntityModel<T> & ArmedModel>
        extends RenderLayer<T, M> {
    private final ItemInHandRenderer itemInHandRenderer;

    public ChibiItemInHandLayer(RenderLayerParent<T, M> parent, ItemInHandRenderer itemInHandRenderer) {
        super(parent);
        this.itemInHandRenderer = itemInHandRenderer;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       T entity, float limbSwing, float limbSwingAmount,
                       float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack rightItem = resolveRightHandItem(entity);
        ItemStack leftItem = resolveLeftHandItem(entity);
        if (rightItem.isEmpty() && leftItem.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        if (!rightItem.isEmpty()) {
            renderArmWithItem(entity, rightItem, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    HumanoidArm.RIGHT, poseStack, buffer, packedLight);
        }
        if (!leftItem.isEmpty()) {
            renderArmWithItem(entity, leftItem, ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    HumanoidArm.LEFT, poseStack, buffer, packedLight);
        }
        poseStack.popPose();
    }

    protected ItemStack resolveRightHandItem(T entity) {
        return entity.getMainHandItem();
    }

    protected ItemStack resolveLeftHandItem(T entity) {
        return entity.getOffhandItem();
    }

    protected void renderArmWithItem(T entity, ItemStack stack, ItemDisplayContext displayContext,
                                     HumanoidArm arm, PoseStack poseStack, MultiBufferSource buffer,
                                     int packedLight) {
        if (stack.isEmpty()) {
            return;
        }
        boolean isLeft = (arm == HumanoidArm.LEFT);
        ItemGripStyle gripStyle = classifyGripStyle(stack);
        GripTransform grip = ChibiHandGripMath.computeGrip(gripStyle, isLeft);

        poseStack.pushPose();
        this.getParentModel().translateToHand(arm, poseStack);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));

        // Apply small fist-centered offset BEFORE scaling so the grip handle stays inside the fist
        poseStack.translate(grip.tx(), grip.ty(), grip.tz());
        if (grip.rotXDeg() != 0.0F) {
            poseStack.mulPose(Axis.XP.rotationDegrees(grip.rotXDeg()));
        }
        if (grip.rotYDeg() != 0.0F) {
            poseStack.mulPose(Axis.YP.rotationDegrees(grip.rotYDeg()));
        }
        if (grip.rotZDeg() != 0.0F) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(grip.rotZDeg()));
        }
        poseStack.scale(grip.scale(), grip.scale(), grip.scale());

        this.itemInHandRenderer.renderItem(entity, stack, displayContext, isLeft, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    public static ItemGripStyle classifyGripStyle(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemGripStyle.ORB_OR_ITEM;
        }
        Item item = stack.getItem();
        if (item instanceof MysticStaffItem) {
            return ItemGripStyle.STAFF;
        }
        if (item instanceof BowItem) {
            return ItemGripStyle.BOW;
        }
        if (item instanceof FishingRodItem) {
            return ItemGripStyle.FISHING_ROD;
        }
        if (item instanceof SwordItem) {
            return ItemGripStyle.SWORD;
        }
        if (item instanceof DiggerItem) {
            return ItemGripStyle.HANDHELD_TOOL;
        }
        if (item instanceof BlockItem) {
            return ItemGripStyle.BLOCK;
        }
        return ItemGripStyle.ORB_OR_ITEM;
    }

    public static ToolSwingStyle classifySwingStyle(ItemStack stack) {
        if (stack.isEmpty()) {
            return ToolSwingStyle.UNARMED_SLAM;
        }
        Item item = stack.getItem();
        if (item instanceof MysticStaffItem) {
            return ToolSwingStyle.STAFF_PULSE;
        }
        if (item instanceof SwordItem) {
            return ToolSwingStyle.SWORD_SLASH;
        }
        if (item instanceof AxeItem) {
            return ToolSwingStyle.AXE_CHOP;
        }
        if (item instanceof PickaxeItem) {
            return ToolSwingStyle.PICKAXE_OVERHEAD;
        }
        if (item instanceof HoeItem) {
            return ToolSwingStyle.HOE_TILL;
        }
        if (item instanceof ShovelItem) {
            return ToolSwingStyle.SHOVEL_SCOOP;
        }
        if (item instanceof FishingRodItem) {
            return ToolSwingStyle.FISHING_CAST;
        }
        return ToolSwingStyle.UNARMED_SLAM;
    }
}
