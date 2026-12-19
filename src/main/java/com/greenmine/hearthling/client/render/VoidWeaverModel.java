package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.RibbonNode;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.ActionState;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.Phase;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.List;

/**
 * High-detail 1024x1024 sculpted rig matching The Void Weaver concept art (~3.75 blocks tall at 0.25x scale):
 * - Pointed hooded cowl & draped scarf shadowing a 3-eyed obsidian mask
 * - Jagged black-iron spoke-halo behind the head with purple rim glow
 * - Weathered oxidized-copper & cracked slate pauldrons with square copper trim plates
 * - Verdigris-copper chestplate over glowing purple-seamed shadow ribs, square buckle, and layered hip tassets
 * - Four articulated segmented shadow-stone arms with elbow joints, cuffs, clawed fingers, and palm focal sparks
 * - Tattered alpha-cutout void robes dissolving into swirling smoke ribbons, floating voxel motes, and 6 orbiting amethyst crystals
 */
public final class VoidWeaverModel extends HierarchicalModel<VoidWeaverEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_weaver"), "main");

    private static final float TEX = 1024.0F;

    private static final UvRect UV_MASK_FRONT = new UvRect(2, 2, 254, 254);
    private static final UvRect UV_HOOD_FABRIC = new UvRect(258, 2, 510, 254);
    private static final UvRect UV_CHEST_FRONT = new UvRect(514, 2, 766, 254);
    private static final UvRect UV_PAULDRON = new UvRect(770, 2, 1022, 254);

    private static final UvRect UV_BELT = new UvRect(2, 258, 254, 510);
    private static final UvRect UV_TASSET = new UvRect(258, 258, 510, 510);
    private static final UvRect UV_ARM_SEGMENT = new UvRect(514, 258, 766, 510);
    private static final UvRect UV_HALO_IRON = new UvRect(770, 258, 1022, 510);

    private static final UvRect UV_TATTERED_ROBE = new UvRect(2, 514, 254, 766);
    private static final UvRect UV_OBSIDIAN = new UvRect(258, 514, 510, 766);
    private static final UvRect UV_PATINA = new UvRect(514, 514, 766, 766);
    private static final UvRect UV_BRONZE = new UvRect(770, 514, 1022, 766);

    private static final UvRect UV_PALM_SPARK = new UvRect(2, 770, 126, 894);
    private static final UvRect UV_CRYSTAL = new UvRect(130, 770, 254, 894);
    private static final UvRect UV_SMOKE = new UvRect(258, 770, 382, 894);
    private static final UvRect UV_SLATE = new UvRect(386, 770, 510, 894);

    private static final Mesh MESH_HEAD = buildHeadMesh();
    private static final Mesh MESH_HALO = buildHaloMesh();
    private static final Mesh MESH_TORSO = buildTorsoMesh();
    private static final Mesh MESH_TASSET_FRONT = buildTassetMesh(10.0F, 13.0F, 24.0F);
    private static final Mesh MESH_TASSET_SIDE = buildSideTassetMesh(13.0F, 16.0F, 25.0F);
    private static final Mesh MESH_ROBE_SKIRT = buildRobeSkirtMesh();
    private static final Mesh MESH_SMOKE_VORTEX = buildSmokeVortexMesh();
    private static final Mesh MESH_CRYSTAL_RING = buildCrystalRingMesh();
    private static final Mesh MESH_UPPER_ARM = buildUpperArmMesh();
    private static final Mesh MESH_FOREARM_CLAWS = buildForearmClawsMesh();

    private final ModelPart root;
    private final ModelPart bodyRoot;
    private final ModelPart head;
    private final ModelPart halo;
    private final ModelPart torso;
    private final ModelPart tassetFrontL;
    private final ModelPart tassetFrontR;
    private final ModelPart tassetSideL;
    private final ModelPart tassetSideR;
    private final ModelPart robeSkirt;
    private final ModelPart smokeVortex;
    private final ModelPart crystalRing;

    private final ModelPart upperRightArm;
    private final ModelPart upperRightForearm;
    private final ModelPart upperRightPalm;
    private final ModelPart upperLeftArm;
    private final ModelPart upperLeftForearm;
    private final ModelPart upperLeftPalm;
    private final ModelPart lowerRightArm;
    private final ModelPart lowerRightForearm;
    private final ModelPart lowerRightPalm;
    private final ModelPart lowerLeftArm;
    private final ModelPart lowerLeftForearm;
    private final ModelPart lowerLeftPalm;

    public VoidWeaverModel(ModelPart root) {
        this.root = root;
        this.bodyRoot = root.getChild("body_root");
        this.head = bodyRoot.getChild("head");
        this.halo = bodyRoot.getChild("halo");
        this.torso = bodyRoot.getChild("torso");
        this.tassetFrontL = torso.getChild("tasset_front_l");
        this.tassetFrontR = torso.getChild("tasset_front_r");
        this.tassetSideL = torso.getChild("tasset_side_l");
        this.tassetSideR = torso.getChild("tasset_side_r");
        this.robeSkirt = torso.getChild("robe_skirt");
        this.smokeVortex = bodyRoot.getChild("smoke_vortex");
        this.crystalRing = bodyRoot.getChild("crystal_ring");

        this.upperRightArm = bodyRoot.getChild("upper_right_arm");
        this.upperRightForearm = upperRightArm.getChild("upper_right_forearm");
        this.upperRightPalm = upperRightForearm.getChild("palm");

        this.upperLeftArm = bodyRoot.getChild("upper_left_arm");
        this.upperLeftForearm = upperLeftArm.getChild("upper_left_forearm");
        this.upperLeftPalm = upperLeftForearm.getChild("palm");

        this.lowerRightArm = bodyRoot.getChild("lower_right_arm");
        this.lowerRightForearm = lowerRightArm.getChild("lower_right_forearm");
        this.lowerRightPalm = lowerRightForearm.getChild("palm");

        this.lowerLeftArm = bodyRoot.getChild("lower_left_arm");
        this.lowerLeftForearm = lowerLeftArm.getChild("lower_left_forearm");
        this.lowerLeftPalm = lowerLeftForearm.getChild("palm");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder empty = CubeListBuilder.create();

        PartDefinition bodyRoot = root.addOrReplaceChild("body_root", empty, PartPose.ZERO);
        bodyRoot.addOrReplaceChild("head", empty, PartPose.offset(0.0F, -128.0F, -2.0F));
        bodyRoot.addOrReplaceChild("halo", empty, PartPose.offset(0.0F, -158.0F, 16.0F));

        PartDefinition torso = bodyRoot.addOrReplaceChild("torso", empty, PartPose.ZERO);
        torso.addOrReplaceChild("tasset_front_l", empty, PartPose.offsetAndRotation(9.0F, -64.0F, -10.5F, -0.18F, -0.10F, -0.12F));
        torso.addOrReplaceChild("tasset_front_r", empty, PartPose.offsetAndRotation(-9.0F, -64.0F, -10.5F, -0.18F, 0.10F, 0.12F));
        torso.addOrReplaceChild("tasset_side_l", empty, PartPose.offsetAndRotation(17.5F, -64.0F, 0.0F, 0.0F, 0.0F, -0.26F));
        torso.addOrReplaceChild("tasset_side_r", empty, PartPose.offsetAndRotation(-17.5F, -64.0F, 0.0F, 0.0F, 0.0F, 0.26F));
        torso.addOrReplaceChild("robe_skirt", empty, PartPose.offset(0.0F, -62.0F, 0.0F));

        bodyRoot.addOrReplaceChild("smoke_vortex", empty, PartPose.offset(0.0F, -18.0F, 0.0F));
        bodyRoot.addOrReplaceChild("crystal_ring", empty, PartPose.offset(0.0F, -14.0F, 0.0F));

        PartDefinition uRArm = bodyRoot.addOrReplaceChild("upper_right_arm", empty, PartPose.offset(-26.0F, -114.0F, -1.0F));
        PartDefinition uRFore = uRArm.addOrReplaceChild("upper_right_forearm", empty, PartPose.offset(0.0F, 26.0F, 0.0F));
        uRFore.addOrReplaceChild("palm", empty, PartPose.offset(0.0F, 28.0F, -2.0F));

        PartDefinition uLArm = bodyRoot.addOrReplaceChild("upper_left_arm", empty, PartPose.offset(26.0F, -114.0F, -1.0F));
        PartDefinition uLFore = uLArm.addOrReplaceChild("upper_left_forearm", empty, PartPose.offset(0.0F, 26.0F, 0.0F));
        uLFore.addOrReplaceChild("palm", empty, PartPose.offset(0.0F, 28.0F, -2.0F));

        PartDefinition lRArm = bodyRoot.addOrReplaceChild("lower_right_arm", empty, PartPose.offset(-20.0F, -84.0F, -3.0F));
        PartDefinition lRFore = lRArm.addOrReplaceChild("lower_right_forearm", empty, PartPose.offset(0.0F, 24.0F, 0.0F));
        lRFore.addOrReplaceChild("palm", empty, PartPose.offset(0.0F, 28.0F, -2.0F));

        PartDefinition lLArm = bodyRoot.addOrReplaceChild("lower_left_arm", empty, PartPose.offset(20.0F, -84.0F, -3.0F));
        PartDefinition lLFore = lLArm.addOrReplaceChild("lower_left_forearm", empty, PartPose.offset(0.0F, 24.0F, 0.0F));
        lLFore.addOrReplaceChild("palm", empty, PartPose.offset(0.0F, 28.0F, -2.0F));

        return LayerDefinition.create(mesh, 1024, 1024);
    }

    private static Mesh buildHeadMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv hoodUv = BoxUv.uniform(UV_HOOD_FABRIC);

        // Recessed 3-eyed mask face
        b.addTaperedBox(0, -34.0F, 0, 22.0F, 24.0F, 0, -2.0F, 0, 20.0F, 22.0F,
                new BoxUv(UV_MASK_FRONT, UV_HOOD_FABRIC, UV_HOOD_FABRIC, UV_HOOD_FABRIC, UV_HOOD_FABRIC, UV_HOOD_FABRIC));

        // Layered hood cowl framing the mask (top peak + side drapes + back mantle)
        b.addTaperedBox(0, -44.0F, 3.0F, 12.0F, 14.0F, 0, -34.0F, 1.5F, 28.0F, 28.0F, hoodUv);
        b.addTaperedBox(0, -34.0F, 6.0F, 28.0F, 18.0F, 0, 2.0F, 7.0F, 32.0F, 18.0F, hoodUv);
        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addTaperedBox(side * 13.5F, -34.0F, -2.0F, 5.5F, 22.0F, side * 15.0F, 1.0F, -1.0F, 6.0F, 24.0F, hoodUv);
        }

        // Draped thick neck cowl / scarf collar
        b.addTaperedBox(0, -4.0F, 0.0F, 26.0F, 24.0F, 0, 7.0F, 0.0F, 34.0F, 26.0F, hoodUv);
        return b.build();
    }

    private static Mesh buildHaloMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);

        // Continuous 16-segment beveled black-iron ring with inner purple rim glow
        int ringSegs = 16;
        float rInner = 34.0F;
        float rOuter = 42.5F;
        float halfZ = 2.1F;
        for (int i = 0; i < ringSegs; i++) {
            double a0 = (Math.PI * 2.0 * i) / ringSegs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / ringSegs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float ix0 = c0 * rInner, iy0 = s0 * rInner;
            float ox0 = c0 * rOuter, oy0 = s0 * rOuter;
            float ix1 = c1 * rInner, iy1 = s1 * rInner;
            float ox1 = c1 * rOuter, oy1 = s1 * rOuter;

            // Front (-Z) and Back (+Z) faces mapped so UV bottom purple rim sits along the inner edge
            b.addQuadRaw(ox0, oy0, -halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v0(),
                    ix0, iy0, -halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v1(),
                    ix1, iy1, -halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v1(),
                    ox1, oy1, -halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v0());
            b.addQuadRaw(ox1, oy1, halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v0(),
                    ix1, iy1, halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v1(),
                    ix0, iy0, halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v1(),
                    ox0, oy0, halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v0());
            // Outer rim & inner rim faces
            b.addQuadRaw(ox0, oy0, halfZ, UV_SLATE.u0(), UV_SLATE.v0(),
                    ox0, oy0, -halfZ, UV_SLATE.u0(), UV_SLATE.v1(),
                    ox1, oy1, -halfZ, UV_SLATE.u1(), UV_SLATE.v1(),
                    ox1, oy1, halfZ, UV_SLATE.u1(), UV_SLATE.v0());
            b.addQuadRaw(ix1, iy1, halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v1(),
                    ix1, iy1, -halfZ, UV_HALO_IRON.u0(), UV_HALO_IRON.v1(),
                    ix0, iy0, -halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v1(),
                    ix0, iy0, halfZ, UV_HALO_IRON.u1(), UV_HALO_IRON.v1());
        }

        // 12 true radial iron spikes protruding outward from the halo ring
        int spikes = 12;
        for (int i = 0; i < spikes; i++) {
            double ang = (Math.PI * 2.0 * i) / spikes;
            float rx = (float) Math.cos(ang), ry = (float) Math.sin(ang);
            float tx = -ry, ty = rx;
            float baseR = rOuter - 0.5F;
            float tipR = rOuter + ((i % 2 == 0) ? 18.5F : 10.5F);
            float baseW = (i % 2 == 0) ? 3.0F : 2.1F;
            float tipW = baseW * 0.55F;
            float zB = 1.7F;
            float zT = 1.1F;

            float bLx = rx * baseR - tx * baseW, bLy = ry * baseR - ty * baseW;
            float bRx = rx * baseR + tx * baseW, bRy = ry * baseR + ty * baseW;
            float tLx = rx * tipR - tx * tipW, tLy = ry * tipR - ty * tipW;
            float tRx = rx * tipR + tx * tipW, tRy = ry * tipR + ty * tipW;

            b.addQuadRaw(tLx, tLy, -zT, UV_SLATE.u0(), UV_SLATE.v0(),
                    bLx, bLy, -zB, UV_SLATE.u0(), UV_SLATE.v1(),
                    bRx, bRy, -zB, UV_SLATE.u1(), UV_SLATE.v1(),
                    tRx, tRy, -zT, UV_SLATE.u1(), UV_SLATE.v0());
            b.addQuadRaw(tRx, tRy, zT, UV_SLATE.u0(), UV_SLATE.v0(),
                    bRx, bRy, zB, UV_SLATE.u0(), UV_SLATE.v1(),
                    bLx, bLy, zB, UV_SLATE.u1(), UV_SLATE.v1(),
                    tLx, tLy, zT, UV_SLATE.u1(), UV_SLATE.v0());
            b.addQuadRaw(tLx, tLy, zT, UV_SLATE.u0(), UV_SLATE.v0(),
                    bLx, bLy, zB, UV_SLATE.u0(), UV_SLATE.v1(),
                    bLx, bLy, -zB, UV_SLATE.u1(), UV_SLATE.v1(),
                    tLx, tLy, -zT, UV_SLATE.u1(), UV_SLATE.v0());
            b.addQuadRaw(tRx, tRy, -zT, UV_SLATE.u0(), UV_SLATE.v0(),
                    bRx, bRy, -zB, UV_SLATE.u0(), UV_SLATE.v1(),
                    bRx, bRy, zB, UV_SLATE.u1(), UV_SLATE.v1(),
                    tRx, tRy, zT, UV_SLATE.u1(), UV_SLATE.v0());
            b.addQuadRaw(tLx, tLy, zT, UV_SLATE.u0(), UV_SLATE.v0(),
                    tLx, tLy, -zT, UV_SLATE.u0(), UV_SLATE.v1(),
                    tRx, tRy, -zT, UV_SLATE.u1(), UV_SLATE.v1(),
                    tRx, tRy, zT, UV_SLATE.u1(), UV_SLATE.v0());
        }
        return b.build();
    }

    private static Mesh buildTorsoMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN);
        BoxUv patUv = BoxUv.uniform(UV_PATINA);
        BoxUv bronzeUv = BoxUv.uniform(UV_BRONZE);
        BoxUv hoodUv = BoxUv.uniform(UV_HOOD_FABRIC);

        // Chestplate + ribbed shadow-stone abdomen
        b.addTaperedBox(0, -124.0F, 0, 36.0F, 22.0F, 0, -76.0F, 0, 27.0F, 18.0F,
                new BoxUv(UV_CHEST_FRONT, UV_OBSIDIAN, UV_OBSIDIAN, UV_OBSIDIAN, UV_PATINA, null));
        b.addTaperedBox(0, -76.0F, 0, 27.0F, 18.0F, 0, -64.0F, 0, 29.0F, 19.0F,
                new BoxUv(UV_BELT, UV_OBSIDIAN, UV_BRONZE, UV_BRONZE, UV_BRONZE, UV_BRONZE));

        // Layered tattered mantle shawl over upper back & chest shoulders
        b.addTaperedBox(0, -128.0F, 4.0F, 40.0F, 18.0F, 0, -96.0F, 7.0F, 44.0F, 14.0F, hoodUv);

        // Broad stepped oxidized-copper & cracked slate pauldrons (2 tiered plates per side)
        for (float side : new float[]{-1.0F, 1.0F}) {
            float px = side * 26.0F;
            b.addTaperedBox(px - side * 2.0F, -133.0F, 0.0F, 18.0F, 22.0F, px + side * 3.0F, -116.0F, 0.0F, 22.0F, 24.0F,
                    new BoxUv(UV_PAULDRON, UV_PAULDRON, UV_PAULDRON, UV_PAULDRON, UV_PATINA, UV_OBSIDIAN));
            b.addTaperedBox(px + side * 4.0F, -118.0F, 0.0F, 17.0F, 20.0F, px + side * 6.0F, -104.0F, 0.0F, 19.0F, 21.0F,
                    new BoxUv(UV_TASSET, UV_TASSET, UV_PAULDRON, UV_PAULDRON, UV_BRONZE, UV_OBSIDIAN));
            // Square corner copper rivet blocks
            b.addBox(px - side * 5.0F, -125.0F, -12.5F, 6.0F, 6.0F, 2.5F, patUv);
            b.addBox(px - side * 5.5F, -125.5F, -13.0F, 7.0F, 2.0F, 2.5F, bronzeUv);
        }
        return b.build();
    }

    private static Mesh buildTassetMesh(float topW, float botW, float len) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, topW, 2.6F, 0, len, 0, botW, 2.8F, BoxUv.uniform(UV_TASSET));
        return b.build();
    }

    private static Mesh buildSideTassetMesh(float topD, float botD, float len) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, 2.8F, topD, 0, len, 0, 3.0F, botD, BoxUv.uniform(UV_TASSET));
        return b.build();
    }

    private static Mesh buildRobeSkirtMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Front/Back/Side flared tattered cloth ribbons (double-sided alpha cutout hem)
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, -9.5F, 14.0F, 0.7F, 0.0F),
                new RibbonNode(0.0F, 24.0F, -13.0F, 18.0F, 0.6F, 0.5F),
                new RibbonNode(0.0F, 50.0F, -17.5F, 23.0F, 0.4F, 1.0F)
        ), 1, 0, 0, 0, 0, -1, UV_TATTERED_ROBE, UV_TATTERED_ROBE, null);

        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, 9.5F, 15.0F, 0.7F, 0.0F),
                new RibbonNode(0.0F, 26.0F, 14.0F, 20.0F, 0.6F, 0.5F),
                new RibbonNode(0.0F, 54.0F, 20.0F, 25.0F, 0.4F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_TATTERED_ROBE, UV_TATTERED_ROBE, null);

        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addCurvedRibbon(List.of(
                    new RibbonNode(side * 14.0F, 0.0F, 0.0F, 11.0F, 0.6F, 0.0F),
                    new RibbonNode(side * 20.0F, 25.0F, 1.0F, 15.0F, 0.5F, 0.5F),
                    new RibbonNode(side * 26.0F, 52.0F, 3.0F, 18.0F, 0.4F, 1.0F)
            ), 0, 0, 1, side, 0, 0, UV_TATTERED_ROBE, UV_TATTERED_ROBE, null);
        }
        return b.build();
    }

    private static Mesh buildSmokeVortexMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv smokeUv = BoxUv.uniform(UV_SMOKE);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN);

        // Swirling tapering void-smoke tail + detached dark voxel motes
        b.addTaperedBox(0.0F, -4.0F, 0.0F, 20.0F, 20.0F, 3.0F, 18.0F, 2.0F, 11.0F, 11.0F, smokeUv);
        b.addTaperedBox(3.0F, 18.0F, 2.0F, 11.0F, 11.0F, -4.0F, 34.0F, -2.0F, 4.0F, 4.0F, smokeUv);

        // Floating voxel cubes around the lower vortex matching concept art
        b.addBox(-19.0F, 6.0F, -10.0F, 4.5F, 4.5F, 4.5F, obsUv);
        b.addBox(16.0F, 12.0F, -12.0F, 3.8F, 3.8F, 3.8F, obsUv);
        b.addBox(-11.0F, 24.0F, 11.0F, 3.2F, 3.2F, 3.2F, obsUv);
        b.addBox(12.0F, 22.0F, 10.0F, 4.0F, 4.0F, 4.0F, obsUv);
        return b.build();
    }

    private static Mesh buildCrystalRingMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv cryUv = BoxUv.uniform(UV_CRYSTAL);

        // 6 faceted double-pointed amethyst crystals hovering around lower robes
        double[] angles = {0.35, 1.35, 2.45, 3.45, 4.55, 5.55};
        double[] radii = {24.0, 28.0, 23.0, 27.0, 24.0, 26.0};
        float[] heights = {-4.0F, 8.0F, -8.0F, 14.0F, 2.0F, -6.0F};
        float[] scales = {1.15F, 0.90F, 1.05F, 0.85F, 1.20F, 0.95F};

        for (int i = 0; i < angles.length; i++) {
            float cx = (float) (Math.cos(angles[i]) * radii[i]);
            float cz = (float) (Math.sin(angles[i]) * radii[i]);
            float cy = heights[i];
            float s = scales[i];
            b.addTaperedBox(cx, cy - 9.0F * s, cz, 1.2F * s, 1.2F * s, cx, cy, cz, 7.2F * s, 7.2F * s, cryUv);
            b.addTaperedBox(cx, cy, cz, 7.2F * s, 7.2F * s, cx, cy + 9.0F * s, cz, 1.2F * s, 1.2F * s, cryUv);
        }
        return b.build();
    }

    private static Mesh buildUpperArmMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv segUv = BoxUv.uniform(UV_ARM_SEGMENT);
        BoxUv bronzeUv = BoxUv.uniform(UV_BRONZE);
        // Segmented stone upper arm + elbow collar
        b.addTaperedBox(0, -2.0F, 0, 9.5F, 9.5F, 0, 26.0F, 0, 8.6F, 8.6F, segUv);
        b.addTaperedBox(0, 22.0F, 0, 9.8F, 9.8F, 0, 27.5F, 0, 9.8F, 9.8F, bronzeUv);
        return b.build();
    }

    private static Mesh buildForearmClawsMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv segUv = BoxUv.uniform(UV_ARM_SEGMENT);
        BoxUv patUv = BoxUv.uniform(UV_PATINA);
        BoxUv palmUv = BoxUv.uniform(UV_PALM_SPARK);

        b.addTaperedBox(0, 0.0F, 0, 9.2F, 9.2F, 0, 22.0F, 0, 8.4F, 8.4F, segUv);
        // Oxidized copper wrist cuff
        b.addTaperedBox(0, 17.5F, 0, 10.0F, 10.0F, 0, 22.5F, 0, 10.2F, 10.2F, patUv);
        // Clawed hand + glowing palm star-spark
        b.addTaperedBox(0, 22.5F, -1.0F, 9.2F, 7.2F, 0, 30.0F, -1.5F, 8.2F, 5.4F,
                new BoxUv(palmUv.front(), segUv.back(), segUv.right(), segUv.left(), segUv.top(), segUv.bottom()));
        for (float fx : new float[]{-3.2F, 0.0F, 3.2F}) {
            b.addTaperedBox(fx, 29.5F, -1.5F, 2.2F, 2.2F, fx * 1.15F, 36.0F, -3.5F, 0.9F, 0.9F, segUv);
        }
        return b.build();
    }

    @Override
    public ModelPart root() {
        return root;
    }

    /**
     * Populates the 4 palm positions in model-render space (post-EntityRenderer scaling)
     * so VoidWeaverRenderer can draw taut glowing cat's-cradle threads directly between all four hands.
     */
    public void samplePalmPositions(PoseStack baseStack, Vector3f outUR, Vector3f outUL, Vector3f outLR, Vector3f outLL) {
        samplePartOrigin(baseStack, outUR, bodyRoot, upperRightArm, upperRightForearm, upperRightPalm);
        samplePartOrigin(baseStack, outUL, bodyRoot, upperLeftArm, upperLeftForearm, upperLeftPalm);
        samplePartOrigin(baseStack, outLR, bodyRoot, lowerRightArm, lowerRightForearm, lowerRightPalm);
        samplePartOrigin(baseStack, outLL, bodyRoot, lowerLeftArm, lowerLeftForearm, lowerLeftPalm);
    }

    private static void samplePartOrigin(PoseStack baseStack, Vector3f out, ModelPart... chain) {
        baseStack.pushPose();
        for (ModelPart part : chain) {
            part.translateAndRotate(baseStack);
        }
        Matrix4f mat = baseStack.last().pose();
        Vector4f v = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(mat);
        out.set(v.x, v.y, v.z);
        baseStack.popPose();
    }

    @Override
    public void setupAnim(VoidWeaverEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        Phase phase = entity.getCurrentPhase();
        ActionState action = entity.getActionState();
        float speed = switch (phase) {
            case WAITING -> 0.045F;
            case PHASE_1_THREADS_OF_DUSK -> 0.095F;
            case PHASE_2_LIGHT_SNUFF -> 0.14F;
            case PHASE_3_ECLIPSE_ABYSS -> 0.21F;
        };

        float hover = Mth.sin(ageInTicks * 0.075F) * 5.0F;
        if (action == ActionState.DYING) {
            float deathP = com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            float tremor = (1.5F + deathP * 5.5F) * Mth.sin(ageInTicks * (1.8F + deathP * 2.2F));
            this.bodyRoot.y = hover + tremor * 0.6F;
            this.bodyRoot.x = tremor;
        } else if (action == ActionState.PHASE_TRANSITION) {
            float tremor = 2.6F * Mth.sin(ageInTicks * 2.4F);
            this.bodyRoot.y = hover - 4.0F + tremor * 0.4F;
            this.bodyRoot.x = tremor;
        } else if (phase == Phase.PHASE_3_ECLIPSE_ABYSS && action != ActionState.AWAKENING) {
            this.bodyRoot.y = hover + Mth.sin(ageInTicks * 0.22F) * 2.0F;
            this.bodyRoot.x = Mth.sin(ageInTicks * 1.4F) * 0.65F;
        } else {
            this.bodyRoot.y = hover;
            this.bodyRoot.x = 0.0F;
        }

        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F) * 0.85F;
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F) * 0.55F;

        float haloSpin = switch (action) {
            case AWAKENING -> speed * 3.8F;
            case PHASE_TRANSITION -> speed * 5.2F;
            case DYING -> 0.45F + com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks()) * 0.95F;
            case SILK_LANCE, CRYSTAL_NOVA -> speed * 1.4F;
            default -> speed * 0.45F;
        };
        this.halo.zRot = ageInTicks * haloSpin;

        float haloScale = switch (action) {
            case AWAKENING -> 0.85F + 0.35F * com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeAwakeningProgress(entity.getAwakenTicks());
            case PHASE_TRANSITION -> 1.28F + 0.08F * Mth.sin(ageInTicks * 0.7F);
            case DYING -> 1.15F + 0.55F * com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            default -> phase == Phase.PHASE_3_ECLIPSE_ABYSS ? 1.14F : 1.0F;
        };
        this.halo.xScale = haloScale;
        this.halo.yScale = haloScale;

        this.smokeVortex.yRot = ageInTicks * speed * (action == ActionState.DYING ? 2.4F : 0.8F);
        this.crystalRing.y = -14.0F + Mth.cos(ageInTicks * 0.09F) * 2.5F;
        this.crystalRing.yRot = -ageInTicks * speed * (action == ActionState.PHASE_TRANSITION || action == ActionState.DYING ? 2.6F : 0.9F);
        float crystalScale = switch (action) {
            case CRYSTAL_NOVA -> 1.38F;
            case AWAKENING -> 0.65F + 0.60F * com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeAwakeningProgress(entity.getAwakenTicks());
            case PHASE_TRANSITION -> 1.45F;
            case DYING -> 1.25F + 0.95F * com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            default -> phase == Phase.PHASE_3_ECLIPSE_ABYSS ? 1.15F : 1.0F;
        };
        this.crystalRing.xScale = crystalScale;
        this.crystalRing.zScale = crystalScale;

        float sway = Mth.sin(ageInTicks * speed) * 0.08F;
        this.robeSkirt.xRot = 0.06F + sway;
        this.tassetFrontL.xRot = -0.18F + sway * 0.6F;
        this.tassetFrontR.xRot = -0.18F - sway * 0.6F;

        float weave = Mth.sin(ageInTicks * speed);
        float weaveAlt = Mth.cos(ageInTicks * speed);

        if (action == ActionState.AWAKENING) {
            float p = com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeAwakeningProgress(entity.getAwakenTicks());
            this.head.xRot = 0.35F - p * 0.72F;
            float spread = 0.25F + p * 1.18F;
            this.upperRightArm.setRotation(-0.15F - p * 0.45F, 0.0F, spread);
            this.upperRightForearm.setRotation(-0.20F, 0.0F, 0.08F);
            this.upperLeftArm.setRotation(-0.15F - p * 0.45F, 0.0F, -spread);
            this.upperLeftForearm.setRotation(-0.20F, 0.0F, -0.08F);

            this.lowerRightArm.setRotation(-0.25F - p * 0.35F, 0.15F, 0.18F + p * 0.85F);
            this.lowerRightForearm.setRotation(-0.25F, 0.0F, 0.0F);
            this.lowerLeftArm.setRotation(-0.25F - p * 0.35F, -0.15F, -(0.18F + p * 0.85F));
            this.lowerLeftForearm.setRotation(-0.25F, 0.0F, 0.0F);
        } else if (action == ActionState.PHASE_TRANSITION) {
            this.head.xRot = -0.42F + Mth.sin(ageInTicks * 0.9F) * 0.08F;
            this.upperRightArm.setRotation(-0.32F, 0.0F, 1.52F + Mth.sin(ageInTicks * 0.8F) * 0.10F);
            this.upperRightForearm.setRotation(-0.12F, 0.0F, 0.18F);
            this.upperLeftArm.setRotation(-0.32F, 0.0F, -1.52F - Mth.sin(ageInTicks * 0.8F) * 0.10F);
            this.upperLeftForearm.setRotation(-0.12F, 0.0F, -0.18F);

            this.lowerRightArm.setRotation(-0.48F, 0.0F, 1.15F);
            this.lowerRightForearm.setRotation(-0.18F, 0.0F, 0.05F);
            this.lowerLeftArm.setRotation(-0.48F, 0.0F, -1.15F);
            this.lowerLeftForearm.setRotation(-0.18F, 0.0F, -0.05F);
        } else if (action == ActionState.DYING) {
            float deathP = com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic.computeDeathProgress(entity.getDeathSequenceTicks());
            this.head.xRot = -0.58F + Mth.sin(ageInTicks * 1.4F) * 0.12F;
            this.upperRightArm.setRotation(-0.20F, 0.0F, 1.35F + deathP * 0.45F);
            this.upperRightForearm.setRotation(-0.08F, 0.0F, 0.25F);
            this.upperLeftArm.setRotation(-0.20F, 0.0F, -(1.35F + deathP * 0.45F));
            this.upperLeftForearm.setRotation(-0.08F, 0.0F, -0.25F);

            this.lowerRightArm.setRotation(-0.38F, 0.0F, 1.05F + deathP * 0.40F);
            this.lowerRightForearm.setRotation(-0.10F, 0.0F, 0.12F);
            this.lowerLeftArm.setRotation(-0.38F, 0.0F, -(1.05F + deathP * 0.40F));
            this.lowerLeftForearm.setRotation(-0.10F, 0.0F, -0.12F);
        } else if (action == ActionState.SILK_LANCE || action == ActionState.WEAVE_CAST) {
            // Dramatic cat's-cradle casting pose matching concept art
            this.upperRightArm.setRotation(-0.55F, 0.12F, 0.92F + weave * 0.10F);
            this.upperRightForearm.setRotation(-0.65F, 0.0F, -0.35F);
            this.upperLeftArm.setRotation(-0.55F, -0.12F, -0.92F - weave * 0.10F);
            this.upperLeftForearm.setRotation(-0.65F, 0.0F, 0.35F);

            this.lowerRightArm.setRotation(-0.85F, 0.25F, 0.42F);
            this.lowerRightForearm.setRotation(-0.75F, -0.25F, -0.15F);
            this.lowerLeftArm.setRotation(-0.85F, -0.25F, -0.42F);
            this.lowerLeftForearm.setRotation(-0.75F, 0.25F, 0.15F);
        } else if (action == ActionState.CRYSTAL_NOVA) {
            this.upperRightArm.setRotation(-0.25F, 0.0F, 1.35F);
            this.upperRightForearm.setRotation(-0.20F, 0.0F, 0.10F);
            this.upperLeftArm.setRotation(-0.25F, 0.0F, -1.35F);
            this.upperLeftForearm.setRotation(-0.20F, 0.0F, -0.10F);

            this.lowerRightArm.setRotation(-0.45F, 0.0F, 0.95F);
            this.lowerRightForearm.setRotation(-0.30F, 0.0F, 0.0F);
            this.lowerLeftArm.setRotation(-0.45F, 0.0F, -0.95F);
            this.lowerLeftForearm.setRotation(-0.30F, 0.0F, 0.0F);
        } else {
            // Iconic resting/floating puppeteer pose
            this.upperRightArm.setRotation(-0.38F + weave * 0.16F, 0.08F, 0.78F + weaveAlt * 0.10F);
            this.upperRightForearm.setRotation(-0.55F, 0.0F, -0.25F);
            this.upperLeftArm.setRotation(-0.38F - weave * 0.16F, -0.08F, -0.78F - weaveAlt * 0.10F);
            this.upperLeftForearm.setRotation(-0.55F, 0.0F, 0.25F);

            this.lowerRightArm.setRotation(-0.72F + weaveAlt * 0.14F, 0.22F, 0.34F);
            this.lowerRightForearm.setRotation(-0.62F, -0.20F, -0.10F);
            this.lowerLeftArm.setRotation(-0.72F - weaveAlt * 0.14F, -0.22F, -0.34F);
            this.lowerLeftForearm.setRotation(-0.62F, 0.20F, 0.10F);
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        float a = FastColor.ARGB32.alpha(color) / 255.0F;
        float r = FastColor.ARGB32.red(color) / 255.0F;
        float g = FastColor.ARGB32.green(color) / 255.0F;
        float b = FastColor.ARGB32.blue(color) / 255.0F;

        poseStack.pushPose();
        this.bodyRoot.translateAndRotate(poseStack);

        renderPart(poseStack, this.head, MESH_HEAD, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.halo, MESH_HALO, vc, packedLight, packedOverlay, r, g, b, a);

        poseStack.pushPose();
        this.torso.translateAndRotate(poseStack);
        MESH_TORSO.render(poseStack, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.tassetFrontL, MESH_TASSET_FRONT, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.tassetFrontR, MESH_TASSET_FRONT, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.tassetSideL, MESH_TASSET_SIDE, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.tassetSideR, MESH_TASSET_SIDE, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.robeSkirt, MESH_ROBE_SKIRT, vc, packedLight, packedOverlay, r, g, b, a);
        poseStack.popPose();

        renderPart(poseStack, this.smokeVortex, MESH_SMOKE_VORTEX, vc, packedLight, packedOverlay, r, g, b, a);
        renderPart(poseStack, this.crystalRing, MESH_CRYSTAL_RING, vc, packedLight, packedOverlay, r, g, b, a);

        renderArmPair(poseStack, this.upperRightArm, this.upperRightForearm, vc, packedLight, packedOverlay, r, g, b, a);
        renderArmPair(poseStack, this.upperLeftArm, this.upperLeftForearm, vc, packedLight, packedOverlay, r, g, b, a);
        renderArmPair(poseStack, this.lowerRightArm, this.lowerRightForearm, vc, packedLight, packedOverlay, r, g, b, a);
        renderArmPair(poseStack, this.lowerLeftArm, this.lowerLeftForearm, vc, packedLight, packedOverlay, r, g, b, a);

        poseStack.popPose();
    }

    private static void renderArmPair(PoseStack poseStack, ModelPart upper, ModelPart fore,
                                      VertexConsumer vc, int light, int overlay,
                                      float r, float g, float b, float a) {
        poseStack.pushPose();
        upper.translateAndRotate(poseStack);
        MESH_UPPER_ARM.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.pushPose();
        fore.translateAndRotate(poseStack);
        MESH_FOREARM_CLAWS.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.popPose();
        poseStack.popPose();
    }

    private static void renderPart(PoseStack poseStack, ModelPart part, Mesh mesh,
                                   VertexConsumer vc, int light, int overlay,
                                   float r, float g, float b, float a) {
        poseStack.pushPose();
        part.translateAndRotate(poseStack);
        mesh.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.popPose();
    }
}
