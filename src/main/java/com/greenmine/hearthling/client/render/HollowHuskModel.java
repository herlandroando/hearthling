package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.BowAimPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.HurtFlinchPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.SwingPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.ToolSwingStyle;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.BonePose;
import com.greenmine.hearthling.client.render.ChibiHandGripMath.ItemGripStyle;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.RibbonNode;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.earthling.mobility.GolemLiftMode;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmedModel;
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
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Vector3f;

import java.util.List;

/**
 * Sculpted chibi corrupted-golem model matching the Hollow Husk concept art:
 * - Cracked stone chibi head with asymmetric glowing left violet eye + downward purple crack
 * - 3D jagged forehead amethyst cluster & faceted chest collar crystal
 * - Articulated mossy twin hair tails with green bands, twin copper hairpins, and withered head sprout
 * - Tattered mossy-green overalls & flared skirt with purple corruption veins, leather belt + hip pouch
 * - Tarnished copper-verdigris wrist bracers, mossy explorer boots, and cracked walking staff (when unarmed)
 * - Optional floating amethyst crown spires when rendered as the Hollow Mystic mini-boss
 */
public final class HollowHuskModel<T extends HollowHuskEntity> extends HierarchicalModel<T> implements ArmedModel {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "hollow_husk"), "main");

    private static final float TEX = 1024.0F;

    private static final UvRect UV_FACE_DEFAULT = new UvRect(258, 2, 510, 254);
    private static final UvRect UV_FACE_AGGRO = new UvRect(514, 2, 766, 254);

    private static final UvRect UV_SKIN_SIDE = new UvRect(514, 258, 638, 382);
    private static final UvRect UV_HAIR_SOLID = new UvRect(642, 258, 766, 382);
    private static final UvRect UV_HAIR_MOSS = new UvRect(770, 258, 894, 382);
    private static final UvRect UV_MOSS_TUFT = new UvRect(898, 258, 1022, 382);

    private static final UvRect UV_BANG_DARK = new UvRect(514, 386, 638, 510);
    private static final UvRect UV_TWINTAIL = new UvRect(642, 386, 766, 510);
    private static final UvRect UV_TWINTAIL_INNER = new UvRect(770, 386, 894, 510);
    private static final UvRect UV_SPROUT = new UvRect(898, 386, 1022, 510);

    private static final UvRect UV_APRON_BIB = new UvRect(2, 514, 190, 702);
    private static final UvRect UV_APRON_SKIRT = new UvRect(194, 514, 382, 702);
    private static final UvRect UV_PLEATED_SKIRT = new UvRect(386, 514, 510, 702);
    private static final UvRect UV_DARK_TUNIC = new UvRect(514, 514, 638, 638);
    private static final UvRect UV_AMETHYST = new UvRect(642, 514, 766, 638);
    private static final UvRect UV_COPPER = new UvRect(770, 514, 894, 638);
    private static final UvRect UV_LEATHER = new UvRect(898, 514, 1022, 638);
    private static final UvRect UV_STAFF = new UvRect(514, 642, 638, 766);
    private static final UvRect UV_VINE_RIBBON = new UvRect(642, 642, 766, 766);
    private static final UvRect UV_PIN = new UvRect(770, 642, 894, 766);
    private static final UvRect UV_STRAP = new UvRect(898, 642, 1022, 766);

    private static final UvRect UV_STONE_LIMB = new UvRect(2, 770, 190, 958);
    private static final UvRect UV_JOINT_CAP = new UvRect(194, 770, 318, 894);
    private static final UvRect UV_STONE_HAND = new UvRect(322, 770, 446, 894);
    private static final UvRect UV_MOSSY_BOOT = new UvRect(450, 770, 638, 958);
    private static final UvRect UV_BOOT_SOLE = new UvRect(642, 770, 830, 958);

    private static final Mesh MESH_HEAD_SHELL = buildHeadShellMesh();
    private static final Mesh MESH_FACE_DEFAULT = buildFaceMesh(UV_FACE_DEFAULT);
    private static final Mesh MESH_FACE_AGGRO = buildFaceMesh(UV_FACE_AGGRO);
    private static final Mesh MESH_SPROUT = buildSproutMesh();
    private static final Mesh MESH_TWINTAIL_RIGHT = buildTwinTailMesh(-1.0F);
    private static final Mesh MESH_TWINTAIL_LEFT = buildTwinTailMesh(+1.0F);
    private static final Mesh MESH_HAIR_BACK = buildBackHairMesh();
    private static final Mesh MESH_MYSTIC_CROWN = buildMysticCrownMesh();
    private static final Mesh MESH_TORSO = buildTorsoMesh();
    private static final Mesh MESH_SKIRT_FRONT = buildSkirtPanelMesh(8.4F, 11.4F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_SIDE = buildSkirtSideMesh(11.0F, 14.6F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_BACK_C = buildSkirtPanelMesh(10.5F, 14.4F, 17.5F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_BACK_S = buildSkirtPanelMesh(6.8F, 9.8F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_APRON_SKIRT_C = buildSkirtPanelMesh(11.6F, 15.0F, 16.5F, UV_APRON_SKIRT);
    private static final Mesh MESH_APRON_SKIRT_S = buildSkirtPanelMesh(4.6F, 6.6F, 15.0F, UV_APRON_SKIRT);
    private static final Mesh MESH_UPPER_ARM = buildUpperArmMesh();
    private static final Mesh MESH_FOREARM = buildForearmMesh();
    private static final Mesh MESH_WALKING_STAFF = buildWalkingStaffMesh();
    private static final Mesh MESH_UPPER_LEG = buildUpperLegMesh();
    private static final Mesh MESH_SHIN_BOOT = buildShinBootMesh();

    private final ModelPart root;
    private final ModelPart bodyRoot;
    private final ModelPart head;
    private final ModelPart sprout;
    private final ModelPart hairRight;
    private final ModelPart hairLeft;
    private final ModelPart hairBack;
    private final ModelPart mysticCrown;
    private final ModelPart torso;
    private final ModelPart skirtFrontL;
    private final ModelPart skirtFrontR;
    private final ModelPart skirtSideL;
    private final ModelPart skirtSideR;
    private final ModelPart skirtBackC;
    private final ModelPart skirtBackL;
    private final ModelPart skirtBackR;
    private final ModelPart apronSkirtC;
    private final ModelPart apronSkirtL;
    private final ModelPart apronSkirtR;
    private final ModelPart rightArm;
    private final ModelPart rightForearm;
    private final ModelPart leftArm;
    private final ModelPart leftForearm;
    private final ModelPart rightLeg;
    private final ModelPart rightShin;
    private final ModelPart leftLeg;
    private final ModelPart leftShin;

    private boolean aggroFace = false;
    private boolean showWalkingStaff = false;
    private boolean showMysticCrown = false;

    public HollowHuskModel(ModelPart root) {
        this.root = root;
        this.bodyRoot = root.getChild("body_root");
        this.head = bodyRoot.getChild("head");
        this.sprout = head.getChild("sprout");
        this.hairRight = head.getChild("hair_right");
        this.hairLeft = head.getChild("hair_left");
        this.hairBack = head.getChild("hair_back");
        this.mysticCrown = head.getChild("mystic_crown");
        this.torso = bodyRoot.getChild("torso");
        this.skirtFrontL = torso.getChild("skirt_front_l");
        this.skirtFrontR = torso.getChild("skirt_front_r");
        this.skirtSideL = torso.getChild("skirt_side_l");
        this.skirtSideR = torso.getChild("skirt_side_r");
        this.skirtBackC = torso.getChild("skirt_back_c");
        this.skirtBackL = torso.getChild("skirt_back_l");
        this.skirtBackR = torso.getChild("skirt_back_r");
        this.apronSkirtC = torso.getChild("apron_skirt_c");
        this.apronSkirtL = torso.getChild("apron_skirt_l");
        this.apronSkirtR = torso.getChild("apron_skirt_r");
        this.rightArm = bodyRoot.getChild("right_arm");
        this.rightForearm = rightArm.getChild("right_forearm");
        this.leftArm = bodyRoot.getChild("left_arm");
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

        PartDefinition bodyRoot = root.addOrReplaceChild("body_root", empty, PartPose.ZERO);

        PartDefinition head = bodyRoot.addOrReplaceChild("head", empty, PartPose.offset(0.0F, -34.0F, 0.0F));
        head.addOrReplaceChild("sprout", empty, PartPose.offset(0.0F, -29.8F, -0.5F));
        head.addOrReplaceChild("hair_right", empty, PartPose.offset(-14.2F, -23.5F, 0.0F));
        head.addOrReplaceChild("hair_left", empty, PartPose.offset(14.2F, -23.5F, 0.0F));
        head.addOrReplaceChild("hair_back", empty, PartPose.offset(0.0F, -23.0F, 12.0F));
        head.addOrReplaceChild("mystic_crown", empty, PartPose.offset(0.0F, -32.0F, 0.0F));

        PartDefinition torso = bodyRoot.addOrReplaceChild("torso", empty, PartPose.ZERO);
        torso.addOrReplaceChild("skirt_front_l", empty, PartPose.offsetAndRotation(4.0F, -15.5F, -4.8F, -0.22F, -0.12F, -0.06F));
        torso.addOrReplaceChild("skirt_front_r", empty, PartPose.offsetAndRotation(-4.0F, -15.5F, -4.8F, -0.22F, 0.12F, 0.06F));
        torso.addOrReplaceChild("skirt_side_l", empty, PartPose.offsetAndRotation(8.0F, -15.5F, 0.0F, 0.0F, 0.0F, -0.26F));
        torso.addOrReplaceChild("skirt_side_r", empty, PartPose.offsetAndRotation(-8.0F, -15.5F, 0.0F, 0.0F, 0.0F, 0.26F));
        torso.addOrReplaceChild("skirt_back_c", empty, PartPose.offsetAndRotation(0.0F, -15.5F, 5.0F, 0.26F, 0.0F, 0.0F));
        torso.addOrReplaceChild("skirt_back_l", empty, PartPose.offsetAndRotation(5.8F, -15.5F, 4.4F, 0.24F, 0.26F, -0.10F));
        torso.addOrReplaceChild("skirt_back_r", empty, PartPose.offsetAndRotation(-5.8F, -15.5F, 4.4F, 0.24F, -0.26F, 0.10F));
        torso.addOrReplaceChild("apron_skirt_c", empty, PartPose.offsetAndRotation(0.0F, -15.5F, -5.8F, -0.25F, 0.0F, 0.0F));
        torso.addOrReplaceChild("apron_skirt_l", empty, PartPose.offsetAndRotation(5.6F, -15.5F, -5.4F, -0.24F, -0.24F, -0.10F));
        torso.addOrReplaceChild("apron_skirt_r", empty, PartPose.offsetAndRotation(-5.6F, -15.5F, -5.4F, -0.24F, 0.24F, 0.10F));

        PartDefinition rightArm = bodyRoot.addOrReplaceChild("right_arm", empty, PartPose.offset(-10.2F, -29.2F, 0.0F));
        rightArm.addOrReplaceChild("right_forearm", empty, PartPose.offset(0.0F, 10.2F, 0.0F));
        PartDefinition leftArm = bodyRoot.addOrReplaceChild("left_arm", empty, PartPose.offset(10.2F, -29.2F, 0.0F));
        leftArm.addOrReplaceChild("left_forearm", empty, PartPose.offset(0.0F, 10.2F, 0.0F));

        PartDefinition rightLeg = bodyRoot.addOrReplaceChild("right_leg", empty, PartPose.offset(-4.2F, -14.0F, 0.0F));
        rightLeg.addOrReplaceChild("right_shin", empty, PartPose.offset(0.0F, 13.5F, 0.0F));
        PartDefinition leftLeg = bodyRoot.addOrReplaceChild("left_leg", empty, PartPose.offset(4.2F, -14.0F, 0.0F));
        leftLeg.addOrReplaceChild("left_shin", empty, PartPose.offset(0.0F, 13.5F, 0.0F));

        return LayerDefinition.create(mesh, 1024, 1024);
    }

    private static Mesh buildHeadShellMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv skinSideUv = BoxUv.uniform(UV_SKIN_SIDE);
        BoxUv hairCrownUv = BoxUv.uniform(UV_HAIR_MOSS);
        BoxUv mossUv = BoxUv.uniform(UV_MOSS_TUFT);
        BoxUv gemUv = BoxUv.uniform(UV_AMETHYST);
        BoxUv pinUv = BoxUv.uniform(UV_PIN);

        // Beveled stone head shell
        b.addTaperedBox(0, -27.2F, 0.2F, 22.8F, 21.0F, 0, -23.5F, 0.0F, 27.6F, 24.8F, hairCrownUv);
        b.addTaperedBox(0, -23.5F, 0.0F, 27.6F, 24.8F, 0, -2.2F, 0.0F, 26.8F, 24.4F,
                new BoxUv(null, UV_HAIR_SOLID, UV_SKIN_SIDE, UV_SKIN_SIDE, null, null));
        b.addTaperedBox(0, -2.2F, 0.0F, 26.8F, 24.4F, 0, -0.2F, 0.8F, 21.0F, 21.2F,
                new BoxUv(UV_SKIN_SIDE, UV_HAIR_SOLID, UV_SKIN_SIDE, UV_SKIN_SIDE, null, UV_SKIN_SIDE));

        // Crown dome & moss tufts
        b.addTaperedBox(0, -28.8F, 0.6F, 24.8F, 23.2F, 0, -22.0F, 0.4F, 29.4F, 26.4F,
                new BoxUv(UV_HAIR_SOLID, UV_HAIR_MOSS, UV_HAIR_MOSS, UV_HAIR_MOSS, UV_HAIR_MOSS, null));
        b.addTaperedBox(0, -30.2F, 0.8F, 17.5F, 17.0F, 0, -28.4F, 0.6F, 24.8F, 23.2F, hairCrownUv);

        b.addTaperedBox(-9.5F, -30.0F, -4.5F, 4.6F, 4.2F, -10.0F, -27.2F, -4.5F, 6.6F, 6.0F, mossUv);
        b.addTaperedBox(8.2F, -30.8F, 1.8F, 4.2F, 4.0F, 8.6F, -28.4F, 1.8F, 5.8F, 5.6F, mossUv);

        // Iconic 3D jagged forehead amethyst crystal cluster (3 shards matching concept image!)
        b.addTaperedBox(0.0F, -30.4F, -13.6F, 1.4F, 1.4F, 0.0F, -25.4F, -13.8F, 4.4F, 3.8F, gemUv);
        b.addTaperedBox(0.0F, -25.4F, -13.8F, 4.4F, 3.8F, 0.0F, -21.0F, -13.0F, 2.2F, 2.2F, gemUv);
        b.addTaperedBox(-2.6F, -28.2F, -13.2F, 1.0F, 1.0F, -2.2F, -23.6F, -13.3F, 2.6F, 2.4F, gemUv);
        b.addTaperedBox(2.6F, -28.6F, -13.2F, 1.0F, 1.0F, 2.2F, -23.6F, -13.3F, 2.6F, 2.4F, gemUv);

        // Feathered front bangs framing the crystal & eyes
        b.addCurvedRibbon(List.of(
                new RibbonNode(5.0F, -27.0F, -12.6F, 2.6F, 0.65F, 0.0F),
                new RibbonNode(5.6F, -22.2F, -13.4F, 2.4F, 0.50F, 0.48F),
                new RibbonNode(6.4F, -17.2F, -13.0F, 1.8F, 0.25F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        b.addCurvedRibbon(List.of(
                new RibbonNode(-5.0F, -27.0F, -12.6F, 2.6F, 0.65F, 0.0F),
                new RibbonNode(-5.6F, -22.2F, -13.4F, 2.4F, 0.50F, 0.48F),
                new RibbonNode(-6.4F, -17.2F, -13.0F, 1.8F, 0.25F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        b.addCurvedRibbon(List.of(
                new RibbonNode(-10.2F, -26.2F, -11.8F, 2.5F, 0.70F, 0.0F),
                new RibbonNode(-11.4F, -19.2F, -12.6F, 2.4F, 0.50F, 0.5F),
                new RibbonNode(-12.0F, -12.2F, -12.0F, 1.8F, 0.22F, 1.0F)
        ), 0.92F, 0, 0.38F, -0.38F, 0, 0.92F, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        b.addCurvedRibbon(List.of(
                new RibbonNode(10.2F, -26.2F, -11.8F, 2.5F, 0.70F, 0.0F),
                new RibbonNode(11.4F, -19.2F, -12.6F, 2.4F, 0.50F, 0.5F),
                new RibbonNode(12.0F, -12.2F, -12.0F, 1.8F, 0.22F, 1.0F)
        ), 0.92F, 0, -0.38F, 0.38F, 0, 0.92F, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        // Twin tarnished copper hairpins on her left bang (matching reference art!)
        b.addTaperedBox(7.2F, -21.2F, -13.9F, 6.0F, 1.1F, 7.6F, -19.9F, -13.9F, 6.0F, 1.1F, pinUv);
        b.addTaperedBox(7.6F, -18.6F, -13.9F, 6.0F, 1.1F, 8.0F, -17.3F, -13.9F, 6.0F, 1.1F, pinUv);

        return b.build();
    }

    private static Mesh buildFaceMesh(UvRect faceUv) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addQuadRaw(
                -13.8F, -23.5F, -12.42F, faceUv.u0(), faceUv.v0(),
                -13.4F, -2.2F, -12.22F, faceUv.u0(), faceUv.v1(),
                13.4F, -2.2F, -12.22F, faceUv.u1(), faceUv.v1(),
                13.8F, -23.5F, -12.42F, faceUv.u1(), faceUv.v0()
        );
        return b.build();
    }

    private static Mesh buildSproutMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.6F, 0.0F, 3.0F, 0.25F, 0.0F),
                new RibbonNode(-0.6F, -3.5F, -0.3F, 3.4F, 0.22F, 0.45F),
                new RibbonNode(1.6F, -7.2F, -0.4F, 3.6F, 0.14F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_SPROUT, UV_SPROUT, null);
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.6F, 0.0F, 3.0F, 0.22F, 0.0F),
                new RibbonNode(-0.6F, -3.5F, -0.3F, 3.4F, 0.18F, 0.45F),
                new RibbonNode(1.6F, -7.2F, -0.4F, 3.6F, 0.12F, 1.0F)
        ), 0, 0, 1, -1, 0, 0, UV_SPROUT, UV_SPROUT, null);
        return b.build();
    }

    /** Volumetric twin-tails with green hair ties matching the Hollow Husk concept art. */
    private static Mesh buildTwinTailMesh(float side) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv bandUv = BoxUv.uniform(UV_STRAP);
        BoxUv hairUv = BoxUv.uniform(UV_HAIR_SOLID);

        // Green mossy hair band securing the twin-tail
        b.addTaperedBox(side * 0.2F, -1.0F, 0.0F, 3.2F, 4.4F, side * 0.4F, 2.2F, 0.0F, 3.6F, 4.8F, bandUv);
        // Sculpted twin-tail core volume
        b.addTaperedBox(side * 1.4F, 1.8F, 0.0F, 5.2F, 5.8F, side * 2.8F, 16.5F, 0.6F, 4.6F, 5.2F, hairUv);
        // Feathered ragged moss-tipped strands
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 1.6F, 2.0F, -2.4F, 3.0F, 0.8F, 0.0F),
                new RibbonNode(side * 3.4F, 12.5F, -2.0F, 3.4F, 0.65F, 0.52F),
                new RibbonNode(side * 4.6F, 22.8F, -1.2F, 2.8F, 0.28F, 1.0F)
        ), 0.85F, 0, -0.52F * side, 0.52F * side, 0, 0.85F, UV_TWINTAIL, UV_TWINTAIL_INNER, UV_HAIR_SOLID);
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 1.6F, 2.0F, 2.2F, 3.0F, 0.8F, 0.0F),
                new RibbonNode(side * 3.2F, 12.0F, 2.8F, 3.4F, 0.65F, 0.52F),
                new RibbonNode(side * 4.2F, 22.0F, 3.4F, 2.8F, 0.28F, 1.0F)
        ), 0, 0, 1, -side, 0, 0, UV_TWINTAIL, UV_TWINTAIL_INNER, UV_HAIR_SOLID);

        return b.build();
    }

    private static Mesh buildBackHairMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, 0.4F, 6.8F, 1.1F, 0.0F),
                new RibbonNode(0.0F, 10.5F, 1.4F, 7.2F, 0.85F, 0.52F),
                new RibbonNode(0.0F, 20.5F, 3.0F, 6.4F, 0.35F, 1.0F)
        ), 1, 0, 0, 0, 0, -1, UV_TWINTAIL, UV_TWINTAIL_INNER, UV_HAIR_SOLID);
        return b.build();
    }

    private static Mesh buildMysticCrownMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv gemUv = BoxUv.uniform(UV_AMETHYST);
        b.addTaperedBox(0.0F, -6.5F, 0.0F, 1.0F, 1.0F, 0.0F, -1.5F, 0.0F, 3.4F, 3.4F, gemUv);
        b.addTaperedBox(0.0F, -1.5F, 0.0F, 3.4F, 3.4F, 0.0F, 2.5F, 0.0F, 1.2F, 1.2F, gemUv);
        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addTaperedBox(side * 8.0F, -3.5F, 1.5F, 0.9F, 0.9F, side * 8.0F, 0.5F, 1.5F, 2.6F, 2.6F, gemUv);
            b.addTaperedBox(side * 8.0F, 0.5F, 1.5F, 2.6F, 2.6F, side * 8.0F, 3.5F, 1.5F, 1.0F, 1.0F, gemUv);
        }
        return b.build();
    }

    private static Mesh buildTorsoMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv skinUv = BoxUv.uniform(UV_SKIN_SIDE);
        BoxUv tunicUv = BoxUv.uniform(UV_DARK_TUNIC);
        BoxUv strapUv = BoxUv.uniform(UV_STRAP);
        BoxUv leatherUv = BoxUv.uniform(UV_LEATHER);
        BoxUv mossUv = BoxUv.uniform(UV_MOSS_TUFT);
        BoxUv gemUv = BoxUv.uniform(UV_AMETHYST);

        b.addTaperedBox(0, -35.2F, 0, 6.0F, 6.0F, 0, -31.2F, 0, 6.6F, 6.6F, skinUv);
        b.addTaperedBox(0, -32.6F, 0, 10.0F, 8.6F, 0, -29.6F, 0, 11.8F, 9.4F, tunicUv);
        b.addTaperedBox(0, -30.8F, 0, 17.0F, 10.4F, 0, -20.0F, 0, 14.4F, 9.4F, tunicUv);
        b.addTaperedBox(0, -20.0F, 0, 14.4F, 9.4F, 0, -13.6F, 0, 16.4F, 10.4F, tunicUv);

        // Glowing 3D amethyst collar core
        b.addTaperedBox(0, -32.4F, -5.6F, 1.4F, 1.4F, 0, -29.6F, -6.4F, 5.0F, 2.8F, gemUv);
        b.addTaperedBox(0, -29.6F, -6.4F, 5.0F, 2.8F, 0, -26.8F, -5.6F, 1.4F, 1.4F, gemUv);

        // Tattered mossy overalls bib & shoulder straps
        b.addTaperedBox(0, -29.4F, -5.6F, 11.8F, 1.6F, 0, -17.2F, -5.4F, 13.0F, 1.6F,
                new BoxUv(UV_APRON_BIB, UV_STRAP, UV_STRAP, UV_STRAP, UV_STRAP, UV_STRAP));
        b.addBox(-7.0F, -31.3F, -6.1F, 2.6F, 4.5F, 12.2F, strapUv);
        b.addBox(4.4F, -31.3F, -6.1F, 2.6F, 4.5F, 12.2F, strapUv);

        // Shoulder moss patches (asymmetric like the reference image!)
        b.addTaperedBox(6.2F, -32.2F, -2.0F, 4.4F, 5.6F, 6.6F, -29.6F, -2.0F, 5.6F, 6.8F, mossUv);
        b.addTaperedBox(-6.4F, -31.6F, 1.5F, 3.6F, 4.4F, -6.8F, -29.6F, 1.5F, 4.6F, 5.2F, mossUv);

        // Chestnut leather belt & hip pouch
        b.addTaperedBox(0, -18.2F, 0, 15.8F, 10.8F, 0, -14.8F, 0, 16.8F, 11.4F, leatherUv);
        b.addTaperedBox(8.6F, -17.6F, -0.2F, 4.4F, 6.4F, 9.4F, -11.2F, -0.2F, 4.8F, 6.8F, leatherUv);

        // 3D dark purple-veined vines wrapping waist & apron
        b.addCurvedRibbon(List.of(
                new RibbonNode(-7.2F, -16.8F, -5.8F, 1.6F, 0.25F, 0.0F),
                new RibbonNode(-0.5F, -14.8F, -6.4F, 1.8F, 0.25F, 0.5F),
                new RibbonNode(6.8F, -16.2F, -5.9F, 1.6F, 0.25F, 1.0F)
        ), 0, 1, 0, 0, 0, 1, UV_VINE_RIBBON, UV_VINE_RIBBON, null);

        return b.build();
    }

    private static Mesh buildSkirtPanelMesh(float topW, float botW, float len, UvRect uv) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, topW, 1.6F, 0, len, 0, botW, 1.8F, BoxUv.uniform(uv));
        return b.build();
    }

    private static Mesh buildSkirtSideMesh(float topD, float botD, float len, UvRect uv) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0, 0, 1.6F, topD, 0, len, 0, 1.8F, botD, BoxUv.uniform(uv));
        return b.build();
    }

    private static Mesh buildUpperArmMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, -2.0F, 0, 6.4F, 6.4F, 0, 5.8F, 0, 7.2F, 7.2F, BoxUv.uniform(UV_DARK_TUNIC));
        b.addTaperedBox(0, 1.0F, 0, 5.0F, 5.0F, 0, 10.4F, 0, 4.6F, 4.6F, BoxUv.uniform(UV_STONE_LIMB));
        b.addTaperedBox(0, 8.6F, 0, 5.2F, 5.2F, 0, 11.4F, 0, 5.2F, 5.2F, BoxUv.uniform(UV_JOINT_CAP));
        return b.build();
    }

    private static Mesh buildForearmMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0.0F, 0, 4.4F, 4.4F, 0, 8.6F, 0, 4.2F, 4.2F, BoxUv.uniform(UV_STONE_LIMB));
        // Tarnished copper & verdigris wrist bracer
        b.addTaperedBox(0, 2.2F, 0, 6.2F, 6.2F, 0, 8.0F, 0, 5.4F, 5.4F, BoxUv.uniform(UV_COPPER));
        b.addTaperedBox(0, 7.8F, 0, 4.8F, 4.8F, 0, 12.2F, 0, 4.4F, 4.4F, BoxUv.uniform(UV_STONE_HAND));
        return b.build();
    }

    private static Mesh buildWalkingStaffMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv staffUv = BoxUv.uniform(UV_STAFF);
        // Cracked crooked walking stick passing squarely through the stone fist center (0, 10.0, 0)
        b.addTaperedBox(0.0F, 9.0F, 0.0F, 2.4F, 2.4F, 0.0F, 33.0F, -1.6F, 1.8F, 1.8F, staffUv);
        b.addTaperedBox(0.0F, 2.2F, 0.6F, 2.0F, 2.0F, 0.0F, 9.6F, 0.0F, 2.4F, 2.4F, staffUv);
        return b.build();
    }

    private static Mesh buildUpperLegMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0.0F, 0, 7.4F, 7.4F, 0, 13.6F, 0, 6.4F, 6.4F, BoxUv.uniform(UV_STONE_LIMB));
        b.addTaperedBox(0, 11.0F, -0.4F, 6.8F, 7.2F, 0, 15.2F, -0.4F, 6.4F, 6.8F, BoxUv.uniform(UV_JOINT_CAP));
        return b.build();
    }

    private static Mesh buildShinBootMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, 0.0F, 0, 6.0F, 6.0F, 0, 11.4F, 0, 5.6F, 5.6F, BoxUv.uniform(UV_STONE_LIMB));
        b.addTaperedBox(0, 10.6F, -0.2F, 7.6F, 7.8F, 0, 15.2F, -0.2F, 7.0F, 7.4F, BoxUv.uniform(UV_MOSSY_BOOT));
        b.addTaperedBox(0, 14.8F, -0.6F, 6.8F, 8.0F, 0, 21.8F, -0.8F, 7.2F, 8.6F, BoxUv.uniform(UV_MOSSY_BOOT));
        b.addTaperedBox(0, 21.6F, -1.8F, 7.8F, 11.2F, 0, 24.5F, -1.8F, 8.0F, 11.4F, BoxUv.uniform(UV_BOOT_SOLE));
        return b.build();
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int light, int overlay, int color) {
        float a = FastColor.ARGB32.alpha(color) / 255.0F;
        float r = FastColor.ARGB32.red(color) / 255.0F;
        float g = FastColor.ARGB32.green(color) / 255.0F;
        float b = FastColor.ARGB32.blue(color) / 255.0F;

        poseStack.pushPose();
        this.bodyRoot.translateAndRotate(poseStack);

        poseStack.pushPose();
        this.head.translateAndRotate(poseStack);
        MESH_HEAD_SHELL.render(poseStack, vc, light, overlay, r, g, b, a);
        (this.aggroFace ? MESH_FACE_AGGRO : MESH_FACE_DEFAULT).render(poseStack, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.sprout, MESH_SPROUT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairRight, MESH_TWINTAIL_RIGHT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairLeft, MESH_TWINTAIL_LEFT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairBack, MESH_HAIR_BACK, vc, light, overlay, r, g, b, a);
        if (this.showMysticCrown) {
            renderChildMesh(poseStack, this.mysticCrown, MESH_MYSTIC_CROWN, vc, light, overlay, r, g, b, a);
        }
        poseStack.popPose();

        poseStack.pushPose();
        this.torso.translateAndRotate(poseStack);
        MESH_TORSO.render(poseStack, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtFrontL, MESH_SKIRT_FRONT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtFrontR, MESH_SKIRT_FRONT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtSideL, MESH_SKIRT_SIDE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtSideR, MESH_SKIRT_SIDE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtBackC, MESH_SKIRT_BACK_C, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtBackL, MESH_SKIRT_BACK_S, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.skirtBackR, MESH_SKIRT_BACK_S, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.apronSkirtC, MESH_APRON_SKIRT_C, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.apronSkirtL, MESH_APRON_SKIRT_S, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.apronSkirtR, MESH_APRON_SKIRT_S, vc, light, overlay, r, g, b, a);
        poseStack.popPose();

        // Arms (+ optional walking staff when unarmed)
        poseStack.pushPose();
        this.rightArm.translateAndRotate(poseStack);
        MESH_UPPER_ARM.render(poseStack, vc, light, overlay, r, g, b, a);
        poseStack.pushPose();
        this.rightForearm.translateAndRotate(poseStack);
        MESH_FOREARM.render(poseStack, vc, light, overlay, r, g, b, a);
        if (this.showWalkingStaff) {
            MESH_WALKING_STAFF.render(poseStack, vc, light, overlay, r, g, b, a);
        }
        poseStack.popPose();
        poseStack.popPose();

        renderTwoSegmentLimb(poseStack, this.leftArm, MESH_UPPER_ARM, this.leftForearm, MESH_FOREARM, vc, light, overlay, r, g, b, a);
        renderTwoSegmentLimb(poseStack, this.rightLeg, MESH_UPPER_LEG, this.rightShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);
        renderTwoSegmentLimb(poseStack, this.leftLeg, MESH_UPPER_LEG, this.leftShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);

        poseStack.popPose();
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

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        HollowHuskAnimState anim = HollowHuskRenderer.getAnimState(entity);
        anim.updateIfNewTick(entity);
        float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);

        float bowAimW = anim.getBowAimWeight(pt);
        float bowDraw = anim.getBowDrawProgress(pt);
        float bowRecoil = anim.getBowReleaseRecoil(pt);
        float castW = anim.getCastWeight(pt);
        float grappleW = anim.getGrappleWeight(pt);
        float chaseLean = anim.getChaseLean(pt);
        float hurtW = anim.getHurtRecoil(pt);
        float dynamicFlare = anim.getSkirtFlare(pt);

        this.aggroFace = entity.isAggressive() || entity.isAimingBow() || entity.getCastingTicks() > 0;
        this.showWalkingStaff = entity.getMainHandItem().isEmpty();
        this.showMysticCrown = entity.isMiniBoss();

        this.bodyRoot.setPos(0.0F, 0.0F, 0.0F);
        this.bodyRoot.xRot = chaseLean * 0.14F;
        this.bodyRoot.yRot = 0.0F;
        this.bodyRoot.zRot = 0.0F;

        this.rightForearm.yRot = 0.0F;
        this.rightForearm.zRot = 0.0F;
        this.leftForearm.yRot = 0.0F;
        this.leftForearm.zRot = 0.0F;

        // Weary slight forward slump & head tilt
        float idleBob = Mth.sin(ageInTicks * 0.065F) * 0.35F;
        this.head.y = -34.0F + idleBob * 0.30F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F) + (this.aggroFace ? 0.02F : 0.08F);
        this.head.zRot = Mth.sin(ageInTicks * 0.045F) * 0.055F;

        float walk = Mth.cos(limbSwing * 0.6662F) * 0.85F * limbSwingAmount;
        this.rightLeg.xRot = walk;
        this.leftLeg.xRot = -walk;
        this.rightLeg.zRot = 0.04F;
        this.leftLeg.zRot = -0.04F;
        this.rightShin.xRot = Math.max(0.0F, -walk * 0.58F);
        this.leftShin.xRot = Math.max(0.0F, walk * 0.58F);

        ItemGripStyle gripStyle = ChibiItemInHandLayer.classifyGripStyle(entity.getMainHandItem());
        ToolSwingStyle swingStyle = anim.getActiveSwingStyle(entity);

        float readyArmLift = this.showWalkingStaff ? 0.18F : switch (gripStyle) {
            case SWORD -> 0.36F;
            case STAFF -> 0.48F;
            case HANDHELD_TOOL -> 0.28F;
            default -> 0.10F;
        };
        this.rightArm.xRot = -walk * 0.62F - readyArmLift;
        this.leftArm.xRot = walk * 0.62F;
        this.rightArm.yRot = (gripStyle == ItemGripStyle.SWORD) ? -0.10F : 0.0F;
        this.leftArm.yRot = 0.0F;
        this.rightArm.zRot = 0.16F + (gripStyle == ItemGripStyle.SWORD ? 0.08F : 0.0F);
        this.leftArm.zRot = -0.16F;
        this.rightForearm.xRot = this.showWalkingStaff ? -0.26F : -0.44F;
        this.leftForearm.xRot = -0.20F;

        // Smooth two-handed Bow aiming + draw tension + release recoil
        if (bowAimW > 0.01F) {
            BowAimPose bowPose = ChibiAnimCurves.evaluateBowAim(bowDraw, bowRecoil, this.head.xRot, this.head.yRot);
            this.rightArm.xRot = Mth.lerp(bowAimW, this.rightArm.xRot, bowPose.rightArmXRot());
            this.rightArm.yRot = Mth.lerp(bowAimW, this.rightArm.yRot, bowPose.rightArmYRot());
            this.rightArm.zRot = Mth.lerp(bowAimW, this.rightArm.zRot, bowPose.rightArmZRot());
            this.rightForearm.xRot = Mth.lerp(bowAimW, this.rightForearm.xRot, bowPose.rightForearmXRot());
            this.leftArm.xRot = Mth.lerp(bowAimW, this.leftArm.xRot, bowPose.leftArmXRot());
            this.leftArm.yRot = Mth.lerp(bowAimW, this.leftArm.yRot, bowPose.leftArmYRot());
            this.leftArm.zRot = Mth.lerp(bowAimW, this.leftArm.zRot, bowPose.leftArmZRot());
            this.leftForearm.xRot = Mth.lerp(bowAimW, this.leftForearm.xRot, bowPose.leftForearmXRot());
            this.bodyRoot.yRot += bowAimW * bowPose.torsoYRot();
            this.head.yRot -= bowAimW * bowPose.torsoYRot() * 0.85F;
        }

        // Smooth Shadow-Vine Rope grapple yank pose
        if (grappleW > 0.01F) {
            float castPulse = Mth.sin(ageInTicks * 0.35F);
            this.leftArm.xRot = Mth.lerp(grappleW, this.leftArm.xRot, -2.35F + castPulse * 0.08F);
            this.leftArm.zRot = Mth.lerp(grappleW, this.leftArm.zRot, -0.22F);
            this.leftForearm.xRot = Mth.lerp(grappleW, this.leftForearm.xRot, -0.15F);
        }

        // Smooth Spell Cast wind-up / pulse pose
        if (castW > 0.01F) {
            float castPulse = Mth.sin(ageInTicks * 0.35F);
            this.bodyRoot.y -= castW * (0.9F + Math.abs(castPulse) * 0.7F);
            this.rightArm.xRot = Mth.lerp(castW, this.rightArm.xRot, -1.98F + castPulse * 0.14F);
            this.rightArm.zRot = Mth.lerp(castW, this.rightArm.zRot, 0.24F);
            this.rightForearm.xRot = Mth.lerp(castW, this.rightForearm.xRot, -0.28F);
            this.leftArm.xRot = Mth.lerp(castW * 0.65F, this.leftArm.xRot, -0.82F - castPulse * 0.08F);
            this.leftArm.zRot = Mth.lerp(castW * 0.65F, this.leftArm.zRot, -0.38F);
        }

        // 3-phase weapon-aware melee swing (sword slash / axe chop / staff pulse / unarmed slam)
        if (this.attackTime > 0.0F && bowAimW < 0.35F) {
            SwingPose swing = ChibiAnimCurves.evaluateSwing(
                    swingStyle, this.attackTime, headPitch * ((float) Math.PI / 180.0F));
            this.rightArm.xRot = -0.22F + swing.armXRot();
            this.rightArm.yRot = swing.armYRot();
            this.rightArm.zRot = 0.16F + swing.armZRot();
            this.rightForearm.xRot = -0.24F + swing.forearmXRot();
            this.rightForearm.zRot = swing.forearmZRot();
            this.bodyRoot.yRot += swing.torsoYRot();
            this.bodyRoot.xRot += swing.torsoXRot();
            this.bodyRoot.y += swing.bodyDropY();
            this.head.yRot -= swing.torsoYRot() * 0.70F;
            dynamicFlare += Math.abs(swing.torsoYRot()) * 0.30F;
        }

        // Snappy hurt/flinch recoil on hit
        if (hurtW > 0.01F) {
            HurtFlinchPose flinch = ChibiAnimCurves.evaluateHurtFlinch(hurtW);
            this.bodyRoot.xRot += flinch.torsoXRot();
            this.bodyRoot.y += flinch.bodyDropY();
            this.head.xRot += flinch.headXRot();
            this.leftArm.xRot += flinch.armXRot();
            this.leftArm.zRot -= flinch.armZRot();
            if (this.attackTime <= 0.0F && bowAimW < 0.2F) {
                this.rightArm.xRot += flinch.armXRot() * 0.85F;
                this.rightArm.zRot += flinch.armZRot() * 0.85F;
            }
        }

        // Twin-tail & sprout sway + tattered skirt flare
        float sway = Mth.sin(ageInTicks * 0.075F) * 0.04F + limbSwingAmount * 0.12F + chaseLean * 0.08F;
        this.hairRight.zRot = 0.08F + sway;
        this.hairLeft.zRot = -0.08F - sway;
        this.hairBack.xRot = 0.04F + sway + chaseLean * 0.12F;
        this.sprout.zRot = Mth.sin(ageInTicks * 0.11F) * 0.08F + hurtW * 0.22F;

        if (this.showMysticCrown) {
            float crownSpeed = 0.04F + castW * 0.14F;
            this.mysticCrown.y = -32.5F - castW * 1.4F + Mth.sin(ageInTicks * (0.10F + castW * 0.16F)) * 0.9F;
            this.mysticCrown.yRot = ageInTicks * crownSpeed;
        }

        float flare = Math.max(limbSwingAmount * 0.28F, dynamicFlare);
        this.skirtFrontL.xRot = -0.22F - flare;
        this.skirtFrontR.xRot = -0.22F - flare;
        this.apronSkirtC.xRot = -0.25F - flare;
        this.apronSkirtL.xRot = -0.24F - flare;
        this.apronSkirtR.xRot = -0.24F - flare;
        this.skirtBackC.xRot = 0.26F + flare;
        this.skirtBackL.xRot = 0.24F + flare;
        this.skirtBackR.xRot = 0.24F + flare;
        this.skirtSideL.zRot = -0.26F - flare * 0.45F;
        this.skirtSideR.zRot = 0.26F + flare * 0.45F;
    }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack poseStack) {
        this.bodyRoot.translateAndRotate(poseStack);
        ModelPart upper = (arm == HumanoidArm.LEFT) ? this.leftArm : this.rightArm;
        ModelPart lower = (arm == HumanoidArm.LEFT) ? this.leftForearm : this.rightForearm;
        upper.translateAndRotate(poseStack);
        lower.translateAndRotate(poseStack);
        // Exact center of the sculpted stone fist (y = 10.0 / 16.0), unscaled for ChibiItemInHandLayer
        poseStack.translate(
                ChibiHandGripMath.FIST_CENTER_X,
                ChibiHandGripMath.FIST_CENTER_Y,
                ChibiHandGripMath.FIST_CENTER_Z
        );
    }

    public Vector3f computeHandPointInEntitySpace(HumanoidArm arm, float scaleXZ, float scaleY, float bodyYawDeg,
                                                  float extraLocalX, float extraLocalY, float extraLocalZ) {
        ModelPart upper = (arm == HumanoidArm.LEFT) ? this.leftArm : this.rightArm;
        ModelPart lower = (arm == HumanoidArm.LEFT) ? this.leftForearm : this.rightForearm;
        return ChibiHandGripMath.computeHandPointInEntitySpace(
                scaleXZ, scaleY, bodyYawDeg,
                extraLocalX, extraLocalY, extraLocalZ,
                new BonePose(bodyRoot.x, bodyRoot.y, bodyRoot.z, bodyRoot.xRot, bodyRoot.yRot, bodyRoot.zRot),
                new BonePose(upper.x, upper.y, upper.z, upper.xRot, upper.yRot, upper.zRot),
                new BonePose(lower.x, lower.y, lower.z, lower.xRot, lower.yRot, lower.zRot)
        );
    }
}
