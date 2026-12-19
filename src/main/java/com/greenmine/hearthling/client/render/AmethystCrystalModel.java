package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/**
 * Faceted 3D cluster of erupting Amethyst Rift Crystals with a main tall spire
 * and four surrounding angled secondary shards.
 */
public final class AmethystCrystalModel extends EntityModel<AmethystCrystalEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "amethyst_crystal"), "main");

    private static final UvRect UV_CRYSTAL = new UvRect(2.0F, 2.0F, 254.0F, 254.0F);
    private static final Mesh MESH_CENTER = buildSpikeMesh(11.0F, 48.0F);
    private static final Mesh MESH_SIDE_A = buildSpikeMesh(7.5F, 32.0F);
    private static final Mesh MESH_SIDE_B = buildSpikeMesh(6.5F, 26.0F);

    private final ModelPart root;
    private final ModelPart centerSpire;
    private final ModelPart spireN;
    private final ModelPart spireS;
    private final ModelPart spireE;
    private final ModelPart spireW;

    public AmethystCrystalModel(ModelPart root) {
        this.root = root;
        this.centerSpire = root.getChild("center_spire");
        this.spireN = root.getChild("spire_n");
        this.spireS = root.getChild("spire_s");
        this.spireE = root.getChild("spire_e");
        this.spireW = root.getChild("spire_w");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        CubeListBuilder empty = CubeListBuilder.create();

        // Ground is at y = +24.0F in LivingEntityRenderer space
        root.addOrReplaceChild("center_spire", empty, PartPose.offset(0.0F, 24.0F, 0.0F));
        root.addOrReplaceChild("spire_n", empty, PartPose.offsetAndRotation(0.0F, 24.0F, -4.5F, -0.34F, 0.15F, 0.08F));
        root.addOrReplaceChild("spire_s", empty, PartPose.offsetAndRotation(0.5F, 24.0F, 4.5F, 0.32F, -0.20F, -0.06F));
        root.addOrReplaceChild("spire_e", empty, PartPose.offsetAndRotation(4.5F, 24.0F, 0.0F, 0.08F, 0.0F, 0.36F));
        root.addOrReplaceChild("spire_w", empty, PartPose.offsetAndRotation(-4.5F, 24.0F, -0.5F, -0.08F, 0.0F, -0.38F));

        return LayerDefinition.create(mesh, 256, 256);
    }

    private static Mesh buildSpikeMesh(float baseW, float height) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(256.0F, 256.0F);
        BoxUv uv = BoxUv.uniform(UV_CRYSTAL);
        float midY = -height * 0.65F;
        // Hexagonal-feel faceted prism tapering to razor crystal tip
        b.addTaperedBox(0, midY, 0, baseW * 0.92F, baseW * 0.92F, 0, 0.0F, 0, baseW, baseW, uv);
        b.addTaperedBox(0, -height, 0, 1.2F, 1.2F, 0, midY, 0, baseW * 0.92F, baseW * 0.92F, uv);
        return b.build();
    }

    @Override
    public void setupAnim(AmethystCrystalEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        int rem = entity.getRemainingTicks();
        int total = entity.getTotalTicks();
        float progress = 1.0F - (rem / (float) Math.max(1, total));
        float tremor = (progress > 0.60F) ? Mth.sin(ageInTicks * 1.35F) * 0.045F * progress : 0.0F;

        this.centerSpire.zRot = tremor;
        this.spireN.xRot = -0.34F - tremor;
        this.spireS.xRot = 0.32F + tremor;
        this.spireE.zRot = 0.36F + tremor;
        this.spireW.zRot = -0.38F - tremor;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int light, int overlay, int color) {
        float a = FastColor.ARGB32.alpha(color) / 255.0F;
        float r = FastColor.ARGB32.red(color) / 255.0F;
        float g = FastColor.ARGB32.green(color) / 255.0F;
        float b = FastColor.ARGB32.blue(color) / 255.0F;

        renderPart(poseStack, centerSpire, MESH_CENTER, vc, light, overlay, r, g, b, a);
        renderPart(poseStack, spireN, MESH_SIDE_A, vc, light, overlay, r, g, b, a);
        renderPart(poseStack, spireS, MESH_SIDE_B, vc, light, overlay, r, g, b, a);
        renderPart(poseStack, spireE, MESH_SIDE_A, vc, light, overlay, r, g, b, a);
        renderPart(poseStack, spireW, MESH_SIDE_B, vc, light, overlay, r, g, b, a);
    }

    private static void renderPart(PoseStack ps, ModelPart part, Mesh mesh, VertexConsumer vc,
                                   int light, int overlay, float r, float g, float b, float a) {
        ps.pushPose();
        part.translateAndRotate(ps);
        mesh.render(ps, vc, light, overlay, r, g, b, a);
        ps.popPose();
    }
}
