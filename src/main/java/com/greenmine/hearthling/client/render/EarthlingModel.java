package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.BowAimPose;
import com.greenmine.hearthling.client.render.ChibiAnimCurves.GreetingWavePose;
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
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.entity.EarthlingEntity;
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
 * Pure-Forge sculpted chibi anime Earthling golem girl rig (~1.50 blocks tall, ~1:2.5 head-to-body ratio):
 * - Beveled/tapered anime chibi head & soft jawline with 5 dynamic cel-shaded expressions
 *   (DEFAULT, HAPPY, BLINK, SLEEPY, CONFUSED) on a 1024x1024 atlas
 * - Lush outward-flaring layered bob hair with curved volumetric feathered ribbons, warm copper-orange
 *   underside tips, sweeping feathered amethyst front streak, twin copper hairpins, 3D moss tufts & bouncy ahoge
 * - Petite tapered torso, glowing faceted amethyst collar gem, mossy green apron with stitched pocket &
 *   3D wrapped vines, flared A-line pleated dark skirt, explorer backpack, articulated iron/stone limbs,
 *   flared copper bracers & chunky copper-toed boots
 * - Expressive hands-on-hips idle stance + full compatibility with all work/sim/mobility animations
 */
public final class EarthlingModel extends HierarchicalModel<EarthlingEntity> implements ArmedModel {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "earthling"), "main");

    public enum Expression {
        DEFAULT, HAPPY, BLINK, SLEEPY, CONFUSED
    }

    private static final float TEX = 1024.0F;

    // 1024x1024 UV Atlas Rectangles (matching scripts/generate_earthling_textures.py)
    private static final UvRect UV_FACE_BASE = new UvRect(2, 2, 254, 254);
    private static final UvRect UV_FACE_DEFAULT = new UvRect(258, 2, 510, 254);
    private static final UvRect UV_FACE_HAPPY = new UvRect(514, 2, 766, 254);
    private static final UvRect UV_FACE_BLINK = new UvRect(770, 2, 1022, 254);
    private static final UvRect UV_FACE_SLEEPY = new UvRect(2, 258, 254, 510);
    private static final UvRect UV_FACE_CONFUSED = new UvRect(258, 258, 510, 510);

    private static final UvRect UV_SKIN_SIDE = new UvRect(514, 258, 638, 382);
    private static final UvRect UV_HAIR_SOLID = new UvRect(642, 258, 766, 382);
    private static final UvRect UV_HAIR_MOSS = new UvRect(770, 258, 894, 382);
    private static final UvRect UV_MOSS_TUFT = new UvRect(898, 258, 1022, 382);

    private static final UvRect UV_BANG_DARK = new UvRect(514, 386, 638, 510);
    private static final UvRect UV_BOB_ORANGE = new UvRect(642, 386, 766, 510);
    private static final UvRect UV_INNER_ORANGE = new UvRect(770, 386, 894, 510);
    private static final UvRect UV_AMETHYST_STRAND = new UvRect(898, 386, 1022, 510);

    private static final UvRect UV_APRON_BIB = new UvRect(2, 514, 190, 702);
    private static final UvRect UV_APRON_SKIRT = new UvRect(194, 514, 382, 702);
    private static final UvRect UV_PLEATED_SKIRT = new UvRect(386, 514, 510, 702);
    private static final UvRect UV_DARK_SHIRT = new UvRect(514, 514, 638, 638);
    private static final UvRect UV_AMETHYST_GEM = new UvRect(642, 514, 766, 638);
    private static final UvRect UV_COPPER = new UvRect(770, 514, 894, 638);
    private static final UvRect UV_LEATHER = new UvRect(898, 514, 1022, 638);
    private static final UvRect UV_BACKPACK = new UvRect(514, 642, 638, 766);
    private static final UvRect UV_VINE_LEAF = new UvRect(642, 642, 766, 766);
    private static final UvRect UV_AHOGE = new UvRect(770, 642, 894, 766);
    private static final UvRect UV_STRAP = new UvRect(898, 642, 1022, 766);

    private static final UvRect UV_IRON_LIMB = new UvRect(2, 770, 190, 958);
    private static final UvRect UV_JOINT_CAP = new UvRect(194, 770, 318, 894);
    private static final UvRect UV_STONE_HAND = new UvRect(322, 770, 446, 894);
    private static final UvRect UV_BOOT_LEATHER = new UvRect(450, 770, 638, 958);
    private static final UvRect UV_BOOT_COPPER_TOE = new UvRect(642, 770, 830, 958);

    // Precomputed immutable sculpted meshes (zero per-frame allocation)
    private static final Mesh MESH_HEAD_SHELL = buildHeadShellMesh();
    private static final Mesh MESH_FACE_DEFAULT = buildFaceMesh(UV_FACE_DEFAULT);
    private static final Mesh MESH_FACE_HAPPY = buildFaceMesh(UV_FACE_HAPPY);
    private static final Mesh MESH_FACE_BLINK = buildFaceMesh(UV_FACE_BLINK);
    private static final Mesh MESH_FACE_SLEEPY = buildFaceMesh(UV_FACE_SLEEPY);
    private static final Mesh MESH_FACE_CONFUSED = buildFaceMesh(UV_FACE_CONFUSED);
    private static final Mesh MESH_AHOGE = buildAhogeMesh();
    private static final Mesh MESH_AMETHYST_BANG = buildAmethystBangMesh();
    private static final Mesh MESH_HAIR_RIGHT = buildSideHairMesh(-1.0F);
    private static final Mesh MESH_HAIR_LEFT = buildSideHairMesh(+1.0F);
    private static final Mesh MESH_HAIR_BACK = buildBackHairMesh();
    private static final Mesh MESH_TORSO = buildTorsoMesh();
    private static final Mesh MESH_SKIRT_FRONT = buildSkirtPanelMesh(8.4F, 11.2F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_SIDE = buildSkirtSideMesh(11.0F, 14.5F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_BACK_C = buildSkirtPanelMesh(10.5F, 14.2F, 17.5F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_SKIRT_BACK_S = buildSkirtPanelMesh(6.8F, 9.6F, 17.0F, UV_PLEATED_SKIRT);
    private static final Mesh MESH_APRON_SKIRT_C = buildSkirtPanelMesh(11.6F, 14.8F, 16.0F, UV_APRON_SKIRT);
    private static final Mesh MESH_APRON_SKIRT_S = buildSkirtPanelMesh(4.6F, 6.4F, 14.5F, UV_APRON_SKIRT);
    private static final Mesh MESH_UPPER_ARM = buildUpperArmMesh();
    private static final Mesh MESH_FOREARM = buildForearmMesh();
    private static final Mesh MESH_UPPER_LEG = buildUpperLegMesh();
    private static final Mesh MESH_SHIN_BOOT = buildShinBootMesh();

    // Animated bone hierarchy
    private final ModelPart root;
    private final ModelPart bodyRoot;
    private final ModelPart head;
    private final ModelPart ahoge;
    private final ModelPart amethystBang;
    private final ModelPart hairRight;
    private final ModelPart hairLeft;
    private final ModelPart hairBack;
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

    private Expression currentExpression = Expression.DEFAULT;

    public EarthlingModel(ModelPart root) {
        this.root = root;
        this.bodyRoot = root.getChild("body_root");
        this.head = bodyRoot.getChild("head");
        this.ahoge = head.getChild("ahoge");
        this.amethystBang = head.getChild("amethyst_bang");
        this.hairRight = head.getChild("hair_right");
        this.hairLeft = head.getChild("hair_left");
        this.hairBack = head.getChild("hair_back");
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

    public boolean isEyesClosedExpression() {
        return currentExpression == Expression.BLINK || currentExpression == Expression.HAPPY;
    }

    /**
     * Translates and rotates the PoseStack into the Earthling's head bone space
     * so role accessories track head pitch, yaw, and body animations cleanly.
     */
    public void translateToHead(PoseStack poseStack) {
        this.bodyRoot.translateAndRotate(poseStack);
        this.head.translateAndRotate(poseStack);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        CubeListBuilder empty = CubeListBuilder.create();

        PartDefinition bodyRoot = root.addOrReplaceChild("body_root", empty, PartPose.ZERO);

        // Head pivot at y = -34.0F (~1.50 blocks total height at 0.25 scale)
        PartDefinition head = bodyRoot.addOrReplaceChild("head", empty, PartPose.offset(0.0F, -34.0F, 0.0F));
        head.addOrReplaceChild("ahoge", empty, PartPose.offset(0.5F, -29.2F, -1.5F));
        head.addOrReplaceChild("amethyst_bang", empty, PartPose.offsetAndRotation(-1.4F, -26.5F, -12.8F, -0.08F, 0.0F, 0.16F));
        head.addOrReplaceChild("hair_right", empty, PartPose.offset(-13.6F, -23.0F, 0.0F));
        head.addOrReplaceChild("hair_left", empty, PartPose.offset(13.6F, -23.0F, 0.0F));
        head.addOrReplaceChild("hair_back", empty, PartPose.offset(0.0F, -23.0F, 12.0F));

        // Torso & flared A-line skirt pivots at waist y = -15.5F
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

        // Articulated 2-segment arms
        PartDefinition rightArm = bodyRoot.addOrReplaceChild("right_arm", empty, PartPose.offset(-10.2F, -29.2F, 0.0F));
        rightArm.addOrReplaceChild("right_forearm", empty, PartPose.offset(0.0F, 10.2F, 0.0F));
        PartDefinition leftArm = bodyRoot.addOrReplaceChild("left_arm", empty, PartPose.offset(10.2F, -29.2F, 0.0F));
        leftArm.addOrReplaceChild("left_forearm", empty, PartPose.offset(0.0F, 10.2F, 0.0F));

        // Articulated 2-segment legs (hip y = -14.0F + shin +13.5F + boot sole +24.5F => exact ground y = +24.0F)
        PartDefinition rightLeg = bodyRoot.addOrReplaceChild("right_leg", empty, PartPose.offset(-4.2F, -14.0F, 0.0F));
        rightLeg.addOrReplaceChild("right_shin", empty, PartPose.offset(0.0F, 13.5F, 0.0F));
        PartDefinition leftLeg = bodyRoot.addOrReplaceChild("left_leg", empty, PartPose.offset(4.2F, -14.0F, 0.0F));
        leftLeg.addOrReplaceChild("left_shin", empty, PartPose.offset(0.0F, 13.5F, 0.0F));

        return LayerDefinition.create(mesh, 1024, 1024);
    }

    // =========================================================================
    // SCULPTED CHIBI MESH BUILDERS
    // =========================================================================

    private static Mesh buildHeadShellMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv skinSideUv = BoxUv.uniform(UV_SKIN_SIDE);
        BoxUv hairCrownUv = BoxUv.uniform(UV_HAIR_MOSS);
        BoxUv hairSolidUv = BoxUv.uniform(UV_HAIR_SOLID);

        // 1. Sculpted chibi cranium (top bevel + tall clean anime face + soft underside chin taper)
        // Top cranium bevel
        b.addTaperedBox(
                0, -27.2F, 0.2F, 22.8F, 21.0F,
                0, -23.5F, 0.0F, 27.6F, 24.8F,
                hairCrownUv
        );
        // Main head mid-section (front face omitted — rendered by active dynamic expression mesh!)
        b.addTaperedBox(
                0, -23.5F, 0.0F, 27.6F, 24.8F,
                0, -2.2F, 0.0F, 26.8F, 24.4F,
                new BoxUv(null, UV_HAIR_SOLID, UV_SKIN_SIDE, UV_SKIN_SIDE, null, null)
        );
        // Subtle underside chin bevel (sits cleanly beneath the face with zero mid-face shadow crease)
        b.addTaperedBox(
                0, -2.2F, 0.0F, 26.8F, 24.4F,
                0, -0.2F, 0.8F, 21.0F, 21.2F,
                new BoxUv(UV_SKIN_SIDE, UV_HAIR_SOLID, UV_SKIN_SIDE, UV_SKIN_SIDE, null, UV_SKIN_SIDE)
        );

        // 2. Rounded 2-tier sculpted hair crown dome (smoothly framing top & upper back)
        b.addTaperedBox(
                0, -28.8F, 0.6F, 24.8F, 23.2F,
                0, -22.0F, 0.4F, 29.4F, 26.4F,
                new BoxUv(UV_HAIR_SOLID, UV_HAIR_MOSS, UV_HAIR_MOSS, UV_HAIR_MOSS, UV_HAIR_MOSS, null)
        );
        b.addTaperedBox(
                0, -30.2F, 0.8F, 17.5F, 17.0F,
                0, -28.4F, 0.6F, 24.8F, 23.2F,
                hairCrownUv
        );

        // 3. Organic 3D sculpted moss tufts nestled on crown (Image 2 signature detail)
        BoxUv mossUv = BoxUv.uniform(UV_MOSS_TUFT);
        b.addTaperedBox(-9.5F, -29.8F, -4.5F, 4.4F, 4.2F, -10.0F, -27.2F, -4.5F, 6.4F, 6.0F, mossUv);
        b.addTaperedBox(8.2F, -30.6F, 1.8F, 3.8F, 3.8F, 8.6F, -28.4F, 1.8F, 5.6F, 5.4F, mossUv);
        b.addTaperedBox(-12.2F, -25.4F, 3.8F, 3.2F, 4.0F, -12.6F, -23.0F, 3.8F, 4.4F, 5.4F, mossUv);

        // 4. Feathered alpha-cutout front bangs framing forehead & cheeks (leaving big purple eyes clear!)
        // Left-center bang
        b.addCurvedRibbon(List.of(
                new RibbonNode(4.2F, -27.2F, -12.6F, 2.7F, 0.7F, 0.0F),
                new RibbonNode(4.6F, -22.0F, -13.4F, 2.6F, 0.55F, 0.45F),
                new RibbonNode(5.2F, -16.8F, -13.1F, 2.1F, 0.30F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        // Right-center bang
        b.addCurvedRibbon(List.of(
                new RibbonNode(-5.2F, -27.2F, -12.6F, 2.8F, 0.7F, 0.0F),
                new RibbonNode(-5.8F, -21.8F, -13.4F, 2.6F, 0.55F, 0.45F),
                new RibbonNode(-6.5F, -16.2F, -13.1F, 2.1F, 0.30F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        // Outer-right & outer-left brow bangs
        b.addCurvedRibbon(List.of(
                new RibbonNode(-9.6F, -26.4F, -12.0F, 2.7F, 0.75F, 0.0F),
                new RibbonNode(-10.8F, -19.8F, -12.8F, 2.6F, 0.55F, 0.5F),
                new RibbonNode(-11.4F, -12.6F, -12.3F, 2.0F, 0.25F, 1.0F)
        ), 0.92F, 0, 0.38F, -0.38F, 0, 0.92F, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        b.addCurvedRibbon(List.of(
                new RibbonNode(9.6F, -26.4F, -12.0F, 2.7F, 0.75F, 0.0F),
                new RibbonNode(10.8F, -19.8F, -12.8F, 2.6F, 0.55F, 0.5F),
                new RibbonNode(11.4F, -12.6F, -12.3F, 2.0F, 0.25F, 1.0F)
        ), 0.92F, 0, -0.38F, 0.38F, 0, 0.92F, UV_BANG_DARK, UV_BANG_DARK, UV_HAIR_SOLID);

        // Long temple framing wisps curving down past the cheeks
        b.addCurvedRibbon(List.of(
                new RibbonNode(-12.6F, -24.5F, -9.8F, 2.4F, 0.7F, 0.0F),
                new RibbonNode(-13.8F, -15.0F, -10.8F, 2.3F, 0.5F, 0.55F),
                new RibbonNode(-13.0F, -5.0F, -10.2F, 1.7F, 0.25F, 1.0F)
        ), 0.72F, 0, 0.70F, -0.70F, 0, 0.72F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        b.addCurvedRibbon(List.of(
                new RibbonNode(12.6F, -24.5F, -9.8F, 2.4F, 0.7F, 0.0F),
                new RibbonNode(13.8F, -15.0F, -10.8F, 2.3F, 0.5F, 0.55F),
                new RibbonNode(13.0F, -5.0F, -10.2F, 1.7F, 0.25F, 1.0F)
        ), 0.72F, 0, -0.70F, 0.70F, 0, 0.72F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // 5. Twin diagonal copper hairpins with cute bead tips on her left bangs (Image 2 signature!)
        BoxUv copperUv = BoxUv.uniform(UV_COPPER);
        b.addTaperedBox(6.8F, -20.8F, -13.9F, 6.2F, 1.2F, 7.3F, -19.5F, -13.9F, 6.2F, 1.2F, copperUv);
        b.addBox(9.8F, -21.2F, -14.7F, 1.8F, 1.8F, 1.8F, copperUv);
        b.addTaperedBox(7.2F, -18.2F, -13.9F, 6.2F, 1.2F, 7.7F, -16.9F, -13.9F, 6.2F, 1.2F, copperUv);
        b.addBox(10.2F, -18.6F, -14.7F, 1.8F, 1.8F, 1.8F, copperUv);

        return b.build();
    }

    private static Mesh buildFaceMesh(UvRect faceUv) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Tall, softly tapered anime face plane (aspect ~1.27:1) for luminous round anime eyes & clean chin
        b.addQuadRaw(
                -13.8F, -23.5F, -12.42F, faceUv.u0(), faceUv.v0(),
                -13.4F, -2.2F, -12.22F, faceUv.u0(), faceUv.v1(),
                13.4F, -2.2F, -12.22F, faceUv.u1(), faceUv.v1(),
                13.8F, -23.5F, -12.42F, faceUv.u1(), faceUv.v0()
        );
        return b.build();
    }

    private static Mesh buildAhogeMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Bouncy curved anime ahoge curving upward & slightly right like Image 1 & our concept preview
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.5F, 0.0F, 1.7F, 0.35F, 0.0F),
                new RibbonNode(-1.2F, -3.5F, -0.4F, 1.6F, 0.28F, 0.35F),
                new RibbonNode(0.4F, -7.2F, -0.8F, 1.3F, 0.20F, 0.70F),
                new RibbonNode(3.2F, -8.8F, -1.0F, 0.9F, 0.10F, 1.0F)
        ), 0.15F, 0.2F, 0.96F, -0.96F, 0.15F, 0.15F, UV_AHOGE, UV_AHOGE, null);
        // Crossed perpendicular card so the ahoge reads lush from both front and side angles
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.5F, 0.0F, 1.8F, 0.22F, 0.0F),
                new RibbonNode(-1.2F, -3.5F, -0.4F, 1.7F, 0.18F, 0.35F),
                new RibbonNode(0.4F, -7.2F, -0.8F, 1.4F, 0.14F, 0.70F),
                new RibbonNode(3.2F, -8.8F, -1.0F, 0.9F, 0.08F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_AHOGE, UV_AHOGE, null);
        return b.build();
    }

    private static Mesh buildAmethystBangMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // 3-strand feathered amethyst purple front streak sweeping gracefully between her eyes!
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, 0.0F, 2.6F, 0.75F, 0.0F),
                new RibbonNode(0.8F, 5.2F, -0.8F, 2.5F, 0.55F, 0.48F),
                new RibbonNode(2.0F, 11.4F, -0.5F, 2.0F, 0.25F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND);

        b.addCurvedRibbon(List.of(
                new RibbonNode(-2.0F, 0.4F, 0.2F, 1.8F, 0.55F, 0.0F),
                new RibbonNode(-1.6F, 5.0F, -0.4F, 1.7F, 0.40F, 0.50F),
                new RibbonNode(-0.9F, 9.6F, -0.2F, 1.3F, 0.20F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND);

        b.addCurvedRibbon(List.of(
                new RibbonNode(1.8F, 0.8F, 0.1F, 1.6F, 0.50F, 0.0F),
                new RibbonNode(2.4F, 4.6F, -0.4F, 1.5F, 0.35F, 0.52F),
                new RibbonNode(3.2F, 8.6F, -0.1F, 1.1F, 0.18F, 1.0F)
        ), 1, 0, 0, 0, 0, 1, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND, UV_AMETHYST_STRAND);
        return b.build();
    }

    /** Builds lush outward-flaring curved bob hair locks (front-angled + side + inner orange glow) for one side. */
    private static Mesh buildSideHairMesh(float side) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Plush front-facing cheek-framing flare lock (gives Image 1's iconic wide fluffy silhouette from front view!)
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 0.2F, -1.5F, -9.2F, 3.8F, 0.9F, 0.0F),
                new RibbonNode(side * 2.6F, 10.0F, -9.4F, 4.4F, 0.75F, 0.50F),
                new RibbonNode(side * 5.2F, 22.8F, -8.0F, 4.0F, 0.35F, 1.0F)
        ), 0.82F, 0, -0.57F * side, 0.57F * side, 0, 0.82F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Secondary outer flare wisp (gives cute feathered volume like Image 1's flaring locks!)
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 0.8F, 3.0F, -4.5F, 3.4F, 0.8F, 0.0F),
                new RibbonNode(side * 3.8F, 13.5F, -4.2F, 4.0F, 0.65F, 0.52F),
                new RibbonNode(side * 7.2F, 23.6F, -2.8F, 3.5F, 0.30F, 1.0F)
        ), 0.78F, 0, -0.62F * side, 0.62F * side, 0, 0.78F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Front-side volumetric lock
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 0.2F, 0.0F, -7.2F, 3.6F, 0.9F, 0.0F),
                new RibbonNode(side * 1.4F, 10.5F, -7.6F, 4.0F, 0.75F, 0.52F),
                new RibbonNode(side * 3.4F, 22.8F, -6.8F, 3.6F, 0.35F, 1.0F)
        ), 0.18F * side, 0, 0.98F, -0.98F * side, 0, 0.18F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Mid lush bob volume lock
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 0.6F, -0.5F, -0.5F, 5.2F, 1.1F, 0.0F),
                new RibbonNode(side * 2.4F, 11.5F, -0.5F, 5.6F, 0.85F, 0.54F),
                new RibbonNode(side * 5.2F, 24.4F, -0.2F, 4.8F, 0.35F, 1.0F)
        ), 0, 0, 1, -side, 0, 0, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Rear-side flared lock
        b.addCurvedRibbon(List.of(
                new RibbonNode(side * 0.4F, -0.5F, 6.8F, 4.8F, 1.0F, 0.0F),
                new RibbonNode(side * 1.8F, 11.0F, 7.2F, 5.2F, 0.8F, 0.52F),
                new RibbonNode(side * 4.0F, 23.6F, 7.8F, 4.4F, 0.35F, 1.0F)
        ), -0.20F * side, 0, 0.98F, -0.98F * side, 0, -0.20F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Glowing warm copper-orange inner underside hair layer visible around neck & jaw!
        b.addCurvedRibbon(List.of(
                new RibbonNode(-side * 0.6F, 11.0F, -1.0F, 6.2F, 0.55F, 0.0F),
                new RibbonNode(side * 0.6F, 18.0F, -1.0F, 6.5F, 0.45F, 0.55F),
                new RibbonNode(side * 2.8F, 24.0F, -1.0F, 5.8F, 0.22F, 1.0F)
        ), 0, 0, 1, -side, 0, 0, UV_INNER_ORANGE, UV_INNER_ORANGE, null);

        return b.build();
    }

    private static Mesh buildBackHairMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Center back curved bob curtain
        b.addCurvedRibbon(List.of(
                new RibbonNode(0.0F, 0.0F, 0.4F, 6.8F, 1.1F, 0.0F),
                new RibbonNode(0.0F, 11.5F, 1.6F, 7.4F, 0.85F, 0.52F),
                new RibbonNode(0.0F, 24.2F, 3.8F, 6.8F, 0.35F, 1.0F)
        ), 1, 0, 0, 0, 0, -1, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);

        // Right & left angled back bob curtains
        for (float side : new float[]{-1.0F, 1.0F}) {
            b.addCurvedRibbon(List.of(
                    new RibbonNode(side * 8.4F, 0.0F, -0.4F, 4.8F, 1.0F, 0.0F),
                    new RibbonNode(side * 9.4F, 11.2F, 0.8F, 5.2F, 0.80F, 0.52F),
                    new RibbonNode(side * 11.0F, 23.6F, 2.8F, 4.6F, 0.35F, 1.0F)
            ), 0.94F, 0, -0.34F * side, 0.34F * side, 0, -0.94F, UV_BOB_ORANGE, UV_INNER_ORANGE, UV_HAIR_SOLID);
        }
        return b.build();
    }

    private static Mesh buildTorsoMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv skinUv = BoxUv.uniform(UV_SKIN_SIDE);
        BoxUv shirtUv = BoxUv.uniform(UV_DARK_SHIRT);
        BoxUv strapUv = BoxUv.uniform(UV_STRAP);
        BoxUv leatherUv = BoxUv.uniform(UV_LEATHER);
        BoxUv backpackUv = BoxUv.uniform(UV_BACKPACK);
        BoxUv gemUv = BoxUv.uniform(UV_AMETHYST_GEM);

        // Neck & dark charcoal collar
        b.addTaperedBox(0, -35.2F, 0, 6.0F, 6.0F, 0, -31.2F, 0, 6.6F, 6.6F, skinUv);
        b.addTaperedBox(0, -32.6F, 0, 10.0F, 8.6F, 0, -29.6F, 0, 11.8F, 9.4F, shirtUv);

        // Petite tapered chibi upper torso (cute narrow waist!)
        b.addTaperedBox(0, -30.8F, 0, 17.0F, 10.4F, 0, -20.0F, 0, 14.4F, 9.4F, shirtUv);
        // Hips flare smoothly into A-line skirt
        b.addTaperedBox(0, -20.0F, 0, 14.4F, 9.4F, 0, -13.6F, 0, 16.4F, 10.4F, shirtUv);

        // Faceted glowing 3D amethyst collar pendant (Image 2 focal accent!)
        b.addTaperedBox(0, -32.2F, -5.6F, 1.2F, 1.2F, 0, -29.8F, -6.2F, 4.6F, 2.6F, gemUv);
        b.addTaperedBox(0, -29.8F, -6.2F, 4.6F, 2.6F, 0, -27.2F, -5.6F, 1.2F, 1.2F, gemUv);

        // Mossy green overalls/apron bib + twin shoulder straps
        b.addTaperedBox(
                0, -29.4F, -5.6F, 11.8F, 1.6F,
                0, -17.2F, -5.4F, 13.0F, 1.6F,
                new BoxUv(UV_APRON_BIB, UV_STRAP, UV_STRAP, UV_STRAP, UV_STRAP, UV_STRAP)
        );
        // Shoulder straps
        b.addBox(-7.0F, -31.3F, -6.1F, 2.6F, 4.5F, 12.2F, strapUv);
        b.addBox(4.4F, -31.3F, -6.1F, 2.6F, 4.5F, 12.2F, strapUv);

        // Warm chestnut leather waist belt + hip pouch
        b.addTaperedBox(0, -18.2F, 0, 15.8F, 10.8F, 0, -14.8F, 0, 16.8F, 11.4F, leatherUv);
        b.addTaperedBox(8.6F, -17.6F, -0.2F, 4.2F, 6.2F, 9.4F, -11.4F, -0.2F, 4.6F, 6.6F, leatherUv);

        // 3D draped vine tendrils with alpha-cutout leaves across waist & apron front
        b.addCurvedRibbon(List.of(
                new RibbonNode(-7.2F, -16.8F, -5.8F, 1.6F, 0.25F, 0.0F),
                new RibbonNode(-0.5F, -14.8F, -6.4F, 1.8F, 0.25F, 0.5F),
                new RibbonNode(6.8F, -16.2F, -5.9F, 1.6F, 0.25F, 1.0F)
        ), 0, 1, 0, 0, 0, 1, UV_VINE_LEAF, UV_VINE_LEAF, null);

        b.addCurvedRibbon(List.of(
                new RibbonNode(-4.8F, -13.6F, -6.6F, 1.5F, 0.22F, 0.0F),
                new RibbonNode(1.8F, -10.8F, -7.2F, 1.7F, 0.22F, 0.55F),
                new RibbonNode(6.4F, -12.6F, -6.7F, 1.4F, 0.22F, 1.0F)
        ), 0, 1, 0, 0, 0, 1, UV_VINE_LEAF, UV_VINE_LEAF, null);

        // Mossy explorer backpack (tapered body + leather top flap + bottom roll + side pockets)
        b.addTaperedBox(0, -29.8F, 8.6F, 13.6F, 6.6F, 0, -16.4F, 9.0F, 14.8F, 7.6F, backpackUv);
        b.addTaperedBox(0, -30.6F, 8.6F, 14.4F, 7.4F, 0, -26.4F, 8.8F, 14.8F, 7.8F, leatherUv);
        b.addTaperedBox(0, -19.2F, 13.4F, 12.2F, 3.6F, 0, -15.4F, 13.4F, 12.2F, 3.6F, leatherUv);
        b.addBox(-8.8F, -24.5F, 6.4F, 2.6F, 5.8F, 4.4F, backpackUv);
        b.addBox(6.2F, -24.5F, 6.4F, 2.6F, 5.8F, 4.4F, backpackUv);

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
        // Cute slightly flared dark short sleeve
        b.addTaperedBox(0, -2.0F, 0, 6.4F, 6.4F, 0, 5.8F, 0, 7.2F, 7.2F, BoxUv.uniform(UV_DARK_SHIRT));
        // Tapered articulated iron/stone upper arm
        b.addTaperedBox(0, 1.0F, 0, 5.0F, 5.0F, 0, 10.4F, 0, 4.6F, 4.6F, BoxUv.uniform(UV_IRON_LIMB));
        // Mechanical elbow joint cap
        b.addTaperedBox(0, 8.6F, 0, 5.2F, 5.2F, 0, 11.4F, 0, 5.2F, 5.2F, BoxUv.uniform(UV_JOINT_CAP));
        return b.build();
    }

    private static Mesh buildForearmMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Articulated iron forearm
        b.addTaperedBox(0, 0.0F, 0, 4.4F, 4.4F, 0, 8.6F, 0, 4.2F, 4.2F, BoxUv.uniform(UV_IRON_LIMB));
        // Flared metallic copper wrist bracer (Image 2 signature!)
        b.addTaperedBox(0, 2.2F, 0, 6.0F, 6.0F, 0, 8.0F, 0, 5.3F, 5.3F, BoxUv.uniform(UV_COPPER));
        // Sculpted stone automaton hand
        b.addTaperedBox(0, 7.8F, 0, 4.8F, 4.8F, 0, 12.2F, 0, 4.4F, 4.4F, BoxUv.uniform(UV_STONE_HAND));
        return b.build();
    }

    private static Mesh buildUpperLegMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Articulated iron/stone thigh
        b.addTaperedBox(0, 0.0F, 0, 7.4F, 7.4F, 0, 13.6F, 0, 6.4F, 6.4F, BoxUv.uniform(UV_IRON_LIMB));
        // Beveled mechanical knee shield plate
        b.addTaperedBox(0, 11.0F, -0.4F, 6.8F, 7.2F, 0, 15.2F, -0.4F, 6.4F, 6.8F, BoxUv.uniform(UV_JOINT_CAP));
        return b.build();
    }

    private static Mesh buildShinBootMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        // Articulated iron shin
        b.addTaperedBox(0, 0.0F, 0, 6.0F, 6.0F, 0, 11.4F, 0, 5.6F, 5.6F, BoxUv.uniform(UV_IRON_LIMB));
        // Folded leather explorer boot cuff
        b.addTaperedBox(0, 10.6F, -0.2F, 7.6F, 7.8F, 0, 15.2F, -0.2F, 7.0F, 7.4F, BoxUv.uniform(UV_BOOT_LEATHER));
        // Boot shaft
        b.addTaperedBox(0, 14.8F, -0.6F, 6.8F, 8.0F, 0, 21.8F, -0.8F, 7.2F, 8.6F, BoxUv.uniform(UV_BOOT_LEATHER));
        // Chunky explorer boot sole (bottom at exact y = +24.5F => ground y = +24.0F)
        b.addTaperedBox(0, 21.6F, -1.8F, 7.8F, 11.2F, 0, 24.5F, -1.8F, 8.0F, 11.4F, BoxUv.uniform(UV_BOOT_COPPER_TOE));
        // Polished copper toe cap on front of boot (Image 2 signature!)
        b.addTaperedBox(0, 18.6F, -5.0F, 6.8F, 4.4F, 0, 22.8F, -5.5F, 7.4F, 4.8F, BoxUv.uniform(UV_COPPER));
        return b.build();
    }

    // =========================================================================
    // RENDER TRAVERSAL (USES VANILLA BONE TRANSFORMS + PRECOMPUTED SCULPTED MESHES)
    // =========================================================================

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int light, int overlay, int color) {
        float a = FastColor.ARGB32.alpha(color) / 255.0F;
        float r = FastColor.ARGB32.red(color) / 255.0F;
        float g = FastColor.ARGB32.green(color) / 255.0F;
        float b = FastColor.ARGB32.blue(color) / 255.0F;
        poseStack.pushPose();
        this.bodyRoot.translateAndRotate(poseStack);

        // Head + active dynamic expression + ahoge + amethyst bang + layered bob hair
        poseStack.pushPose();
        this.head.translateAndRotate(poseStack);
        MESH_HEAD_SHELL.render(poseStack, vc, light, overlay, r, g, b, a);
        activeFaceMesh().render(poseStack, vc, light, overlay, r, g, b, a);

        renderChildMesh(poseStack, this.ahoge, MESH_AHOGE, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.amethystBang, MESH_AMETHYST_BANG, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairRight, MESH_HAIR_RIGHT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairLeft, MESH_HAIR_LEFT, vc, light, overlay, r, g, b, a);
        renderChildMesh(poseStack, this.hairBack, MESH_HAIR_BACK, vc, light, overlay, r, g, b, a);
        poseStack.popPose();

        // Torso + flared A-line pleated skirt + mossy apron skirt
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

        // Articulated 2-segment arms
        renderTwoSegmentLimb(poseStack, this.rightArm, MESH_UPPER_ARM, this.rightForearm, MESH_FOREARM, vc, light, overlay, r, g, b, a);
        renderTwoSegmentLimb(poseStack, this.leftArm, MESH_UPPER_ARM, this.leftForearm, MESH_FOREARM, vc, light, overlay, r, g, b, a);

        // Articulated 2-segment legs & copper-toed boots
        renderTwoSegmentLimb(poseStack, this.rightLeg, MESH_UPPER_LEG, this.rightShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);
        renderTwoSegmentLimb(poseStack, this.leftLeg, MESH_UPPER_LEG, this.leftShin, MESH_SHIN_BOOT, vc, light, overlay, r, g, b, a);

        poseStack.popPose();
    }

    private Mesh activeFaceMesh() {
        return switch (this.currentExpression) {
            case HAPPY -> MESH_FACE_HAPPY;
            case BLINK -> MESH_FACE_BLINK;
            case SLEEPY -> MESH_FACE_SLEEPY;
            case CONFUSED -> MESH_FACE_CONFUSED;
            case DEFAULT -> MESH_FACE_DEFAULT;
        };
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

    // =========================================================================
    // PROCEDURAL ANIMATIONS, DYNAMIC EXPRESSIONS & EXPRESSIVE HANDS-ON-HIPS IDLE
    // =========================================================================

    @Override
    public void setupAnim(EarthlingEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        EarthlingAnimState anim = entity.getAnimState();

        float grappleW = anim.getGrappleWeight(partialTick);
        float coilW = anim.getSpringCoilWeight(partialTick);
        float airW = anim.getAirborneWeight(partialTick);
        float landW = anim.getLandingSquash(partialTick);
        float blinkW = anim.getBlinkProgress(partialTick);
        float hairSwayX = anim.getHairSwayX(partialTick);
        float hairSwayZ = anim.getHairSwayZ(partialTick);
        float ahogeBounce = anim.getAhogeBounce(partialTick);
        float skirtFlare = anim.getSkirtFlare(partialTick);
        float eatW = anim.getEatWeight(partialTick);
        float eatPhase = anim.getEatPhase(partialTick);
        float confusedW = anim.getConfusedWeight(partialTick);
        float happyW = anim.getHappyWeight(partialTick);
        float happyPhase = anim.getHappyPhase(partialTick);
        float restW = anim.getRestingWeight(partialTick);
        float carryW = anim.getCarryWeight(partialTick);
        float tendW = anim.getTendWeight(partialTick);
        float castW = anim.getCastWeight(partialTick);
        float castPhase = anim.getCastPhase(partialTick);
        float moveLean = anim.getMoveLean(partialTick);
        float idlePoseW = anim.getIdlePoseWeight(partialTick);
        float hurtW = anim.getHurtRecoilWeight(partialTick);
        float guardW = anim.getGuardAlertWeight(partialTick);
        float scaredW = anim.getScaredWeight(partialTick);
        float bowAimW = anim.getBowAimWeight(partialTick);
        float bowDraw = anim.getBowDrawProgress(partialTick);
        float bowRecoil = anim.getBowReleaseRecoil(partialTick);
        float greetW = anim.getGreetingWeight(partialTick);
        float greetPhase = anim.getGreetingPhase(partialTick);
        float fishTugW = anim.getFishingTugWeight(partialTick);

        // Reset root, torso & articulated child joints
        this.bodyRoot.xRot = moveLean * 0.11F;
        this.bodyRoot.yRot = 0.0F;
        this.bodyRoot.zRot = 0.0F;
        this.bodyRoot.y = 0.0F;

        this.torso.xRot = 0.0F;
        this.torso.yRot = 0.0F;
        this.torso.zRot = 0.0F;

        this.rightForearm.yRot = 0.0F;
        this.rightForearm.zRot = 0.0F;
        this.leftForearm.yRot = 0.0F;
        this.leftForearm.zRot = 0.0F;

        // Subtle anime breathing, playful idle weight-shift & curiosity head tilt
        float idleBob = Mth.sin(ageInTicks * 0.085F) * 0.45F;
        this.head.y = -34.0F + idleBob * 0.35F;
        this.head.yRot = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.xRot = headPitch * ((float) Math.PI / 180.0F);
        float idleTilt = (limbSwingAmount < 0.08F && grappleW < 0.05F)
                ? Mth.clamp(netHeadYaw * 0.0024F, -0.10F, 0.10F) : 0.0F;
        this.head.zRot = Mth.sin(ageInTicks * 0.048F) * 0.032F + idleTilt;
        if (idlePoseW > 0.01F) {
            this.bodyRoot.zRot = Mth.sin(ageInTicks * 0.042F) * 0.028F * idlePoseW;
        }

        // Articulated walk cycle with crisp chibi knee & elbow flexion
        float walkAmp = limbSwingAmount * (1.0F - grappleW);
        float rLegSwing = Mth.cos(limbSwing * 0.6662F) * 0.88F * walkAmp;
        float lLegSwing = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.88F * walkAmp;
        this.rightLeg.xRot = rLegSwing;
        this.leftLeg.xRot = lLegSwing;
        this.rightLeg.zRot = 0.035F + 0.04F * airW;
        this.leftLeg.zRot = -0.035F - 0.04F * airW;

        this.rightShin.xRot = Math.max(0.0F, -rLegSwing * 0.62F);
        this.leftShin.xRot = Math.max(0.0F, -lLegSwing * 0.62F);

        this.rightArm.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.68F * walkAmp;
        this.leftArm.xRot = Mth.cos(limbSwing * 0.6662F) * 0.68F * walkAmp;
        this.rightArm.yRot = 0.0F;
        this.leftArm.yRot = 0.0F;

        float armBreath = Mth.sin(ageInTicks * 0.085F) * 0.035F;
        this.rightArm.zRot = 0.14F + armBreath;
        this.leftArm.zRot = -0.14F - armBreath;

        this.rightForearm.xRot = -0.20F - Math.max(0.0F, -this.rightArm.xRot * 0.35F);
        this.leftForearm.xRot = -0.20F - Math.max(0.0F, -this.leftArm.xRot * 0.35F);

        // Expressive Image 1-inspired Hands-on-Hips Idle Stance!
        boolean hasMainTool = !entity.getMainHandItem().isEmpty();
        if (idlePoseW > 0.01F && this.attackTime <= 0.0F) {
            // Left hand rests playfully on her hip (clear outward elbow flare & wrist tucked at belt)
            this.leftArm.xRot = Mth.lerp(idlePoseW, this.leftArm.xRot, -0.16F);
            this.leftArm.yRot = Mth.lerp(idlePoseW, this.leftArm.yRot, -0.18F);
            this.leftArm.zRot = Mth.lerp(idlePoseW, this.leftArm.zRot, -0.72F - armBreath * 0.5F);
            this.leftForearm.xRot = Mth.lerp(idlePoseW, this.leftForearm.xRot, -0.36F);
            this.leftForearm.zRot = Mth.lerp(idlePoseW, 0.0F, 1.35F);

            if (!hasMainTool) {
                // Both hands on hips when empty-handed (matches Image 1!)
                this.rightArm.xRot = Mth.lerp(idlePoseW, this.rightArm.xRot, -0.16F);
                this.rightArm.yRot = Mth.lerp(idlePoseW, this.rightArm.yRot, 0.18F);
                this.rightArm.zRot = Mth.lerp(idlePoseW, this.rightArm.zRot, 0.72F + armBreath * 0.5F);
                this.rightForearm.xRot = Mth.lerp(idlePoseW, this.rightForearm.xRot, -0.36F);
                this.rightForearm.zRot = Mth.lerp(idlePoseW, 0.0F, -1.35F);
            }
        }

        // Weapon/tool-specific ready stance when holding an item
        ItemGripStyle gripStyle = ChibiItemInHandLayer.classifyGripStyle(entity.getMainHandItem());
        ToolSwingStyle swingStyle = anim.getActiveSwingStyle(entity);
        if (hasMainTool && this.attackTime <= 0.0F && bowAimW < 0.15F) {
            switch (gripStyle) {
                case SWORD -> {
                    this.rightArm.xRot -= 0.42F;
                    this.rightArm.yRot = -0.14F;
                    this.rightArm.zRot = Math.max(this.rightArm.zRot, 0.24F);
                    this.rightForearm.xRot = -0.58F;
                }
                case STAFF -> {
                    this.rightArm.xRot -= 0.56F;
                    this.rightArm.zRot = Math.max(this.rightArm.zRot, 0.18F);
                    this.rightForearm.xRot = -0.44F;
                }
                case HANDHELD_TOOL -> {
                    this.rightArm.xRot -= 0.34F;
                    this.rightArm.zRot = Math.max(this.rightArm.zRot, 0.22F);
                    this.rightForearm.xRot = -0.54F;
                }
                default -> {
                    this.rightArm.xRot -= 0.26F;
                    this.rightArm.zRot = Math.max(this.rightArm.zRot, 0.20F);
                    this.rightForearm.xRot = -0.50F;
                }
            }
        }

        // Guard alert combat stance (lowered knees, weapon held ready)
        if (guardW > 0.01F && bowAimW < 0.5F && this.attackTime <= 0.0F) {
            this.bodyRoot.y += guardW * 1.4F;
            this.bodyRoot.xRot += guardW * 0.08F;
            this.rightLeg.xRot = Mth.lerp(guardW * 0.45F, this.rightLeg.xRot, -0.18F);
            this.rightShin.xRot = Mth.lerp(guardW * 0.45F, this.rightShin.xRot, 0.30F);
            this.leftLeg.xRot = Mth.lerp(guardW * 0.45F, this.leftLeg.xRot, 0.16F);
            this.leftShin.xRot = Mth.lerp(guardW * 0.45F, this.leftShin.xRot, 0.24F);
            if (hasMainTool) {
                this.rightArm.xRot = Mth.lerp(guardW, this.rightArm.xRot, -0.82F);
                this.rightArm.yRot = Mth.lerp(guardW, this.rightArm.yRot, -0.18F);
                this.rightForearm.xRot = Mth.lerp(guardW, this.rightForearm.xRot, -0.68F);
            }
            this.leftArm.xRot = Mth.lerp(guardW * 0.7F, this.leftArm.xRot, -0.52F);
            this.leftArm.zRot = Mth.lerp(guardW * 0.7F, this.leftArm.zRot, -0.26F);
            this.leftForearm.xRot = Mth.lerp(guardW * 0.7F, this.leftForearm.xRot, -0.56F);
        }

        // Two-handed Bow Aim + draw tension + release recoil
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

        // 3-phase weapon/tool-specific swing animation (wind-up, snap strike, follow-through)
        if (this.attackTime > 0.0F && bowAimW < 0.35F) {
            SwingPose swing = ChibiAnimCurves.evaluateSwing(
                    swingStyle, this.attackTime, headPitch * ((float) Math.PI / 180.0F));
            this.rightArm.xRot = -0.24F + swing.armXRot();
            this.rightArm.yRot = swing.armYRot();
            this.rightArm.zRot = 0.16F + swing.armZRot();
            this.rightForearm.xRot = -0.22F + swing.forearmXRot();
            this.rightForearm.zRot = swing.forearmZRot();
            this.bodyRoot.yRot += swing.torsoYRot();
            this.bodyRoot.xRot += swing.torsoXRot();
            this.bodyRoot.y += swing.bodyDropY();
            // Counter-rotate head slightly so eyes stay locked on the target block/enemy
            this.head.yRot -= swing.torsoYRot() * 0.72F;
            skirtFlare += Math.abs(swing.torsoYRot()) * 0.32F;
        }

        // Cozy Resting pose near campfire
        if (restW > 0.01F) {
            float sway = Mth.sin(ageInTicks * 0.06F);
            this.bodyRoot.y += restW * 4.4F;
            this.bodyRoot.xRot += restW * 0.03F;
            this.rightLeg.xRot = Mth.lerp(restW, this.rightLeg.xRot, -0.46F);
            this.leftLeg.xRot = Mth.lerp(restW, this.leftLeg.xRot, -0.46F);
            this.rightShin.xRot = Mth.lerp(restW, this.rightShin.xRot, 0.86F);
            this.leftShin.xRot = Mth.lerp(restW, this.leftShin.xRot, 0.86F);
            this.leftArm.xRot = Mth.lerp(restW, this.leftArm.xRot, -0.68F + sway * 0.05F);
            this.leftArm.yRot = Mth.lerp(restW, this.leftArm.yRot, 0.28F);
            this.leftArm.zRot = Mth.lerp(restW, this.leftArm.zRot, -0.14F);
            this.leftForearm.xRot = Mth.lerp(restW, this.leftForearm.xRot, -0.64F);
            this.leftForearm.zRot = Mth.lerp(restW, this.leftForearm.zRot, 0.0F);
            if (this.attackTime <= 0.0F) {
                this.rightArm.xRot = Mth.lerp(restW, this.rightArm.xRot, -0.68F - sway * 0.05F);
                this.rightArm.yRot = Mth.lerp(restW, this.rightArm.yRot, -0.28F);
                this.rightArm.zRot = Mth.lerp(restW, this.rightArm.zRot, 0.14F);
                this.rightForearm.xRot = Mth.lerp(restW, this.rightForearm.xRot, -0.64F);
                this.rightForearm.zRot = Mth.lerp(restW, this.rightForearm.zRot, 0.0F);
            }
            this.head.xRot = Mth.lerp(restW * 0.55F, this.head.xRot, 0.06F + sway * 0.03F);
        }

        // Sim Chore Tending pose
        if (tendW > 0.01F) {
            this.bodyRoot.xRot += tendW * 0.10F;
            this.leftArm.xRot = Mth.lerp(tendW, this.leftArm.xRot, this.leftArm.xRot - 0.24F);
            this.leftForearm.xRot = Mth.lerp(tendW, this.leftForearm.xRot, -0.55F);
        }

        // Steady Fisherman rod-holding pose with playful bobber-tug bounce
        if (entity.isFishingBobberActive() && this.attackTime <= 0.0F && restW < 0.2F && eatW < 0.2F) {
            float rodSway = Mth.sin(ageInTicks * 0.08F) * 0.035F;
            float tugBounce = fishTugW * Mth.sin(ageInTicks * 0.9F) * 0.14F;
            this.rightArm.xRot = -1.16F + rodSway - tugBounce;
            this.rightArm.yRot = -0.06F;
            this.rightArm.zRot = 0.05F;
            this.rightForearm.xRot = -0.20F - Math.abs(tugBounce) * 0.35F;
            this.rightForearm.zRot = 0.0F;
            this.bodyRoot.xRot -= fishTugW * 0.05F;
        }

        // Carrying Mob Capture Orb with both hands
        if (carryW > 0.01F) {
            this.leftArm.xRot = Mth.lerp(carryW, this.leftArm.xRot, -0.76F);
            this.leftArm.yRot = Mth.lerp(carryW, this.leftArm.yRot, 0.36F);
            this.leftArm.zRot = Mth.lerp(carryW, this.leftArm.zRot, -0.06F);
            this.leftForearm.xRot = Mth.lerp(carryW, this.leftForearm.xRot, -0.84F);
            this.leftForearm.zRot = Mth.lerp(carryW, this.leftForearm.zRot, 0.0F);
            if (this.attackTime <= 0.0F) {
                this.rightArm.xRot = Mth.lerp(carryW, this.rightArm.xRot, -0.72F);
                this.rightArm.yRot = Mth.lerp(carryW, this.rightArm.yRot, -0.36F);
                this.rightArm.zRot = Mth.lerp(carryW, this.rightArm.zRot, 0.06F);
                this.rightForearm.xRot = Mth.lerp(carryW, this.rightForearm.xRot, -0.84F);
                this.rightForearm.zRot = Mth.lerp(carryW, this.rightForearm.zRot, 0.0F);
            }
        }

        // Happy / Cheerful Wave + Hop reaction
        if (happyW > 0.01F) {
            float wave = Mth.sin(happyPhase * 22.0F);
            float hop = Math.abs(Mth.sin(happyPhase * 10.0F));
            this.bodyRoot.y -= happyW * hop * 3.0F;
            this.head.zRot += happyW * Mth.sin(happyPhase * 11.0F) * 0.12F;
            this.head.xRot -= happyW * 0.06F;
            this.leftArm.xRot = Mth.lerp(happyW, this.leftArm.xRot, -0.30F);
            this.leftArm.yRot = Mth.lerp(happyW, this.leftArm.yRot, 0.08F);
            this.leftArm.zRot = Mth.lerp(happyW, this.leftArm.zRot, -2.42F + wave * 0.22F);
            this.leftForearm.xRot = Mth.lerp(happyW, this.leftForearm.xRot, -0.22F);
            this.leftForearm.zRot = Mth.lerp(happyW, this.leftForearm.zRot, -0.25F + wave * 0.34F);
            if (this.attackTime <= 0.0F) {
                this.rightArm.zRot = Mth.lerp(happyW, this.rightArm.zRot, 0.34F);
            }
            skirtFlare += happyW * 0.16F;
        }

        // Mystic Staff Casting Pose (staff arm raised high with shimmering pulse)
        if (castW > 0.01F) {
            float pulse = Mth.sin(castPhase * 16.0F);
            this.bodyRoot.y -= castW * (1.2F + Math.abs(pulse) * 0.8F);
            this.head.xRot -= castW * 0.10F;
            this.rightArm.xRot = Mth.lerp(castW, this.rightArm.xRot, -2.05F + pulse * 0.14F);
            this.rightArm.yRot = Mth.lerp(castW, this.rightArm.yRot, -0.18F);
            this.rightArm.zRot = Mth.lerp(castW, this.rightArm.zRot, 0.24F);
            this.rightForearm.xRot = Mth.lerp(castW, this.rightForearm.xRot, -0.35F);
            this.leftArm.xRot = Mth.lerp(castW, this.leftArm.xRot, -0.92F - pulse * 0.10F);
            this.leftArm.zRot = Mth.lerp(castW, this.leftArm.zRot, -0.45F);
            this.leftForearm.xRot = Mth.lerp(castW, this.leftForearm.xRot, -0.60F);
            skirtFlare += castW * 0.20F;
        }

        // Confused pose (head tilt & temple scratch)
        if (confusedW > 0.01F) {
            float glance = Mth.sin(ageInTicks * 0.11F);
            float scratch = Mth.sin(ageInTicks * 0.28F) * 0.10F;
            this.head.zRot += confusedW * 0.26F;
            this.head.yRot += confusedW * glance * 0.24F;
            this.head.xRot -= confusedW * 0.06F;
            this.leftArm.xRot = Mth.lerp(confusedW, this.leftArm.xRot, -1.02F);
            this.leftArm.yRot = Mth.lerp(confusedW, this.leftArm.yRot, -0.14F);
            this.leftArm.zRot = Mth.lerp(confusedW, this.leftArm.zRot, -0.62F);
            this.leftForearm.xRot = Mth.lerp(confusedW, this.leftForearm.xRot, -1.48F + scratch);
            this.leftForearm.zRot = Mth.lerp(confusedW, this.leftForearm.zRot, 0.0F);
            if (this.attackTime <= 0.0F) {
                this.rightArm.zRot = Mth.lerp(confusedW, this.rightArm.zRot, 0.28F);
            }
        }

        // Eat pose
        if (eatW > 0.01F) {
            float chew = Mth.sin(eatPhase * 24.0F);
            this.head.xRot += eatW * (0.12F + chew * 0.09F);
            this.head.zRot += eatW * Mth.sin(eatPhase * 12.0F) * 0.05F;
            this.leftArm.xRot = Mth.lerp(eatW, this.leftArm.xRot, -0.84F + chew * 0.12F);
            this.leftArm.yRot = Mth.lerp(eatW, this.leftArm.yRot, 0.44F);
            this.leftArm.zRot = Mth.lerp(eatW, this.leftArm.zRot, -0.10F);
            this.leftForearm.xRot = Mth.lerp(eatW, this.leftForearm.xRot, -1.04F + chew * 0.16F);
            this.leftForearm.zRot = Mth.lerp(eatW, this.leftForearm.zRot, 0.0F);
        }

        // Reference Image 2: Mossy Vine Grapple Pose (left arm raised gripping vine, knees playfully tucked!)
        if (grappleW > 0.01F) {
            float sway = Mth.sin(ageInTicks * 0.14F) * 0.07F;
            this.leftArm.xRot = Mth.lerp(grappleW, this.leftArm.xRot, -2.85F + sway);
            this.leftArm.zRot = Mth.lerp(grappleW, this.leftArm.zRot, -0.20F);
            this.leftForearm.xRot = Mth.lerp(grappleW, this.leftForearm.xRot, -0.18F);
            this.leftForearm.zRot = Mth.lerp(grappleW, this.leftForearm.zRot, 0.0F);

            if (this.attackTime <= 0.0F) {
                this.rightArm.xRot = Mth.lerp(grappleW, this.rightArm.xRot, -0.58F + sway * 0.5F);
                this.rightArm.zRot = Mth.lerp(grappleW, this.rightArm.zRot, 0.38F);
                this.rightForearm.xRot = Mth.lerp(grappleW, this.rightForearm.xRot, -0.66F);
                this.rightForearm.zRot = Mth.lerp(grappleW, this.rightForearm.zRot, 0.0F);
            }

            this.rightLeg.xRot = Mth.lerp(grappleW, this.rightLeg.xRot, -0.22F + sway);
            this.rightShin.xRot = Mth.lerp(grappleW, this.rightShin.xRot, 0.85F);
            this.leftLeg.xRot = Mth.lerp(grappleW, this.leftLeg.xRot, 0.18F - sway);
            this.leftShin.xRot = Mth.lerp(grappleW, this.leftShin.xRot, 1.05F);
            this.bodyRoot.zRot = Mth.lerp(grappleW, 0.0F, sway * 0.7F);
            this.bodyRoot.xRot = Mth.lerp(grappleW, 0.0F, 0.06F);
        }

        // Copper-Spring Coil anticipation & Landing Cushion knee bend
        float crouch = Math.max(coilW, landW * 0.75F);
        if (crouch > 0.01F) {
            this.bodyRoot.y += crouch * 5.2F;
            this.bodyRoot.xRot += crouch * 0.14F;
            this.rightLeg.xRot = Mth.lerp(crouch, this.rightLeg.xRot, -0.55F);
            this.leftLeg.xRot = Mth.lerp(crouch, this.leftLeg.xRot, -0.55F);
            this.rightShin.xRot = Mth.lerp(crouch, this.rightShin.xRot, 0.95F);
            this.leftShin.xRot = Mth.lerp(crouch, this.leftShin.xRot, 0.95F);
            if (this.attackTime <= 0.0F) {
                this.rightArm.xRot = Mth.lerp(crouch, this.rightArm.xRot, 0.36F);
                this.leftArm.xRot = Mth.lerp(crouch, this.leftArm.xRot, 0.36F);
                this.rightForearm.zRot = Mth.lerp(crouch, this.rightForearm.zRot, 0.0F);
                this.leftForearm.zRot = Mth.lerp(crouch, this.leftForearm.zRot, 0.0F);
            }
        }

        // Airborne Copper-Spring Bounce stretch
        if (entity.getLiftMode() == GolemLiftMode.SPRING_BOUNCE && airW > 0.05F) {
            this.rightLeg.xRot = Mth.lerp(airW, this.rightLeg.xRot, -0.18F);
            this.rightShin.xRot = Mth.lerp(airW, this.rightShin.xRot, 0.45F);
            this.leftLeg.xRot = Mth.lerp(airW, this.leftLeg.xRot, 0.25F);
            this.leftShin.xRot = Mth.lerp(airW, this.leftShin.xRot, 0.55F);
            if (this.attackTime <= 0.0F) {
                this.leftArm.zRot = Mth.lerp(airW, this.leftArm.zRot, -0.45F);
                this.rightArm.zRot = Mth.lerp(airW, this.rightArm.zRot, 0.45F);
            }
        }

        // Diagonal Mine Rope fast-zip pose: both arms raised overhead gripping the pulley
        if (entity.getLiftMode() == GolemLiftMode.ROPE_ZIP) {
            this.rightArm.xRot = -2.65F;
            this.leftArm.xRot = -2.65F;
            this.rightArm.zRot = -0.18F;
            this.leftArm.zRot = 0.18F;
            this.rightLeg.xRot = 0.25F;
            this.leftLeg.xRot = -0.15F;
        }

        // Hair, Amethyst Bang & Bouncy Ahoge physical inertia + gentle breeze
        float hairIdle = Mth.sin(ageInTicks * 0.075F) * 0.03F;
        this.hairRight.zRot = Math.max(0.0F, hairSwayX * 0.30F) + hairIdle;
        this.hairLeft.zRot = -Math.max(0.0F, hairSwayX * 0.30F) - hairIdle;
        this.hairBack.xRot = Math.max(-0.12F, hairSwayX * 0.48F) + hairIdle;
        this.amethystBang.xRot = -0.08F + hairSwayZ * 0.22F + hairIdle * 0.4F;
        this.ahoge.zRot = Mth.sin(ageInTicks * 0.14F) * 0.10F + hairSwayZ * 0.35F;
        this.ahoge.xRot = -0.06F + ahogeBounce * 0.42F + happyW * Mth.sin(happyPhase * 20.0F) * 0.22F;

        // Flared A-line pleated skirt & mossy apron panels respond dynamically
        float frontFlare = skirtFlare * 0.52F + Math.max(0.0F, Math.max(-rLegSwing, -lLegSwing)) * 0.26F + restW * 0.26F;
        float backFlare = skirtFlare * 0.60F + Math.max(0.0F, Math.max(rLegSwing, lLegSwing)) * 0.26F + restW * 0.10F;
        this.skirtFrontL.xRot = -0.22F - frontFlare;
        this.skirtFrontR.xRot = -0.22F - frontFlare;
        this.apronSkirtC.xRot = -0.25F - frontFlare * 1.05F;
        this.apronSkirtL.xRot = -0.24F - frontFlare;
        this.apronSkirtR.xRot = -0.24F - frontFlare;
        this.skirtBackC.xRot = 0.26F + backFlare;
        this.skirtBackL.xRot = 0.24F + backFlare;
        this.skirtBackR.xRot = 0.24F + backFlare;
        this.skirtSideL.zRot = -0.26F - skirtFlare * 0.50F - restW * 0.12F;
        this.skirtSideR.zRot = 0.26F + skirtFlare * 0.50F + restW * 0.12F;

        // Subtle idle player-greeting tilt & wrist wave
        if (greetW > 0.01F && happyW < 0.1F && this.attackTime <= 0.0F && !hasMainTool) {
            GreetingWavePose greet = ChibiAnimCurves.evaluateGreetingWave(greetPhase);
            this.head.zRot += greetW * greet.headZRot();
            this.head.xRot += greetW * greet.headXRot();
            this.leftArm.xRot = Mth.lerp(greetW, this.leftArm.xRot, -0.34F);
            this.leftArm.zRot = Mth.lerp(greetW, this.leftArm.zRot, greet.armZRot());
            this.leftForearm.xRot = Mth.lerp(greetW, this.leftForearm.xRot, -0.24F);
            this.leftForearm.zRot = Mth.lerp(greetW, this.leftForearm.zRot, greet.forearmZRot());
        }

        // Scared crouch & gentle shiver in darkness
        if (scaredW > 0.01F && grappleW < 0.1F) {
            float shiver = Mth.sin(ageInTicks * 1.15F) * 0.045F * scaredW;
            this.bodyRoot.y += scaredW * 2.2F;
            this.bodyRoot.xRot += scaredW * 0.14F;
            this.bodyRoot.zRot += shiver;
            this.head.xRot += scaredW * 0.18F;
            this.leftArm.xRot = Mth.lerp(scaredW, this.leftArm.xRot, -1.05F);
            this.leftArm.zRot = Mth.lerp(scaredW, this.leftArm.zRot, 0.28F);
            this.leftForearm.xRot = Mth.lerp(scaredW, this.leftForearm.xRot, -0.95F);
            if (!hasMainTool && this.attackTime <= 0.0F) {
                this.rightArm.xRot = Mth.lerp(scaredW, this.rightArm.xRot, -1.05F);
                this.rightArm.zRot = Mth.lerp(scaredW, this.rightArm.zRot, -0.28F);
                this.rightForearm.xRot = Mth.lerp(scaredW, this.rightForearm.xRot, -0.95F);
            }
        }

        // Snappy hurt/flinch recoil on damage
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

        // Resolve Dynamic Facial Expression (priority: exhausted/sleepy > happy > confused > blink > default)
        boolean exhausted = entity.getWorkState() == EarthlingWorkState.PAUSED_LOW_MOOD;
        if (exhausted) {
            this.head.xRot += 0.28F;
            this.rightArm.xRot = -0.16F;
            this.leftArm.xRot = -0.16F;
            this.currentExpression = Expression.SLEEPY;
        } else if (happyW > 0.30F || eatW > 0.35F || castW > 0.30F || greetW > 0.40F) {
            this.currentExpression = Expression.HAPPY;
        } else if (confusedW > 0.30F || scaredW > 0.45F) {
            this.currentExpression = Expression.CONFUSED;
        } else if (restW > 0.45F) {
            this.currentExpression = blinkW > 0.55F ? Expression.BLINK : Expression.SLEEPY;
        } else if (blinkW > 0.45F) {
            this.currentExpression = Expression.BLINK;
        } else {
            this.currentExpression = Expression.DEFAULT;
        }
    }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack poseStack) {
        this.bodyRoot.translateAndRotate(poseStack);
        ModelPart upper = (arm == HumanoidArm.LEFT) ? this.leftArm : this.rightArm;
        ModelPart lower = (arm == HumanoidArm.LEFT) ? this.leftForearm : this.rightForearm;
        upper.translateAndRotate(poseStack);
        lower.translateAndRotate(poseStack);
        // Exact center of the sculpted stone fist (y = 10.0 / 16.0), unscaled so ChibiItemInHandLayer
        // applies item scale strictly around the fist grip without shifting the weapon outward.
        poseStack.translate(
                ChibiHandGripMath.FIST_CENTER_X,
                ChibiHandGripMath.FIST_CENTER_Y,
                ChibiHandGripMath.FIST_CENTER_Z
        );
    }

    /**
     * Computes an animated hand-attached point (in entity-local block coordinates) matching the
     * current pose of {@code bodyRoot -> arm -> forearm}.
     */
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
