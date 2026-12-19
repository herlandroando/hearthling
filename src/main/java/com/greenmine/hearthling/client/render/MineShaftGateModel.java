package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 3x3x3 weathered oak & mossy deepslate mine entrance archway model for the Mine Shaft Gate,
 * featuring an emissive carved amethyst keystone crest and gently swaying brass miner's lantern.
 */
public final class MineShaftGateModel {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "mine_shaft_gate"),
            "main"
    );

    private final ModelPart root;
    private final ModelPart arch;
    private final ModelPart lantern;

    public MineShaftGateModel(ModelPart root) {
        this.root = root;
        this.arch = root.getChild("arch");
        this.lantern = root.getChild("lantern");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition arch = root.addOrReplaceChild(
                "arch",
                CubeListBuilder.create()
                        // Subtle mossy cobblestone threshold strip across the 2-block doorway
                        .texOffs(0, 108).addBox(-16.0F, -1.0F, -9.0F, 32.0F, 1.0F, 18.0F)
                        // Left mossy deepslate brick footing
                        .texOffs(0, 0).addBox(-26.0F, -6.0F, -6.0F, 12.0F, 6.0F, 12.0F)
                        .texOffs(50, 0).addBox(-25.0F, -12.0F, -5.0F, 10.0F, 6.0F, 10.0F)
                        .texOffs(92, 0).addBox(-20.0F, -4.0F, -5.0F, 8.0F, 4.0F, 10.0F)
                        // Right mossy deepslate brick footing
                        .texOffs(0, 0).addBox(14.0F, -6.0F, -6.0F, 12.0F, 6.0F, 12.0F)
                        .texOffs(50, 0).addBox(15.0F, -12.0F, -5.0F, 10.0F, 6.0F, 10.0F)
                        .texOffs(92, 0).addBox(12.0F, -4.0F, -5.0F, 8.0F, 4.0F, 10.0F)
                        // Left & Right weathered oak support posts
                        .texOffs(0, 20).addBox(-24.0F, -38.0F, -4.0F, 8.0F, 26.0F, 8.0F)
                        .texOffs(0, 20).addBox(16.0F, -38.0F, -4.0F, 8.0F, 26.0F, 8.0F)
                        // Iron/copper reinforcement bands on posts
                        .texOffs(34, 20).addBox(-24.5F, -18.0F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(34, 20).addBox(-24.5F, -22.0F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(34, 20).addBox(15.5F, -18.0F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(34, 20).addBox(15.5F, -22.0F, -4.5F, 9.0F, 2.0F, 9.0F)
                        // Overhanging top oak crossbeam
                        .texOffs(0, 56).addBox(-29.0F, -44.0F, -4.0F, 58.0F, 8.0F, 8.0F)
                        // Front-to-back cross-tie timber beams over each post
                        .texOffs(0, 74).addBox(-24.0F, -44.0F, -11.0F, 8.0F, 8.0F, 22.0F)
                        .texOffs(0, 74).addBox(16.0F, -44.0F, -11.0F, 8.0F, 8.0F, 22.0F)
                        // Carved deepslate keystone + glowing amethyst rune crest
                        .texOffs(88, 74).addBox(-5.0F, -45.0F, -5.0F, 10.0F, 10.0F, 10.0F)
                        // Copper bracket hook on right inner post
                        .texOffs(130, 74).addBox(11.0F, -35.0F, -1.0F, 5.0F, 2.0F, 2.0F),
                PartPose.ZERO
        );

        // Angled copper-bracketed knee braces connecting posts to header beam
        arch.addOrReplaceChild(
                "knee_left",
                CubeListBuilder.create().texOffs(62, 74).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offsetAndRotation(-14.5F, -34.5F, 0.0F, 0.0F, 0.0F, Mth.PI / 4.0F)
        );
        arch.addOrReplaceChild(
                "knee_right",
                CubeListBuilder.create().texOffs(62, 74).addBox(-3.0F, -3.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.offsetAndRotation(14.5F, -34.5F, 0.0F, 0.0F, 0.0F, Mth.PI / 4.0F)
        );

        // Hanging brass miner's lantern pivoted beneath the right copper hook
        root.addOrReplaceChild(
                "lantern",
                CubeListBuilder.create()
                        .texOffs(146, 74).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F)
                        .texOffs(130, 82).addBox(-3.0F, 5.0F, -3.0F, 6.0F, 2.0F, 6.0F)
                        .texOffs(156, 82).addBox(-2.0F, 7.0F, -2.0F, 4.0F, 5.0F, 4.0F)
                        .texOffs(130, 82).addBox(-3.0F, 12.0F, -3.0F, 6.0F, 2.0F, 6.0F),
                PartPose.offset(12.5F, -33.0F, 0.0F)
        );

        return LayerDefinition.create(mesh, 256, 256);
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay,
                       int color, float ageTicks) {
        lantern.zRot = Mth.sin(ageTicks * 0.055F) * 0.055F;
        lantern.xRot = Mth.cos(ageTicks * 0.042F) * 0.03F;
        root.render(poseStack, consumer, packedLight, packedOverlay, color);
    }
}
