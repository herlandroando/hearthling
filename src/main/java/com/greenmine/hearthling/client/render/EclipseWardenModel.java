package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.RibbonNode;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic.ActionState;
import com.greenmine.hearthling.entity.enemy.WardenKinematics;
import com.greenmine.hearthling.entity.enemy.WardenKinematics.ArmIkResult;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * High-detail sculpted obsidian-and-copper knight rig for the Eclipse Warden (~2.55 blocks tall at 0.25x scale):
 * - Ground-anchored bodyRoot -> pelvis (hips at y=-36) -> torso (waist pivot) + independent grounded legs
 * - Articulated Void Halberd mounted on a dedicated halberdPivot with axial grip-slide
 * - Analytical 2-bone left-arm IK so the left gauntlet tracks the halberd shaft during two-handed stances & attacks
 * - Full Windup -> Strike -> Hit-Stop -> Recovery poses with smooth partialTick interpolation & secondary cape/tasset motion
 */
public final class EclipseWardenModel extends HierarchicalModel<EclipseWardenEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "eclipse_warden"), "main");

    private static final float TEX = 1024.0F;
    private static final float HIP_Y = -36.0F;
    private static final float LEFT_SHOULDER_X = 21.5F;
    private static final float RIGHT_SHOULDER_X = -21.5F;
    private static final float SHOULDER_Y_REL_TORSO = -44.0F; // -80 - (-36)

    private static final UvRect UV_HELM_FRONT = new UvRect(2, 2, 254, 254);
    private static final UvRect UV_HELM_SIDE = new UvRect(258, 2, 510, 254);
    private static final UvRect UV_CHEST_FRONT = new UvRect(514, 2, 766, 254);
    private static final UvRect UV_CHEST_BACK = new UvRect(770, 2, 1022, 254);

    private static final UvRect UV_PAULDRON = new UvRect(2, 258, 254, 510);
    private static final UvRect UV_BELT_FRONT = new UvRect(258, 258, 510, 510);
    private static final UvRect UV_TASSET = new UvRect(514, 258, 766, 510);
    private static final UvRect UV_GAUNTLET = new UvRect(770, 258, 1022, 510);

    private static final UvRect UV_GREAVE_SHIN = new UvRect(2, 514, 254, 766);
    private static final UvRect UV_SABATON = new UvRect(258, 514, 510, 766);
    private static final UvRect UV_OBSIDIAN = new UvRect(514, 514, 766, 766);
    private static final UvRect UV_COPPER = new UvRect(770, 514, 1022, 766);

    private static final UvRect UV_CRESCENT_SEG = new UvRect(2, 770, 254, 1022);
    private static final UvRect UV_CAPE = new UvRect(258, 770, 510, 1022);
    private static final UvRect UV_HALBERD_BLADE = new UvRect(514, 770, 766, 1022);
    private static final UvRect UV_HALBERD_SHAFT = new UvRect(770, 770, 894, 1022);
    private static final UvRect UV_AMETHYST_SPIKE = new UvRect(898, 770, 1022, 1022);

    private static final Mesh MESH_HEAD = buildHeadMesh();
    private static final Mesh MESH_TORSO = buildTorsoMesh();
    private static final Mesh MESH_TASSET_FRONT = buildTassetMesh(9.0F, 11.0F, 18.0F);
    private static final Mesh MESH_TASSET_SIDE = buildSideTassetMesh(11.0F, 14.0F, 19.0F);
    private static final Mesh MESH_CAPE = buildCapeMesh();
    private static final Mesh MESH_CRESCENT_RING = buildCrescentRingMesh();
    private static final Mesh MESH_UPPER_ARM = buildUpperArmMesh();
    private static final Mesh MESH_FOREARM_RIGHT = buildForearmMesh(-1.0F);
    private static final Mesh MESH_FOREARM_LEFT = buildForearmMesh(+1.0F);
    private static final Mesh MESH_HALBERD = buildHalberdMesh();
    private static final Mesh MESH_UPPER_LEG = buildUpperLegMesh();
    private static final Mesh MESH_SHIN_BOOT = buildShinBootMesh();

    private final ModelPart root;
    private final ModelPart bodyRoot;
    private final ModelPart pelvis;
    private final ModelPart torso;
    private final ModelPart head;
    private final ModelPart tassetFrontL;
    private final ModelPart tassetFrontR;
    private final ModelPart tassetSideL;
    private final ModelPart tassetSideR;
    private final ModelPart cape;
    private final ModelPart crescentRing;
    private final ModelPart rightArm;
    private final ModelPart rightForearm;
    private final ModelPart halberdPivot;
    private final ModelPart halberdRoll;
    private final ModelPart leftArm;
    private final ModelPart leftForearm;
    private final ModelPart rightLeg;
    private final ModelPart rightShin;
    private final ModelPart leftLeg;
    private final ModelPart leftShin;

    // Live per-frame animation state (reused with zero per-frame allocations)
    private float halberdSlideY = 0.0F;
    private float leftGripOffsetY = 20.0F;
    private boolean hasBladeSample = false;
    private final Vector3f lastBladeBase = new Vector3f();
    private final Vector3f lastBladeTip = new Vector3f();
    private final Matrix4f scratchMat = new Matrix4f();
    private final Quaternionf scratchQuat = new Quaternionf();
    private final Vector3f scratchVec = new Vector3f();

    public EclipseWardenModel(ModelPart root) {
        this.root = root;
        this.bodyRoot = root.getChild("body_root");
        this.pelvis = bodyRoot.getChild("pelvis");
        this.torso = pelvis.getChild("torso");
        this.head = torso.getChild("head");
        this.tassetFrontL = torso.getChild("tasset_front_l");
        this.tassetFrontR = torso.getChild("tasset_front_r");
        this.tassetSideL = torso.getChild("tasset_side_l");
        this.tassetSideR = torso.getChild("tasset_side_r");
        this.cape = torso.getChild("cape");
        this.crescentRing = torso.getChild("crescent_ring");
        this.rightArm = torso.getChild("right_arm");
        this.rightForearm = rightArm.getChild("right_forearm");
        this.halberdPivot = rightForearm.getChild("halberd_pivot");
        this.halberdRoll = halberdPivot.getChild("halberd_roll");
        this.leftArm = torso.getChild("left_arm");
        this.leftForearm = leftArm.getChild("left_forearm");
        this.rightLeg = bodyRoot.getChild("right_leg");
        this.rightShin = rightLeg.getChild("right_shin");
        this.leftLeg = bodyRoot.getChild("left_leg");
        this.leftShin = leftLeg.getChild("left_shin");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder empty = CubeListBuilder.create();

        // Ground-plane anchor (feet sole rest at y = +24.0)
        PartDefinition bodyRoot = root.addOrReplaceChild("body_root", empty, PartPose.ZERO);
        PartDefinition pelvis = bodyRoot.addOrReplaceChild("pelvis", empty, PartPose.offset(0.0F, HIP_Y, 0.0F));
        PartDefinition torso = pelvis.addOrReplaceChild("torso", empty, PartPose.ZERO);

        torso.addOrReplaceChild("head", empty, PartPose.offset(0.0F, -52.0F, 0.0F));
        torso.addOrReplaceChild("tasset_front_l", empty, PartPose.offsetAndRotation(8.5F, -4.0F, -8.5F, -0.16F, -0.08F, -0.08F));
        torso.addOrReplaceChild("tasset_front_r", empty, PartPose.offsetAndRotation(-8.5F, -4.0F, -8.5F, -0.16F, 0.08F, 0.08F));
        torso.addOrReplaceChild("tasset_side_l", empty, PartPose.offsetAndRotation(14.5F, -4.0F, 0.0F, 0.0F, 0.0F, -0.22F));
        torso.addOrReplaceChild("tasset_side_r", empty, PartPose.offsetAndRotation(-14.5F, -4.0F, 0.0F, 0.0F, 0.0F, 0.22F));
        torso.addOrReplaceChild("cape", empty, PartPose.offsetAndRotation(0.0F, -48.0F, 11.2F, 0.14F, 0.0F, 0.0F));
        torso.addOrReplaceChild("crescent_ring", empty, PartPose.offset(0.0F, -76.0F, 18.0F));

        PartDefinition rightArm = torso.addOrReplaceChild("right_arm", empty, PartPose.offset(RIGHT_SHOULDER_X, SHOULDER_Y_REL_TORSO, 0.0F));
        PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm", empty, PartPose.offset(0.0F, 22.0F, 0.0F));
        PartDefinition halberdPivot = rightForearm.addOrReplaceChild("halberd_pivot", empty, PartPose.offset(0.0F, 23.0F, -2.5F));
        halberdPivot.addOrReplaceChild("halberd_roll", empty, PartPose.ZERO);

        PartDefinition leftArm = torso.addOrReplaceChild("left_arm", empty, PartPose.offset(LEFT_SHOULDER_X, SHOULDER_Y_REL_TORSO, 0.0F));
        leftArm.addOrReplaceChild("left_forearm", empty, PartPose.offset(0.0F, 22.0F, 0.0F));

        // Hip y = -36.0 + Shin +28.0 + Sabaton sole +32.0 => exact ground y = +24.0
        PartDefinition rightLeg = bodyRoot.addOrReplaceChild("right_leg", empty, PartPose.offset(-9.2F, HIP_Y, 0.0F));
        rightLeg.addOrReplaceChild("right_shin", empty, PartPose.offset(0.0F, 28.0F, 0.0F));
        PartDefinition leftLeg = bodyRoot.addOrReplaceChild("left_leg", empty, PartPose.offset(9.2F, HIP_Y, 0.0F));
        leftLeg.addOrReplaceChild("left_shin", empty, PartPose.offset(0.0F, 28.0F, 0.0F));

        return LayerDefinition.create(mesh, 1024, 1024);
    }

    private static Mesh buildHeadMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN);
        BoxUv copUv = BoxUv.uniform(UV_COPPER);

        b.addTaperedBox(0, -32.0F, 0, 24.0F, 24.0F, 0, -27.5F, 0, 28.0F, 28.0F,
                new BoxUv(UV_HELM_SIDE, UV_OBSIDIAN, UV_HELM_SIDE, UV_HELM_SIDE, UV_OBSIDIAN, null));
        b.addTaperedBox(0, -27.5F, 0, 28.0F, 28.0F, 0, -1.0F, 0, 27.0F, 27.0F,
                new BoxUv(UV_HELM_FRONT, UV_OBSIDIAN, UV_HELM_SIDE, UV_HELM_SIDE, null, UV_OBSIDIAN));
        b.addTaperedBox(0, -35.5F, 0.5F, 5.5F, 21.0F, 0, -31.5F, 0.5F, 8.0F, 23.0F, copUv);

        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addTaperedBox(side * 14.5F, -26.0F, -1.0F, 6.0F, 6.0F, side * 13.5F, -19.5F, -1.0F, 7.0F, 7.0F, copUv);
            b.addTaperedBox(side * 19.5F, -34.0F, -1.0F, 5.0F, 5.0F, side * 15.5F, -25.5F, -1.0F, 6.2F, 6.2F, obsUv);
            b.addTaperedBox(side * 22.0F, -42.5F, -0.5F, 3.4F, 3.4F, side * 19.8F, -33.8F, -1.0F, 5.0F, 5.0F, obsUv);
            b.addTaperedBox(side * 19.2F, -47.5F, 0.0F, 1.4F, 1.4F, side * 22.0F, -42.2F, -0.5F, 3.4F, 3.4F, obsUv);
        }
        return b.build();
    }

    private static Mesh buildTorsoMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN);
        BoxUv copUv = BoxUv.uniform(UV_COPPER);
        BoxUv spikeUv = BoxUv.uniform(UV_AMETHYST_SPIKE);

        b.addTaperedBox(0, -90.0F, 0, 14.0F, 14.0F, 0, -84.0F, 0, 22.0F, 17.0F, copUv);
        b.addTaperedBox(0, -86.0F, 0, 35.0F, 21.0F, 0, -56.0F, 0, 29.0F, 18.0F,
                new BoxUv(UV_CHEST_FRONT, UV_CHEST_BACK, UV_OBSIDIAN, UV_OBSIDIAN, UV_OBSIDIAN, null));
        b.addTaperedBox(0, -56.0F, 0, 29.0F, 18.0F, 0, -42.0F, 0, 26.0F, 17.0F, obsUv);

        b.addTaperedBox(0, -76.5F, -10.8F, 1.8F, 1.8F, 0, -71.5F, -11.6F, 6.4F, 3.0F, spikeUv);
        b.addTaperedBox(0, -71.5F, -11.6F, 6.4F, 3.0F, 0, -66.5F, -10.8F, 1.8F, 1.8F, spikeUv);

        b.addTaperedBox(0, -44.0F, 0, 28.5F, 19.5F, 0, -37.0F, 0, 29.0F, 19.8F,
                new BoxUv(UV_BELT_FRONT, UV_OBSIDIAN, UV_COPPER, UV_COPPER, UV_COPPER, UV_COPPER));

        b.addTaperedBox(0, -38.0F, -9.2F, 10.5F, 2.2F, 0, -14.0F, -10.2F, 12.5F, 2.0F,
                BoxUv.uniform(UV_CAPE));

        for (float side : new float[]{-1.0F, 1.0F}) {
            float px = side * 24.0F;
            b.addTaperedBox(px, -90.0F, 0.0F, 17.0F, 20.0F, px + side * 2.0F, -74.0F, 0.0F, 19.5F, 22.0F,
                    new BoxUv(UV_PAULDRON, UV_PAULDRON, UV_PAULDRON, UV_PAULDRON, UV_COPPER, UV_OBSIDIAN));
            b.addTaperedBox(side * 15.0F, -92.5F, 0.0F, 9.0F, 17.0F, side * 17.0F, -86.0F, 0.0F, 11.0F, 19.0F, copUv);
        }

        return b.build();
    }

    private static Mesh buildTassetMesh(float topW, float botW, float len) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, topW, 2.4F, 0, len, 0, botW, 2.6F, BoxUv.uniform(UV_TASSET));
        return b.build();
    }

    private static Mesh buildSideTassetMesh(float topD, float botD, float len) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, 2.6F, topD, 0, len, 0, 2.8F, botD, BoxUv.uniform(UV_TASSET));
        return b.build();
    }

    private static Mesh buildCapeMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, 0.0F, 14.0F, 0.8F, 0.0F),
                new RibbonNode(0.0F, 34.0F, 4.5F, 18.0F, 0.7F, 0.45F),
                new RibbonNode(0.0F, 72.0F, 10.5F, 22.0F, 0.5F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_CAPE, UV_CAPE, null);

        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addCurvedRibbon(List.of(
                    new RibbonNode(side * 12.0F, 2.0F, -1.0F, 9.0F, 0.7F, 0.0F),
                    new RibbonNode(side * 18.0F, 36.0F, 3.5F, 12.0F, 0.6F, 0.48F),
                    new RibbonNode(side * 24.0F, 74.0F, 9.0F, 14.0F, 0.4F, 1.0F)
            ), 0.90F, 0, -0.44F * side, 0.44F * side, 0, 0.90F, UV_CAPE, UV_CAPE, null);
        }
        return b.build();
    }

    private static Mesh buildCrescentRingMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv segUv = BoxUv.uniform(UV_CRESCENT_SEG);
        int count = 9;
        double startDeg = -118.0;
        double endDeg = 148.0;
        double radius = 42.0;
        for (int i = 0; i < count; i++) {
            float t = i / (float) (count - 1);
            double deg = startDeg + (endDeg - startDeg) * t;
            double rad = Math.toRadians(deg);
            float cx = (float) (Math.sin(rad) * radius);
            float cy = (float) (-Math.cos(rad) * radius);
            float taper = 1.0F - Math.abs(t - 0.5F) * 0.58F;
            float w = 10.2F * taper;
            float h = 11.2F * taper;
            b.addTaperedBox(cx, cy - h * 0.5F, 0, w, 5.2F, cx, cy + h * 0.5F, 0, w * 0.92F, 5.2F, segUv);
        }
        return b.build();
    }

    private static Mesh buildUpperArmMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, -2.0F, 0, 12.0F, 12.0F, 0, 22.5F, 0, 10.8F, 10.8F, BoxUv.uniform(UV_OBSIDIAN));
        b.addTaperedBox(0, 18.5F, 0, 11.8F, 11.8F, 0, 23.5F, 0, 11.8F, 11.8F, BoxUv.uniform(UV_COPPER));
        return b.build();
    }

    private static Mesh buildForearmMesh(float side) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv gauntletUv = BoxUv.uniform(UV_GAUNTLET);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN);
        BoxUv spikeUv = BoxUv.uniform(UV_AMETHYST_SPIKE);

        b.addTaperedBox(0, 0.0F, 0, 12.4F, 12.4F, 0, 19.5F, 0, 11.4F, 11.4F, gauntletUv);
        b.addTaperedBox(side * 6.2F, 5.5F, 0.0F, 1.6F, 2.2F, side * 11.8F, 7.5F, 0.0F, 1.0F, 1.0F, spikeUv);
        b.addTaperedBox(side * 6.2F, 12.0F, 0.0F, 1.6F, 2.2F, side * 11.2F, 13.8F, 0.0F, 1.0F, 1.0F, spikeUv);
        b.addTaperedBox(0, 19.0F, 0, 10.6F, 10.6F, 0, 27.5F, 0, 9.6F, 9.6F, obsUv);
        return b.build();
    }

    private static Mesh buildHalberdMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv shaftUv = BoxUv.uniform(UV_HALBERD_SHAFT);
        BoxUv copUv = BoxUv.uniform(UV_COPPER);
        BoxUv bladeUv = BoxUv.uniform(UV_HALBERD_BLADE);
        BoxUv steelUv = BoxUv.uniform(UV_OBSIDIAN);
        BoxUv gemUv = BoxUv.uniform(UV_AMETHYST_SPIKE);

        // Long halberd shaft held at forearm grip (y = 0 at right hand; -Y = spear tip, +Y = pommel, -Z = cutting edge)
        b.addBox(-2.2F, -72.0F, -2.2F, 4.4F, 120.0F, 4.4F, shaftUv);
        b.addTaperedBox(0, 47.0F, 0, 6.2F, 6.2F, 0, 53.5F, 0, 5.4F, 5.4F, copUv);
        b.addTaperedBox(0, -73.0F, 0, 7.6F, 7.6F, 0, -64.0F, 0, 6.8F, 6.8F, copUv);

        b.addTaperedBox(0, -96.0F, 0, 1.0F, 1.0F, 0, -82.0F, 0, 6.6F, 4.4F, bladeUv);
        b.addTaperedBox(0, -82.0F, 0, 6.6F, 4.4F, 0, -72.5F, 0, 4.6F, 3.8F, steelUv);

        b.addTaperedBox(0, -68.0F, -11.5F, 2.2F, 15.0F, 0, -45.0F, -11.5F, 2.2F, 15.0F,
                new BoxUv(UV_HALBERD_BLADE, UV_HALBERD_BLADE, UV_HALBERD_BLADE, UV_HALBERD_BLADE, UV_COPPER, UV_COPPER));
        b.addTaperedBox(0, -73.5F, -16.5F, 1.6F, 7.5F, 0, -40.5F, -16.5F, 1.6F, 7.5F, bladeUv);
        b.addBox(-2.8F, -60.0F, -7.0F, 5.6F, 7.0F, 6.0F, gemUv);

        b.addTaperedBox(0, -60.5F, 3.0F, 2.8F, 3.0F, 0, -55.5F, 11.5F, 1.2F, 1.6F, bladeUv);

        return b.build();
    }

    private static Mesh buildUpperLegMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0.0F, 0, 13.6F, 13.6F, 0, 28.0F, 0, 12.2F, 12.2F, BoxUv.uniform(UV_OBSIDIAN));
        b.addTaperedBox(0, 22.5F, -1.2F, 13.4F, 13.6F, 0, 31.5F, -1.2F, 12.4F, 12.6F, BoxUv.uniform(UV_COPPER));
        return b.build();
    }

    private static Mesh buildShinBootMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0.0F, 0, 12.2F, 12.2F, 0, 23.5F, 0, 11.6F, 11.6F,
                new BoxUv(UV_GREAVE_SHIN, UV_OBSIDIAN, UV_OBSIDIAN, UV_OBSIDIAN, null, null));
        b.addTaperedBox(0, 23.0F, -1.5F, 13.2F, 16.5F, 0, 32.0F, -1.8F, 13.8F, 17.5F, BoxUv.uniform(UV_SABATON));
        return b.build();
    }

    /**
     * Copies the latest rendered halberd blade inner/outer edge points in the model's entity-local space
     * (after {@code bodyRoot} scale/pose, prior to renderer entity yaw).
     */
    public boolean copyLastBladePoints(Vector3f outBase, Vector3f outTip) {
        if (!hasBladeSample) return false;
        outBase.set(lastBladeBase);
        outTip.set(lastBladeTip);
        return true;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int light, int overlay, int color) {
        float a = FastColor.ARGB32.alpha(color) / 255.0F;
        float r = FastColor.ARGB32.red(color) / 255.0F;
        float g = FastColor.ARGB32.green(color) / 255.0F;
        float b = FastColor.ARGB32.blue(color) / 255.0F;

        float s = ChibiMeshBuilder.MODEL_SCALE;

        poseStack.pushPose();
        this.bodyRoot.translateAndRotate(poseStack);

        poseStack.pushPose();
        this.pelvis.translateAndRotate(poseStack);

        poseStack.pushPose();
        this.torso.translateAndRotate(poseStack);

        // Torso mesh vertices were authored in bodyRoot space (hips at y=-36)
        poseStack.pushPose();
        poseStack.translate(0.0F, -HIP_Y * s, 0.0F);
        MESH_TORSO.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.popPose();

        renderChildMesh(poseStack, this.head, MESH_HEAD, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.tassetFrontL, MESH_TASSET_FRONT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.tassetFrontR, MESH_TASSET_FRONT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.tassetSideL, MESH_TASSET_SIDE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.tassetSideR, MESH_TASSET_SIDE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.cape, MESH_CAPE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.crescentRing, MESH_CRESCENT_RING, vc, light, overlay, r, g, b, a);

        // Right arm + articulated Void Halberd
        poseStack.pushPose();
        this.rightArm.translateAndRotate(poseStack);
        MESH_UPPER_ARM.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.pushPose();
        this.rightForearm.translateAndRotate(poseStack);
        MESH_FOREARM_RIGHT.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.pushPose();
        this.halberdPivot.translateAndRotate(poseStack);
        this.halberdRoll.translateAndRotate(poseStack);
        if (this.halberdSlideY != 0.0F) {
            poseStack.translate(0.0F, this.halberdSlideY * s, 0.0F);
        }
        MESH_HALBERD.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.popPose();
        poseStack.popPose();
        poseStack.popPose();

        renderTwoSegmentLimb(poseStack, this.leftArm, MESH_UPPER_ARM, this.leftForearm, MESH_FOREARM_LEFT, vc, light, overlay, r, g, b, a);

        poseStack.popPose(); // torso
        poseStack.popPose(); // pelvis

        renderTwoSegmentLimb(poseStack, this.rightLeg, MESH_UPPER_LEG, this.rightShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);
        renderTwoSegmentLimb(poseStack, this.leftLeg, MESH_UPPER_LEG, this.leftShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);

        poseStack.popPose(); // bodyRoot
    }

    private static void renderChildMesh(PoseStack ps, ModelPart part, Mesh mesh,
                                        VertexConsumer vc, int light, int overlay,
                                        float r, float g, float b, float a) {
        ps.pushPose();
        part.translateAndRotate(ps);
        mesh.render(ps, vc, light, overlay, r, g, b, a);
        ps.popPose();
    }

    private static void renderTwoSegmentLimb(PoseStack ps, ModelPart upper, Mesh upperMesh,
                                             ModelPart lower, Mesh lowerMesh,
                                             VertexConsumer vc, int light, int overlay,
                                             float r, float g, float b, float a) {
        ps.pushPose();
        upper.translateAndRotate(ps);
        upperMesh.render(ps, vc, light, overlay, r, g, b, a);
        ps.pushPose();
        lower.translateAndRotate(ps);
        lowerMesh.render(ps, vc, light, overlay, r, g, b, a);
        ps.popPose();
        ps.popPose();
    }

    @Override
    public ModelPart root() {
        return root;
    }

    private void resetPartTransforms() {
        this.bodyRoot.setPos(0.0F, 0.0F, 0.0F);
        this.bodyRoot.setRotation(0.0F, 0.0F, 0.0F);

        this.pelvis.setPos(0.0F, HIP_Y, 0.0F);
        this.pelvis.setRotation(0.0F, 0.0F, 0.0F);

        this.torso.setPos(0.0F, 0.0F, 0.0F);
        this.torso.setRotation(0.0F, 0.0F, 0.0F);

        this.head.setPos(0.0F, -52.0F, 0.0F);
        this.head.setRotation(0.0F, 0.0F, 0.0F);

        this.rightArm.setPos(RIGHT_SHOULDER_X, SHOULDER_Y_REL_TORSO, 0.0F);
        this.rightArm.setRotation(0.0F, 0.0F, 0.0F);
        this.rightForearm.setPos(0.0F, 22.0F, 0.0F);
        this.rightForearm.setRotation(0.0F, 0.0F, 0.0F);

        this.halberdPivot.setPos(0.0F, 23.0F, -2.5F);
        this.halberdPivot.setRotation(0.0F, 0.0F, 0.0F);
        this.halberdRoll.setPos(0.0F, 0.0F, 0.0F);
        this.halberdRoll.setRotation(0.0F, 0.0F, 0.0F);
        this.halberdSlideY = 0.0F;
        this.leftGripOffsetY = 20.0F;

        this.leftArm.setPos(LEFT_SHOULDER_X, SHOULDER_Y_REL_TORSO, 0.0F);
        this.leftArm.setRotation(0.0F, 0.0F, 0.0F);
        this.leftForearm.setPos(0.0F, 22.0F, 0.0F);
        this.leftForearm.setRotation(0.0F, 0.0F, 0.0F);

        this.rightLeg.setPos(-9.2F, HIP_Y, 0.0F);
        this.rightLeg.setRotation(0.0F, 0.0F, 0.04F);
        this.rightShin.setPos(0.0F, 28.0F, 0.0F);
        this.rightShin.setRotation(0.0F, 0.0F, 0.0F);

        this.leftLeg.setPos(9.2F, HIP_Y, 0.0F);
        this.leftLeg.setRotation(0.0F, 0.0F, -0.04F);
        this.leftShin.setPos(0.0F, 28.0F, 0.0F);
        this.leftShin.setRotation(0.0F, 0.0F, 0.0F);

        this.tassetFrontL.setRotation(-0.16F, -0.08F, -0.08F);
        this.tassetFrontR.setRotation(-0.16F, 0.08F, 0.08F);
        this.tassetSideL.setRotation(0.0F, 0.0F, -0.22F);
        this.tassetSideR.setRotation(0.0F, 0.0F, 0.22F);
        this.cape.setRotation(0.14F, 0.0F, 0.0F);
    }

    @Override
    public void setupAnim(EclipseWardenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        ActionState action = entity.getActionState();
        int actionTicks = entity.getActionTicks();
        boolean veil = entity.isShadowVeilActive();
        boolean overdrive = entity.isOverdriveActive();
        boolean combat = entity.isCombatStanceActive();

        // Smooth sub-tick interpolation from ageInTicks (ticks + partialTick)
        float partialTick = Mth.clamp(ageInTicks - entity.tickCount, 0.0F, 1.0F);
        int stateDur = Math.max(1, EclipseWardenLogic.getStateDurationTicks(action, overdrive));
        float smoothProg = (action == ActionState.IDLE)
                ? 0.0F
                : Mth.clamp((actionTicks - 1.0F + partialTick) / stateDur, 0.0F, 1.0F);

        resetPartTransforms();

        // Breathing & heavy knight walk cycle
        float breathe = Mth.sin(ageInTicks * 0.075F);
        float walkAmp = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
        float walkPhase = limbSwing * 0.6662F;
        float walk = Mth.cos(walkPhase) * 0.72F * walkAmp;
        float bob = Math.abs(Mth.sin(walkPhase)) * 1.8F * walkAmp;

        this.pelvis.y = HIP_Y - bob + breathe * 0.45F;
        this.head.y = -52.0F + breathe * 0.35F;
        this.head.yRot = Mth.clamp(netHeadYaw * ((float) Math.PI / 180.0F), -1.05F, 1.05F);
        this.head.xRot = Mth.clamp(headPitch * ((float) Math.PI / 180.0F), -0.6F, 0.6F);

        // Grounded stride with knee flexion on swing phase
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightShin.xRot = Math.max(0.0F, -walk * 0.62F);
        this.leftShin.xRot = Math.max(0.0F, walk * 0.62F);

        // Dynamic two-handed idle / patrol / combat-ready stance
        float stance = combat ? 1.0F : 0.0F;
        this.pelvis.yRot = Mth.lerp(stance, 0.0F, -0.14F) + Mth.sin(walkPhase) * 0.06F * walkAmp;
        this.torso.yRot = Mth.lerp(stance, 0.06F, 0.16F) - Mth.sin(walkPhase) * 0.08F * walkAmp;
        this.torso.xRot = Mth.lerp(stance, 0.04F, 0.10F) + walkAmp * 0.05F;
        this.head.yRot -= this.pelvis.yRot + this.torso.yRot;

        // Right arm holds the halberd diagonally across the body (blade forward-up-right, pommel near left hip/hand)
        this.rightArm.xRot = Mth.lerp(stance, -0.58F, -0.78F) - walk * 0.14F;
        this.rightArm.yRot = Mth.lerp(stance, -0.10F, -0.12F);
        this.rightArm.zRot = Mth.lerp(stance, 0.04F, 0.06F);
        this.rightForearm.xRot = Mth.lerp(stance, -0.62F, -0.82F);

        // halberdPivot uses xRot/zRot ONLY (no yRot cross-coupling!); halberdRoll.yRot twists blade edge around the shaft axis.
        // Negative zRot when cos(xRot)>0 directs +Y (pommel) toward +X (left hand); positive zRot when cos(xRot)<0 does the same!
        this.halberdPivot.xRot = Mth.lerp(stance, 1.38F, 2.25F);
        this.halberdPivot.yRot = 0.0F;
        this.halberdPivot.zRot = Mth.lerp(stance, -0.35F, 0.42F);
        this.halberdRoll.yRot = Mth.lerp(stance, -0.35F, -0.18F);
        this.halberdSlideY = Mth.lerp(stance, 2.0F, 4.0F);
        this.leftGripOffsetY = Mth.lerp(stance, 21.0F, 22.0F);

        // Free-arm fallback pose (used during VOLLEY / STAGGERED)
        this.leftArm.xRot = walk * 0.25F - 0.15F;
        this.leftArm.yRot = 0.0F;
        this.leftArm.zRot = -0.14F;
        this.leftForearm.xRot = -0.25F;

        float capeExtraX = Math.abs(walk) * 0.22F + (veil || overdrive ? 0.16F : 0.0F);
        float capeExtraZ = 0.0F;
        float legFlare = Math.abs(walk) * 0.34F;

        // Pose overrides for full Windup -> Strike -> Recovery phases
        switch (action) {
            case RIFT_SLAM_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.pelvis.y = HIP_Y + 2.5F * e;
                this.pelvis.yRot = Mth.lerp(e, this.pelvis.yRot, -0.05F);
                this.torso.xRot = Mth.lerp(e, this.torso.xRot, -0.34F);
                this.torso.yRot = Mth.lerp(e, this.torso.yRot, 0.0F);
                this.head.xRot = Mth.lerp(e, this.head.xRot, 0.18F);

                // Brace legs wide for heavy overhead lift
                this.rightLeg.xRot = Mth.lerp(e, this.rightLeg.xRot, 0.28F);
                this.rightShin.xRot = Mth.lerp(e, this.rightShin.xRot, 0.22F);
                this.leftLeg.xRot = Mth.lerp(e, this.leftLeg.xRot, -0.28F);
                this.leftShin.xRot = Mth.lerp(e, this.leftShin.xRot, 0.32F);

                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, -2.42F);
                this.rightArm.yRot = Mth.lerp(e, this.rightArm.yRot, 0.0F);
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, 0.10F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -0.28F);

                // Shaft angled high overhead & back, axe blade edge facing forward-up
                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 2.02F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, 0.08F);
                this.halberdRoll.yRot = Mth.lerp(e, this.halberdRoll.yRot, 0.0F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 6.0F);
                this.leftGripOffsetY = 23.0F;
                capeExtraX += 0.25F * e;
                legFlare = Math.max(legFlare, 0.24F * e);
            }
            case RIFT_SLAM_STRIKE -> {
                float e = WardenKinematics.easeInCubic(smoothProg);
                this.pelvis.y = Mth.lerp(e, HIP_Y + 2.5F, HIP_Y + 6.5F);
                this.pelvis.yRot = 0.0F;
                this.torso.xRot = Mth.lerp(e, -0.34F, 0.44F);
                this.torso.yRot = 0.0F;
                this.head.xRot = Mth.lerp(e, 0.18F, -0.20F);

                // Deep grounded lunge forward
                this.rightLeg.xRot = Mth.lerp(e, 0.28F, 0.44F);
                this.rightShin.xRot = Mth.lerp(e, 0.22F, 0.18F);
                this.leftLeg.xRot = Mth.lerp(e, -0.28F, -0.56F);
                this.leftShin.xRot = Mth.lerp(e, 0.32F, 0.58F);

                this.rightArm.xRot = Mth.lerp(e, -2.42F, -0.68F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, 0.10F, 0.04F);
                this.rightForearm.xRot = Mth.lerp(e, -0.28F, -0.18F);

                // Drive axe head straight down to kiss the fractured stone (no floor poke-through)
                this.halberdPivot.xRot = Mth.lerp(e, 2.02F, 2.18F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.08F, 0.04F);
                this.halberdRoll.yRot = 0.0F;
                this.halberdSlideY = Mth.lerp(e, 6.0F, 10.0F);
                this.leftGripOffsetY = 24.0F;
                capeExtraX += 0.62F * e;
                legFlare = Math.max(legFlare, 0.42F * e);
            }
            case RIFT_SLAM_RECOVERY -> {
                // Brief ground hit-stop hold for first ~28%, then heave blade back to combat stance
                float hold = (smoothProg < 0.28F) ? 0.0F : WardenKinematics.easeInOutSine((smoothProg - 0.28F) / 0.72F);
                float tremor = (smoothProg < 0.22F) ? Mth.sin(ageInTicks * 2.4F) * 0.04F * (1.0F - smoothProg / 0.22F) : 0.0F;

                this.pelvis.y = Mth.lerp(hold, HIP_Y + 6.5F, this.pelvis.y);
                this.torso.xRot = Mth.lerp(hold, 0.44F + tremor, this.torso.xRot);
                this.torso.yRot = Mth.lerp(hold, 0.0F, this.torso.yRot);
                this.head.xRot = Mth.lerp(hold, -0.20F, this.head.xRot);

                this.rightLeg.xRot = Mth.lerp(hold, 0.44F, this.rightLeg.xRot);
                this.rightShin.xRot = Mth.lerp(hold, 0.18F, this.rightShin.xRot);
                this.leftLeg.xRot = Mth.lerp(hold, -0.56F, this.leftLeg.xRot);
                this.leftShin.xRot = Mth.lerp(hold, 0.58F, this.leftShin.xRot);

                this.rightArm.xRot = Mth.lerp(hold, -0.68F + tremor, this.rightArm.xRot);
                this.rightArm.yRot = Mth.lerp(hold, 0.0F, this.rightArm.yRot);
                this.rightArm.zRot = Mth.lerp(hold, 0.04F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(hold, -0.18F, this.rightForearm.xRot);

                this.halberdPivot.xRot = Mth.lerp(hold, 2.18F, this.halberdPivot.xRot);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(hold, 0.04F, this.halberdPivot.zRot);
                this.halberdRoll.yRot = Mth.lerp(hold, 0.0F, this.halberdRoll.yRot);
                this.halberdSlideY = Mth.lerp(hold, 10.0F, this.halberdSlideY);
                this.leftGripOffsetY = Mth.lerp(hold, 24.0F, this.leftGripOffsetY);
                capeExtraX += 0.42F * (1.0F - hold);
                legFlare = Math.max(legFlare, 0.35F * (1.0F - hold));
            }
            case CLEAVE_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.pelvis.y = Mth.lerp(e, this.pelvis.y, HIP_Y + 3.8F);
                this.pelvis.yRot = Mth.lerp(e, this.pelvis.yRot, -0.28F);
                this.torso.yRot = Mth.lerp(e, this.torso.yRot, 0.58F); // positive yRot coils to entity's right (-X)
                this.torso.xRot = Mth.lerp(e, this.torso.xRot, 0.14F);
                this.head.yRot = Mth.lerp(e, this.head.yRot, -0.60F);

                this.rightLeg.xRot = Mth.lerp(e, this.rightLeg.xRot, 0.32F);
                this.rightShin.xRot = Mth.lerp(e, this.rightShin.xRot, 0.25F);
                this.leftLeg.xRot = Mth.lerp(e, this.leftLeg.xRot, -0.32F);
                this.leftShin.xRot = Mth.lerp(e, this.leftShin.xRot, 0.30F);

                // Extend arm horizontally right & forward; shaft extends straight forward (xRot ~3.05), blade rolled FLAT!
                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, -1.36F);
                this.rightArm.yRot = Mth.lerp(e, this.rightArm.yRot, 0.0F);
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, 0.58F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -0.24F);

                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 2.98F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, 0.38F);
                this.halberdRoll.yRot = Mth.lerp(e, this.halberdRoll.yRot, 1.55F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 6.0F);
                this.leftGripOffsetY = 23.0F;
                capeExtraZ -= 0.26F * e;
                legFlare = Math.max(legFlare, 0.28F * e);
            }
            case CLEAVE_STRIKE -> {
                float e = WardenKinematics.easeOutExpo(smoothProg);
                this.pelvis.y = HIP_Y + 4.6F;
                this.pelvis.yRot = Mth.lerp(e, -0.28F, 0.30F);
                this.torso.yRot = Mth.lerp(e, 0.58F, -0.68F); // whips horizontally right -> left across target!
                this.torso.xRot = Mth.lerp(e, 0.14F, 0.22F);
                this.head.yRot = Mth.lerp(e, -0.60F, 0.65F);

                this.rightLeg.xRot = Mth.lerp(e, 0.32F, -0.34F);
                this.rightShin.xRot = Mth.lerp(e, 0.25F, 0.28F);
                this.leftLeg.xRot = Mth.lerp(e, -0.32F, 0.34F);
                this.leftShin.xRot = Mth.lerp(e, 0.30F, 0.26F);

                this.rightArm.xRot = Mth.lerp(e, -1.36F, -1.46F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, 0.58F, -0.46F);
                this.rightForearm.xRot = Mth.lerp(e, -0.24F, -0.18F);

                // Shaft points dead-forward & flat in horizontal sweep plane; blade cutting edge leads the arc!
                this.halberdPivot.xRot = Mth.lerp(e, 2.98F, 3.08F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.38F, 0.18F);
                this.halberdRoll.yRot = 1.55F;
                this.halberdSlideY = 7.0F;
                this.leftGripOffsetY = 23.0F;
                capeExtraX += 0.35F;
                capeExtraZ += 0.42F * e;
                legFlare = Math.max(legFlare, 0.38F);
            }
            case CLEAVE_RECOVERY -> {
                float e = WardenKinematics.easeInOutSine(smoothProg);
                this.pelvis.y = Mth.lerp(e, HIP_Y + 4.6F, this.pelvis.y);
                this.pelvis.yRot = Mth.lerp(e, 0.30F, this.pelvis.yRot);
                this.torso.yRot = Mth.lerp(e, -0.68F, this.torso.yRot);
                this.torso.xRot = Mth.lerp(e, 0.22F, this.torso.xRot);
                this.head.yRot = Mth.lerp(e, 0.65F, this.head.yRot);

                this.rightLeg.xRot = Mth.lerp(e, -0.34F, this.rightLeg.xRot);
                this.rightShin.xRot = Mth.lerp(e, 0.28F, this.rightShin.xRot);
                this.leftLeg.xRot = Mth.lerp(e, 0.34F, this.leftLeg.xRot);
                this.leftShin.xRot = Mth.lerp(e, 0.26F, this.leftShin.xRot);

                this.rightArm.xRot = Mth.lerp(e, -1.46F, this.rightArm.xRot);
                this.rightArm.yRot = Mth.lerp(e, 0.0F, this.rightArm.yRot);
                this.rightArm.zRot = Mth.lerp(e, -0.46F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(e, -0.18F, this.rightForearm.xRot);

                this.halberdPivot.xRot = Mth.lerp(e, 3.08F, this.halberdPivot.xRot);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.18F, this.halberdPivot.zRot);
                this.halberdRoll.yRot = Mth.lerp(e, 1.55F, this.halberdRoll.yRot);
                this.halberdSlideY = Mth.lerp(e, 7.0F, this.halberdSlideY);
                this.leftGripOffsetY = Mth.lerp(e, 23.0F, this.leftGripOffsetY);
                capeExtraZ += 0.32F * (1.0F - e);
                legFlare = Math.max(legFlare, 0.25F * (1.0F - e));
            }
            case MELEE_SWEEP_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.pelvis.y = Mth.lerp(e, this.pelvis.y, HIP_Y + 2.2F);
                this.pelvis.yRot = Mth.lerp(e, this.pelvis.yRot, -0.18F);
                this.torso.yRot = Mth.lerp(e, this.torso.yRot, 0.44F);
                this.head.yRot = Mth.lerp(e, this.head.yRot, -0.44F);

                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, -1.24F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, 0.48F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -0.32F);

                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 2.95F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, 0.32F);
                this.halberdRoll.yRot = Mth.lerp(e, this.halberdRoll.yRot, 1.50F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 6.0F);
                this.leftGripOffsetY = 22.0F;
                capeExtraZ -= 0.18F * e;
            }
            case MELEE_SWEEP_STRIKE -> {
                float e = WardenKinematics.easeOutExpo(smoothProg);
                this.pelvis.y = HIP_Y + 3.0F;
                this.pelvis.yRot = Mth.lerp(e, -0.18F, 0.22F);
                this.torso.yRot = Mth.lerp(e, 0.44F, -0.52F);
                this.torso.xRot = Mth.lerp(e, 0.10F, 0.18F);
                this.head.yRot = Mth.lerp(e, -0.44F, 0.50F);

                this.rightArm.xRot = Mth.lerp(e, -1.24F, -1.42F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, 0.48F, -0.38F);
                this.rightForearm.xRot = Mth.lerp(e, -0.32F, -0.20F);

                this.halberdPivot.xRot = Mth.lerp(e, 2.95F, 3.06F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.32F, 0.18F);
                this.halberdRoll.yRot = 1.50F;
                this.halberdSlideY = 7.0F;
                this.leftGripOffsetY = 22.0F;
                capeExtraZ += 0.28F * e;
            }
            case MELEE_SWEEP_RECOVERY -> {
                float e = WardenKinematics.easeInOutSine(smoothProg);
                this.pelvis.y = Mth.lerp(e, HIP_Y + 3.0F, this.pelvis.y);
                this.pelvis.yRot = Mth.lerp(e, 0.22F, this.pelvis.yRot);
                this.torso.yRot = Mth.lerp(e, -0.52F, this.torso.yRot);
                this.torso.xRot = Mth.lerp(e, 0.18F, this.torso.xRot);
                this.head.yRot = Mth.lerp(e, 0.50F, this.head.yRot);

                this.rightArm.xRot = Mth.lerp(e, -1.42F, this.rightArm.xRot);
                this.rightArm.yRot = Mth.lerp(e, 0.0F, this.rightArm.yRot);
                this.rightArm.zRot = Mth.lerp(e, -0.38F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(e, -0.20F, this.rightForearm.xRot);

                this.halberdPivot.xRot = Mth.lerp(e, 3.06F, this.halberdPivot.xRot);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.18F, this.halberdPivot.zRot);
                this.halberdRoll.yRot = Mth.lerp(e, 1.50F, this.halberdRoll.yRot);
                this.halberdSlideY = Mth.lerp(e, 7.0F, this.halberdSlideY);
                capeExtraZ += 0.18F * (1.0F - e);
            }
            case MELEE_BACKHAND_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.pelvis.y = Mth.lerp(e, this.pelvis.y, HIP_Y + 2.0F);
                this.pelvis.yRot = Mth.lerp(e, this.pelvis.yRot, 0.20F);
                this.torso.yRot = Mth.lerp(e, this.torso.yRot, -0.44F);
                this.torso.xRot = Mth.lerp(e, this.torso.xRot, -0.06F);
                this.head.yRot = Mth.lerp(e, this.head.yRot, 0.44F);

                // Raise across chest to entity's left, blade flipped to lead L->R diagonal carve
                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, -1.78F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, -0.42F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -0.28F);

                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 2.88F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, -0.24F);
                this.halberdRoll.yRot = Mth.lerp(e, this.halberdRoll.yRot, -1.50F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 6.0F);
                this.leftGripOffsetY = 21.0F;
                capeExtraZ += 0.18F * e;
            }
            case MELEE_BACKHAND_STRIKE -> {
                float e = WardenKinematics.easeOutExpo(smoothProg);
                this.pelvis.y = HIP_Y + 3.2F;
                this.pelvis.yRot = Mth.lerp(e, 0.20F, -0.24F);
                this.torso.yRot = Mth.lerp(e, -0.44F, 0.52F);
                this.torso.xRot = Mth.lerp(e, -0.06F, 0.22F);
                this.head.yRot = Mth.lerp(e, 0.44F, -0.50F);

                this.rightArm.xRot = Mth.lerp(e, -1.78F, -0.92F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, -0.42F, 0.54F);
                this.rightForearm.xRot = Mth.lerp(e, -0.28F, -0.18F);

                this.halberdPivot.xRot = Mth.lerp(e, 2.88F, 2.98F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, -0.24F, 0.28F);
                this.halberdRoll.yRot = -1.50F;
                this.halberdSlideY = 7.0F;
                this.leftGripOffsetY = 22.0F;
                capeExtraZ -= 0.28F * e;
            }
            case MELEE_BACKHAND_RECOVERY -> {
                float e = WardenKinematics.easeInOutSine(smoothProg);
                this.pelvis.y = Mth.lerp(e, HIP_Y + 3.2F, this.pelvis.y);
                this.pelvis.yRot = Mth.lerp(e, -0.24F, this.pelvis.yRot);
                this.torso.yRot = Mth.lerp(e, 0.52F, this.torso.yRot);
                this.torso.xRot = Mth.lerp(e, 0.22F, this.torso.xRot);
                this.head.yRot = Mth.lerp(e, -0.50F, this.head.yRot);

                this.rightArm.xRot = Mth.lerp(e, -0.92F, this.rightArm.xRot);
                this.rightArm.yRot = Mth.lerp(e, 0.0F, this.rightArm.yRot);
                this.rightArm.zRot = Mth.lerp(e, 0.54F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(e, -0.18F, this.rightForearm.xRot);

                this.halberdPivot.xRot = Mth.lerp(e, 2.98F, this.halberdPivot.xRot);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, 0.28F, this.halberdPivot.zRot);
                this.halberdRoll.yRot = Mth.lerp(e, -1.50F, this.halberdRoll.yRot);
                this.halberdSlideY = Mth.lerp(e, 7.0F, this.halberdSlideY);
                capeExtraZ -= 0.16F * (1.0F - e);
            }
            case MELEE_THRUST_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.pelvis.y = Mth.lerp(e, this.pelvis.y, HIP_Y + 2.5F);
                this.pelvis.yRot = Mth.lerp(e, this.pelvis.yRot, -0.32F);
                this.torso.yRot = Mth.lerp(e, this.torso.yRot, -0.24F);
                this.torso.xRot = Mth.lerp(e, this.torso.xRot, 0.08F);

                this.rightLeg.xRot = Mth.lerp(e, this.rightLeg.xRot, 0.28F);
                this.leftLeg.xRot = Mth.lerp(e, this.leftLeg.xRot, -0.25F);
                this.leftShin.xRot = Mth.lerp(e, this.leftShin.xRot, 0.22F);

                // Chamber shaft horizontal along right ribcage aiming dead-forward
                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, 0.42F);
                this.rightArm.yRot = Mth.lerp(e, this.rightArm.yRot, 0.0F);
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, 0.18F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -1.72F);

                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 2.86F);
                this.halberdPivot.yRot = Mth.lerp(e, this.halberdPivot.yRot, 0.0F);
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, -0.08F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 2.0F);
                this.leftGripOffsetY = -12.0F; // forward-hand bracing spear line
            }
            case MELEE_THRUST_STRIKE -> {
                float e = WardenKinematics.easeOutExpo(smoothProg);
                this.pelvis.y = HIP_Y + 4.5F;
                this.pelvis.yRot = Mth.lerp(e, -0.32F, 0.16F);
                this.torso.yRot = Mth.lerp(e, -0.24F, 0.20F);
                this.torso.xRot = Mth.lerp(e, 0.08F, 0.26F);

                this.rightLeg.xRot = Mth.lerp(e, 0.28F, 0.48F);
                this.rightShin.xRot = Mth.lerp(e, 0.0F, 0.18F);
                this.leftLeg.xRot = Mth.lerp(e, -0.25F, -0.52F);
                this.leftShin.xRot = Mth.lerp(e, 0.22F, 0.56F);

                // Drive spearhead straight forward with axial shaft extension
                this.rightArm.xRot = Mth.lerp(e, 0.42F, -1.42F);
                this.rightArm.yRot = 0.0F;
                this.rightArm.zRot = Mth.lerp(e, 0.18F, -0.10F);
                this.rightForearm.xRot = Mth.lerp(e, -1.72F, -0.12F);

                this.halberdPivot.xRot = Mth.lerp(e, 2.86F, 2.98F);
                this.halberdPivot.yRot = 0.0F;
                this.halberdPivot.zRot = Mth.lerp(e, -0.08F, -0.04F);
                this.halberdSlideY = Mth.lerp(e, 2.0F, -10.0F);
                this.leftGripOffsetY = 24.0F;
                capeExtraX += 0.44F * e;
                legFlare = Math.max(legFlare, 0.36F * e);
            }
            case MELEE_THRUST_RECOVERY -> {
                float e = WardenKinematics.easeInOutSine(smoothProg);
                this.pelvis.y = Mth.lerp(e, HIP_Y + 4.5F, this.pelvis.y);
                this.pelvis.yRot = Mth.lerp(e, 0.16F, this.pelvis.yRot);
                this.torso.yRot = Mth.lerp(e, 0.20F, this.torso.yRot);
                this.torso.xRot = Mth.lerp(e, 0.26F, this.torso.xRot);

                this.rightLeg.xRot = Mth.lerp(e, 0.48F, this.rightLeg.xRot);
                this.rightShin.xRot = Mth.lerp(e, 0.18F, this.rightShin.xRot);
                this.leftLeg.xRot = Mth.lerp(e, -0.52F, this.leftLeg.xRot);
                this.leftShin.xRot = Mth.lerp(e, 0.56F, this.leftShin.xRot);

                this.rightArm.xRot = Mth.lerp(e, -1.42F, this.rightArm.xRot);
                this.rightArm.zRot = Mth.lerp(e, -0.10F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(e, -0.12F, this.rightForearm.xRot);

                this.halberdPivot.xRot = Mth.lerp(e, 2.98F, this.halberdPivot.xRot);
                this.halberdPivot.zRot = Mth.lerp(e, -0.04F, this.halberdPivot.zRot);
                this.halberdSlideY = Mth.lerp(e, -10.0F, this.halberdSlideY);
                this.leftGripOffsetY = Mth.lerp(e, 24.0F, this.leftGripOffsetY);
                capeExtraX += 0.24F * (1.0F - e);
            }
            case VOLLEY_WINDUP -> {
                float e = WardenKinematics.easeOutCubic(smoothProg);
                this.torso.xRot = Mth.lerp(e, this.torso.xRot, -0.14F);
                this.head.xRot -= 0.18F * e;

                // Hold halberd upright planted to right side while left hand raises to channel halo
                this.rightArm.xRot = Mth.lerp(e, this.rightArm.xRot, -0.35F);
                this.rightArm.zRot = Mth.lerp(e, this.rightArm.zRot, 0.42F);
                this.rightForearm.xRot = Mth.lerp(e, this.rightForearm.xRot, -0.25F);
                this.halberdPivot.xRot = Mth.lerp(e, this.halberdPivot.xRot, 0.55F);
                this.halberdPivot.zRot = Mth.lerp(e, this.halberdPivot.zRot, 0.15F);
                this.halberdSlideY = Mth.lerp(e, this.halberdSlideY, 4.0F);

                this.leftArm.xRot = -0.85F * e;
                this.leftArm.zRot = -0.58F - 0.35F * e;
                this.leftForearm.xRot = -0.38F;
            }
            case VOLLEY_RECOVERY -> {
                float e = WardenKinematics.easeInOutSine(smoothProg);
                this.rightArm.xRot = Mth.lerp(e, -0.35F, this.rightArm.xRot);
                this.rightArm.zRot = Mth.lerp(e, 0.42F, this.rightArm.zRot);
                this.rightForearm.xRot = Mth.lerp(e, -0.25F, this.rightForearm.xRot);
                this.halberdPivot.xRot = Mth.lerp(e, 0.55F, this.halberdPivot.xRot);
                this.halberdPivot.zRot = Mth.lerp(e, 0.15F, this.halberdPivot.zRot);
                this.leftArm.xRot = Mth.lerp(e, -0.85F, -0.35F);
                this.leftArm.zRot = Mth.lerp(e, -0.93F, -0.18F);
            }
            case STAGGERED -> {
                float wobble = Mth.sin(ageInTicks * 0.28F) * 0.06F;
                this.pelvis.y = HIP_Y + 9.5F;
                this.torso.xRot = 0.40F;
                this.torso.yRot = 0.0F;
                this.head.xRot = 0.44F;
                this.head.zRot = wobble;

                this.rightArm.xRot = 0.22F;
                this.rightArm.zRot = 0.20F;
                this.rightForearm.xRot = -0.28F;
                this.halberdPivot.xRot = 0.85F;
                this.halberdPivot.zRot = -0.22F;

                this.leftArm.xRot = 0.18F;
                this.leftArm.zRot = -0.22F;
                this.leftForearm.xRot = -0.22F;

                this.rightLeg.xRot = -0.52F;
                this.rightShin.xRot = 0.82F;
                this.leftLeg.xRot = 0.28F;
                this.leftShin.xRot = 0.42F;
            }
            case IDLE -> {}
        }

        // Exact analytical 2-bone IK so the left gauntlet tracks the halberd shaft!
        float gripBlend = WardenKinematics.twoHandGripStrength(action, smoothProg);
        if (gripBlend > 0.001F) {
            solveAndApplyLeftHandGrip(gripBlend);
        }

        // Record live halberd blade base & outer edge tip in entity-local space for the 3D slash ribbon
        computeBladeSampleEntityLocal();

        // Tassets flare with stride & combat lunges
        this.tassetFrontL.xRot = -0.16F - legFlare;
        this.tassetFrontR.xRot = -0.16F - legFlare;
        this.tassetSideL.zRot = -0.22F - legFlare * 0.3F;
        this.tassetSideR.zRot = 0.22F + legFlare * 0.3F;

        // Floating Crescent Ring animation
        float ringSpeed = (action == ActionState.VOLLEY_WINDUP) ? 0.24F
                : (overdrive ? 0.095F : (veil ? 0.065F : 0.015F));
        this.crescentRing.y = -76.0F + Mth.sin(ageInTicks * 0.08F) * 1.8F;
        this.crescentRing.zRot = (action == ActionState.STAGGERED)
                ? 0.25F
                : ageInTicks * ringSpeed;

        // Tattered cape dynamic flutter & slash inertia
        this.cape.xRot = 0.14F + capeExtraX + Mth.sin(ageInTicks * 0.11F) * 0.04F;
        this.cape.zRot = capeExtraZ + Mth.sin(ageInTicks * 0.09F) * 0.025F;
    }

    /**
     * Transforms the chosen grip point on the halberd shaft into torso-local space and solves left-arm 2-bone IK.
     */
    private void solveAndApplyLeftHandGrip(float blend) {
        scratchMat.identity();
        applyPartMatrix(scratchMat, this.rightArm);
        applyPartMatrix(scratchMat, this.rightForearm);
        applyPartMatrix(scratchMat, this.halberdPivot);
        applyPartMatrix(scratchMat, this.halberdRoll);
        if (this.halberdSlideY != 0.0F) {
            scratchMat.translate(0.0F, this.halberdSlideY, 0.0F);
        }
        scratchVec.set(0.0F, this.leftGripOffsetY, 0.0F);
        scratchMat.transformPosition(scratchVec);

        ArmIkResult ik = WardenKinematics.solveLeftArmToTarget(
                LEFT_SHOULDER_X, SHOULDER_Y_REL_TORSO, 0.0F,
                scratchVec.x, scratchVec.y, scratchVec.z,
                WardenKinematics.UPPER_ARM_LENGTH,
                WardenKinematics.FOREARM_GRIP_LENGTH
        );

        if (blend >= 0.999F) {
            this.leftArm.xRot = ik.shoulderXRot();
            this.leftArm.yRot = ik.shoulderYRot();
            this.leftArm.zRot = ik.shoulderZRot();
            this.leftForearm.xRot = ik.elbowXRot();
        } else {
            this.leftArm.xRot = WardenKinematics.lerpAngle(this.leftArm.xRot, ik.shoulderXRot(), blend);
            this.leftArm.yRot = WardenKinematics.lerpAngle(this.leftArm.yRot, ik.shoulderYRot(), blend);
            this.leftArm.zRot = WardenKinematics.lerpAngle(this.leftArm.zRot, ik.shoulderZRot(), blend);
            this.leftForearm.xRot = WardenKinematics.lerpAngle(this.leftForearm.xRot, ik.elbowXRot(), blend);
        }
    }

    /**
     * Computes inner & outer halberd blade edge positions in scaled entity-model space (1/16 block per unit).
     */
    private void computeBladeSampleEntityLocal() {
        scratchMat.identity();
        applyPartMatrix(scratchMat, this.bodyRoot);
        applyPartMatrix(scratchMat, this.pelvis);
        applyPartMatrix(scratchMat, this.torso);
        applyPartMatrix(scratchMat, this.rightArm);
        applyPartMatrix(scratchMat, this.rightForearm);
        applyPartMatrix(scratchMat, this.halberdPivot);
        applyPartMatrix(scratchMat, this.halberdRoll);
        if (this.halberdSlideY != 0.0F) {
            scratchMat.translate(0.0F, this.halberdSlideY, 0.0F);
        }

        // Inner blade socket & outer axe/spear tip along the cutting edge (-Z)
        scratchVec.set(0.0F, -44.0F, -6.0F);
        scratchMat.transformPosition(scratchVec);
        lastBladeBase.set(scratchVec).mul(ChibiMeshBuilder.MODEL_SCALE);

        scratchVec.set(0.0F, -92.0F, -10.5F);
        scratchMat.transformPosition(scratchVec);
        lastBladeTip.set(scratchVec).mul(ChibiMeshBuilder.MODEL_SCALE);

        hasBladeSample = true;
    }

    private void applyPartMatrix(Matrix4f mat, ModelPart part) {
        mat.translate(part.x, part.y, part.z);
        if (part.xRot != 0.0F || part.yRot != 0.0F || part.zRot != 0.0F) {
            scratchQuat.rotationZYX(part.zRot, part.yRot, part.xRot);
            mat.rotate(scratchQuat);
        }
    }
}
