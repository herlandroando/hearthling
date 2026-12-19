package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.entity.enemy.UmbralEnemyLogic.RushState;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import net.minecraft.client.model.HierarchicalModel;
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
 * High-detail stepped-voxel shadow spirit model matching the Umbral Wisp reference art:
 * recessed shadow face mask with notched glowing eyes, stepped obsidian shell & ear flanges,
 * curved flame-crest spire, multi-strand tapering smoke tendrils, and 6 independently tilted
 * orbiting obsidian cubes + floating voxel motes, with dedicated Rush wind-up/dash animations.
 */
public final class UmbralWispModel extends HierarchicalModel<UmbralWispEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "umbral_wisp"), "main");

    private final ModelPart root;
    private final ModelPart core;
    private final ModelPart tendrilCenter;
    private final ModelPart tendrilLeft;
    private final ModelPart tendrilRight;
    private final ModelPart orbitGroup;
    private final ModelPart[] orbitCubes;
    private final ModelPart orbitMotes;

    private static final float[][] CUBE_BASE_POS = {
            {-11.2F, 1.8F, -2.5F},
            {-13.2F, -2.4F, 2.2F},
            {11.2F, -0.4F, -2.0F},
            {13.0F, -4.0F, 2.4F},
            {-4.2F, 2.2F, 11.2F},
            {4.8F, -2.8F, -10.8F}
    };
    private static final float[][] CUBE_BASE_ROT = {
            {0.48F, 0.62F, 0.32F},
            {-0.55F, 0.35F, 0.72F},
            {0.52F, -0.58F, -0.36F},
            {-0.42F, -0.52F, 0.68F},
            {0.65F, 0.30F, -0.45F},
            {-0.35F, 0.75F, 0.40F}
    };

    public UmbralWispModel(ModelPart root) {
        this.root = root;
        this.core = root.getChild("core");
        this.tendrilCenter = this.core.getChild("tendril_center");
        this.tendrilLeft = this.core.getChild("tendril_left");
        this.tendrilRight = this.core.getChild("tendril_right");
        this.orbitGroup = root.getChild("orbit_group");
        this.orbitCubes = new ModelPart[6];
        for (int i = 0; i < 6; i++) {
            this.orbitCubes[i] = this.orbitGroup.getChild("orbit_cube_" + i);
        }
        this.orbitMotes = this.orbitGroup.getChild("orbit_motes");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition core = root.addOrReplaceChild(
                "core",
                CubeListBuilder.create()
                        // Recessed inner shadow core & notched eyes plane (front at z = -4.5)
                        .texOffs(0, 0).addBox(-5.0F, -5.0F, -4.5F, 10.0F, 10.0F, 9.0F)
                        // Stepped front/back outer bezel plates framing an 8x8 recessed face aperture
                        .texOffs(40, 0).addBox(-5.0F, -6.0F, -5.2F, 10.0F, 2.0F, 10.0F)
                        .texOffs(40, 0).addBox(-5.0F, 4.0F, -5.2F, 10.0F, 2.0F, 10.0F)
                        .texOffs(40, 14).addBox(-6.0F, -4.5F, -5.2F, 2.0F, 9.0F, 10.0F)
                        .texOffs(40, 14).addBox(4.0F, -4.5F, -5.2F, 2.0F, 9.0F, 10.0F)
                        // Stepped mid-shell band widening the cheeks & back
                        .texOffs(0, 22).addBox(-6.0F, -4.0F, -4.2F, 12.0F, 8.0F, 9.0F)
                        // Crown dome tiers
                        .texOffs(66, 14).addBox(-4.5F, -7.4F, -4.5F, 9.0F, 2.0F, 9.0F)
                        .texOffs(66, 26).addBox(-3.5F, -9.0F, -3.5F, 7.0F, 2.0F, 7.0F)
                        // Curved asymmetrical flame-crest spire
                        .texOffs(82, 0).addBox(-2.0F, -11.4F, -2.0F, 4.0F, 3.0F, 4.0F)
                        .texOffs(100, 0).addBox(-0.6F, -13.8F, -1.2F, 3.0F, 3.0F, 3.0F)
                        .texOffs(114, 0).addBox(0.5F, -15.4F, -0.5F, 2.0F, 2.0F, 2.0F)
                        // Stepped side ear flanges (2 tiers each side)
                        .texOffs(96, 26).addBox(-7.4F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F)
                        .texOffs(112, 26).addBox(-8.2F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F)
                        .texOffs(96, 26).addBox(5.4F, -2.5F, -2.5F, 2.0F, 5.0F, 5.0F)
                        .texOffs(112, 26).addBox(7.2F, -1.5F, -1.5F, 1.0F, 3.0F, 3.0F)
                        // Lower tapered chin steps
                        .texOffs(0, 42).addBox(-4.0F, 5.6F, -4.0F, 8.0F, 2.0F, 8.0F)
                        .texOffs(34, 42).addBox(-2.5F, 7.0F, -2.5F, 5.0F, 2.0F, 5.0F),
                PartPose.offset(0.0F, 11.8F, 0.0F)
        );

        // Multi-strand tapering smoke tendrils + detached bottom voxel motes
        core.addOrReplaceChild(
                "tendril_center",
                CubeListBuilder.create()
                        .texOffs(0, 56).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 3.0F, 3.0F)
                        .texOffs(14, 56).addBox(-1.0F, 2.6F, -0.8F, 2.0F, 3.0F, 2.0F)
                        .texOffs(24, 56).addBox(-0.4F, 5.2F, -0.4F, 1.0F, 3.0F, 1.0F)
                        .texOffs(56, 56).addBox(0.4F, 8.8F, 0.2F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(0.0F, 8.2F, 0.2F)
        );
        core.addOrReplaceChild(
                "tendril_left",
                CubeListBuilder.create()
                        .texOffs(14, 56).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                        .texOffs(24, 56).addBox(-0.2F, 2.6F, -0.4F, 1.0F, 3.0F, 1.0F)
                        .texOffs(56, 56).addBox(0.3F, 6.2F, -0.2F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(2.8F, 6.8F, 0.5F)
        );
        core.addOrReplaceChild(
                "tendril_right",
                CubeListBuilder.create()
                        .texOffs(14, 56).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F)
                        .texOffs(24, 56).addBox(-0.8F, 2.6F, -0.4F, 1.0F, 3.0F, 1.0F)
                        .texOffs(56, 56).addBox(-1.1F, 6.0F, 0.1F, 1.0F, 1.0F, 1.0F),
                PartPose.offset(-2.8F, 6.8F, -0.3F)
        );

        PartDefinition orbitGroup = root.addOrReplaceChild(
                "orbit_group",
                CubeListBuilder.create(),
                PartPose.offset(0.0F, 11.8F, 0.0F)
        );
        for (int i = 0; i < 6; i++) {
            boolean large = (i == 0 || i == 2);
            float half = large ? 1.5F : 1.0F;
            float size = large ? 3.0F : 2.0F;
            int u = large ? 32 : 46;
            orbitGroup.addOrReplaceChild(
                    "orbit_cube_" + i,
                    CubeListBuilder.create().texOffs(u, 56).addBox(-half, -half, -half, size, size, size),
                    PartPose.offsetAndRotation(
                            CUBE_BASE_POS[i][0], CUBE_BASE_POS[i][1], CUBE_BASE_POS[i][2],
                            CUBE_BASE_ROT[i][0], CUBE_BASE_ROT[i][1], CUBE_BASE_ROT[i][2]
                    )
            );
        }
        orbitGroup.addOrReplaceChild(
                "orbit_motes",
                CubeListBuilder.create()
                        .texOffs(56, 56).addBox(-9.0F, -6.5F, -2.0F, 1.0F, 1.0F, 1.0F)
                        .texOffs(56, 56).addBox(9.2F, -7.2F, 1.5F, 1.0F, 1.0F, 1.0F)
                        .texOffs(56, 56).addBox(-8.0F, 5.2F, -2.5F, 1.0F, 1.0F, 1.0F)
                        .texOffs(56, 56).addBox(8.4F, 4.8F, -2.2F, 1.0F, 1.0F, 1.0F)
                        .texOffs(56, 56).addBox(-4.8F, -11.5F, 1.8F, 1.0F, 1.0F, 1.0F)
                        .texOffs(56, 56).addBox(5.8F, -10.2F, -1.8F, 1.0F, 1.0F, 1.0F),
                PartPose.ZERO
        );

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(UmbralWispEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        RushState rush = entity.getRushState();
        float bob = Mth.sin(ageInTicks * 0.14F) * 1.25F;

        float corePitchOffset = 0.0F;
        float orbitRadiusScale = 1.0F;
        float orbitSpeed = 0.055F;
        float tendrilTrail = 0.22F;
        float cubeTrailZ = 0.0F;

        if (rush == RushState.WINDUP) {
            bob = Mth.sin(ageInTicks * 0.85F) * 0.55F;
            corePitchOffset = -0.35F;
            orbitRadiusScale = 0.72F;
            orbitSpeed = 0.22F;
            tendrilTrail = -0.18F;
        } else if (rush == RushState.DASHING) {
            bob = 0.0F;
            corePitchOffset = 0.48F;
            orbitRadiusScale = 0.90F;
            orbitSpeed = 0.28F;
            tendrilTrail = 1.15F;
            cubeTrailZ = 4.5F;
        } else if (rush == RushState.RECOVERING) {
            corePitchOffset = -0.16F;
            orbitRadiusScale = 1.12F;
            tendrilTrail = 0.45F;
        }

        this.core.y = 11.8F + bob;
        this.core.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.core.xRot = headPitch * ((float) Math.PI / 180.0F) * 0.45F + corePitchOffset;
        this.core.zRot = Mth.sin(ageInTicks * 0.09F) * 0.05F;

        this.orbitGroup.y = 11.8F + bob * 0.65F;
        this.orbitGroup.yRot = ageInTicks * orbitSpeed;
        this.orbitGroup.zRot = Mth.sin(ageInTicks * 0.06F) * 0.10F;

        for (int i = 0; i < 6; i++) {
            ModelPart cube = this.orbitCubes[i];
            float phase = ageInTicks * 0.12F + i * 1.1F;
            cube.x = CUBE_BASE_POS[i][0] * orbitRadiusScale;
            cube.y = CUBE_BASE_POS[i][1] * orbitRadiusScale + Mth.sin(phase) * 0.9F;
            cube.z = CUBE_BASE_POS[i][2] * orbitRadiusScale + cubeTrailZ;
            cube.xRot = CUBE_BASE_ROT[i][0] + ageInTicks * 0.03F * ((i % 2 == 0) ? 1.0F : -1.0F);
            cube.yRot = CUBE_BASE_ROT[i][1] + ageInTicks * 0.04F;
        }
        this.orbitMotes.yRot = -ageInTicks * 0.08F;

        this.tendrilCenter.xRot = tendrilTrail + Mth.sin(ageInTicks * 0.18F) * 0.22F;
        this.tendrilLeft.xRot = tendrilTrail + 0.08F + Mth.sin(ageInTicks * 0.18F + 1.1F) * 0.26F;
        this.tendrilLeft.zRot = -0.14F - Mth.cos(ageInTicks * 0.14F) * 0.08F;
        this.tendrilRight.xRot = tendrilTrail + 0.08F - Mth.sin(ageInTicks * 0.18F + 0.6F) * 0.26F;
        this.tendrilRight.zRot = 0.14F + Mth.cos(ageInTicks * 0.14F) * 0.08F;
    }
}
