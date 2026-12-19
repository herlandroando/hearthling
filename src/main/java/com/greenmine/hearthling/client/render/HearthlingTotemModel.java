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
 * 3x3x4 voxel shrine model for the Hearthling Totem:
 * stepped mossy deepslate base, 4 carved corner rune pillars, central copper hearth,
 * floating faceted amethyst crystal, and counter-rotating segmented copper-and-stone rune halo.
 */
public final class HearthlingTotemModel {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "hearthling_totem"),
            "main"
    );

    private static final float CRYSTAL_BASE_Y = -42.0F;

    private final ModelPart root;
    private final ModelPart base;
    private final ModelPart crystal;
    private final ModelPart halo;

    public HearthlingTotemModel(ModelPart root) {
        this.root = root;
        this.base = root.getChild("base");
        this.crystal = root.getChild("crystal");
        this.halo = root.getChild("halo");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition base = root.addOrReplaceChild(
                "base",
                CubeListBuilder.create()
                        // Lower 3x3 stepped mossy stone foundation (48x6x48 px)
                        .texOffs(0, 0).addBox(-24.0F, -6.0F, -24.0F, 48.0F, 6.0F, 48.0F)
                        // Upper stepped mossy stone tier (36x5x36 px)
                        .texOffs(0, 56).addBox(-18.0F, -11.0F, -18.0F, 36.0F, 5.0F, 36.0F)
                        // Central stepped copper-and-stone hearth altar
                        .texOffs(146, 56).addBox(-9.0F, -14.0F, -9.0F, 18.0F, 3.0F, 18.0F)
                        .texOffs(146, 78).addBox(-7.0F, -17.0F, -7.0F, 14.0F, 3.0F, 14.0F)
                        .texOffs(146, 96).addBox(-6.0F, -20.0F, -6.0F, 12.0F, 3.0F, 12.0F)
                        .texOffs(220, 0).addBox(-4.0F, -24.0F, -4.0F, 8.0F, 5.0F, 8.0F),
                PartPose.ZERO
        );

        // Four carved corner rune pillars with copper trims and mossy tops
        int[][] pillarOffsets = {
                {-16, -16},
                {16, -16},
                {-16, 16},
                {16, 16}
        };
        for (int i = 0; i < pillarOffsets.length; i++) {
            float px = pillarOffsets[i][0];
            float pz = pillarOffsets[i][1];
            base.addOrReplaceChild(
                    "pillar_" + i,
                    CubeListBuilder.create()
                            .texOffs(194, 22).addBox(-4.0F, -14.0F, -4.0F, 8.0F, 3.0F, 8.0F)
                            .texOffs(194, 0).addBox(-3.0F, -28.0F, -3.0F, 6.0F, 14.0F, 6.0F)
                            .texOffs(194, 34).addBox(-4.0F, -30.0F, -4.0F, 8.0F, 2.0F, 8.0F)
                            .texOffs(194, 46).addBox(-3.0F, -32.0F, -3.0F, 6.0F, 2.0F, 6.0F),
                    PartPose.offset(px, 0.0F, pz)
            );
        }

        // Floating faceted amethyst crystal core
        root.addOrReplaceChild(
                "crystal",
                CubeListBuilder.create()
                        .texOffs(0, 100).addBox(-4.0F, -6.0F, -4.0F, 8.0F, 12.0F, 8.0F)
                        .texOffs(34, 100).addBox(-3.0F, -10.0F, -3.0F, 6.0F, 4.0F, 6.0F)
                        .texOffs(34, 100).addBox(-3.0F, 6.0F, -3.0F, 6.0F, 4.0F, 6.0F)
                        .texOffs(60, 100).addBox(-2.0F, -13.0F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(60, 100).addBox(-2.0F, 10.0F, -2.0F, 4.0F, 3.0F, 4.0F),
                PartPose.offset(0.0F, CRYSTAL_BASE_Y, 0.0F)
        );

        // Segmented 8-node copper-and-stone rune halo orbiting the crystal
        PartDefinition halo = root.addOrReplaceChild(
                "halo",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, CRYSTAL_BASE_Y, 0.0F)
        );
        for (int i = 0; i < 8; i++) {
            float angle = i * (Mth.TWO_PI / 8.0F);
            halo.addOrReplaceChild(
                    "halo_seg_" + i,
                    CubeListBuilder.create()
                            .texOffs(0, 122).addBox(-5.0F, -1.0F, 11.5F, 5.0F, 2.0F, 3.0F)
                            .texOffs(18, 122).addBox(0.0F, -2.0F, 11.0F, 4.0F, 4.0F, 4.0F),
                    PartPose.rotation(0.0F, angle, 0.0F)
            );
        }

        return LayerDefinition.create(mesh, 256, 256);
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay,
                       int color, float ageTicks) {
        float bob = Mth.sin(ageTicks * 0.075F) * 2.0F;
        crystal.y = CRYSTAL_BASE_Y - bob;
        crystal.yRot = ageTicks * 0.025F;

        halo.y = CRYSTAL_BASE_Y - bob * 0.45F;
        halo.yRot = -ageTicks * 0.018F;
        halo.xRot = Mth.sin(ageTicks * 0.04F) * 0.06F;
        halo.zRot = Mth.cos(ageTicks * 0.035F) * 0.06F;

        root.render(poseStack, consumer, packedLight, packedOverlay, color);
    }
}
