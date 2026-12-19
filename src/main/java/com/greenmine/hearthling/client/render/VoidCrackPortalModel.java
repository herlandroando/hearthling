package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * Sculpted 3D Void Crack Portal sub-meshes matching The Void Weaver's obsidian/verdigris/amethyst palette:
 * - Floating beveled obsidian monolith shards framing the parallax cosmic rift tear
 * - Sculpted Void Seal Anchor crystal (octagonal amethyst core wrapped in crossed bronze/verdigris bands)
 * - Rotating beveled seal containment ring around each intact anchor
 *
 * The cosmic dimensional tear itself is rendered via the shared {@code void_rift_parallax} GLSL shader
 * inside {@link VoidCrackPortalRenderer}.
 */
public final class VoidCrackPortalModel extends EntityModel<VoidCrackPortalEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_crack_portal"), "main");

    private static final float TEX = 512.0F;
    private static final UvRect UV_OBSIDIAN_VEIN = new UvRect(2, 2, 254, 254);
    private static final UvRect UV_SEAL_FRAME = new UvRect(258, 2, 510, 254);
    private static final UvRect UV_AMETHYST_CORE = new UvRect(2, 258, 254, 510);

    private static final Mesh MESH_SHARD_TALL = buildShardMesh(2.8F, 12.5F, 2.4F);
    private static final Mesh MESH_SHARD_WIDE = buildShardMesh(4.0F, 8.2F, 2.6F);
    private static final Mesh MESH_SEAL_CRYSTAL = buildSealCrystalMesh();
    private static final Mesh MESH_SEAL_RING = buildSealRingMesh();

    public VoidCrackPortalModel(ModelPart root) {
        // Meshes are precomputed immutable ChibiMeshBuilder buffers
    }

    public static LayerDefinition createBodyLayer() {
        return LayerDefinition.create(new MeshDefinition(), 512, 512);
    }

    private static Mesh buildShardMesh(float halfW, float totalH, float halfD) {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv obsUv = BoxUv.uniform(UV_OBSIDIAN_VEIN);
        BoxUv trimUv = BoxUv.uniform(UV_SEAL_FRAME);

        float upperH = totalH * 0.56F;
        float lowerH = totalH * 0.44F;
        // Asymmetric beveled monolith shard (wider shoulder slightly above center)
        b.addTaperedBox(0.0F, -upperH, 0.0F, halfW * 0.35F, halfD * 0.35F,
                0.0F, -0.5F, 0.0F, halfW * 2.0F, halfD * 2.0F, obsUv);
        b.addTaperedBox(0.0F, -0.5F, 0.0F, halfW * 2.0F, halfD * 2.0F,
                0.0F, lowerH, 0.0F, halfW * 0.45F, halfD * 0.45F, obsUv);
        // Thin verdigris-bronze fracture band near the shoulder
        b.addTaperedBox(0.0F, -1.6F, 0.0F, halfW * 2.15F, halfD * 2.12F,
                0.0F, 0.6F, 0.0F, halfW * 2.08F, halfD * 2.08F, trimUv);
        return b.build();
    }

    private static Mesh buildSealCrystalMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv coreUv = BoxUv.uniform(UV_AMETHYST_CORE);
        BoxUv frameUv = BoxUv.uniform(UV_SEAL_FRAME);

        // Tall double-pointed faceted amethyst core
        b.addTaperedBox(0.0F, -6.2F, 0.0F, 0.9F, 0.9F, 0.0F, 0.0F, 0.0F, 4.4F, 4.4F, coreUv);
        b.addTaperedBox(0.0F, 0.0F, 0.0F, 4.4F, 4.4F, 0.0F, 6.2F, 0.0F, 0.9F, 0.9F, coreUv);

        // Two crossed verdigris-copper & bronze containment brackets clamping the crystal
        b.addBox(-3.0F, -1.1F, -2.9F, 6.0F, 2.2F, 5.8F, frameUv);
        b.addBox(-0.9F, -4.4F, -2.65F, 1.8F, 8.8F, 0.7F, frameUv);
        b.addBox(-0.9F, -4.4F, 1.95F, 1.8F, 8.8F, 0.7F, frameUv);
        return b.build();
    }

    private static Mesh buildSealRingMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        int segs = 8;
        float rIn = 5.4F;
        float rOut = 6.7F;
        float h = 0.75F;
        for (int i = 0; i < segs; i++) {
            double a0 = (Math.PI * 2.0 * i) / segs;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);

            float ix0 = c0 * rIn, iz0 = s0 * rIn;
            float ox0 = c0 * rOut, oz0 = s0 * rOut;
            float ix1 = c1 * rIn, iz1 = s1 * rIn;
            float ox1 = c1 * rOut, oz1 = s1 * rOut;

            // Top
            b.addQuadRaw(ix0, -h, iz0, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v0(),
                    ox0, -h, oz0, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v0(),
                    ox1, -h, oz1, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v1(),
                    ix1, -h, iz1, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v1());
            // Bottom
            b.addQuadRaw(ix1, h, iz1, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v0(),
                    ox1, h, oz1, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v0(),
                    ox0, h, oz0, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v1(),
                    ix0, h, iz0, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v1());
            // Outer rim
            b.addQuadRaw(ox0, -h, oz0, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v0(),
                    ox0, h, oz0, UV_SEAL_FRAME.u0(), UV_SEAL_FRAME.v1(),
                    ox1, h, oz1, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v1(),
                    ox1, -h, oz1, UV_SEAL_FRAME.u1(), UV_SEAL_FRAME.v0());
            // Inner rim
            b.addQuadRaw(ix1, -h, iz1, UV_AMETHYST_CORE.u0(), UV_AMETHYST_CORE.v0(),
                    ix1, h, iz1, UV_AMETHYST_CORE.u0(), UV_AMETHYST_CORE.v1(),
                    ix0, h, iz0, UV_AMETHYST_CORE.u1(), UV_AMETHYST_CORE.v1(),
                    ix0, -h, iz0, UV_AMETHYST_CORE.u1(), UV_AMETHYST_CORE.v0());
        }
        return b.build();
    }

    public void renderFrameShard(PoseStack poseStack, VertexConsumer vc, int light, int overlay,
                                 boolean wide, float r, float g, float b, float a) {
        (wide ? MESH_SHARD_WIDE : MESH_SHARD_TALL).render(poseStack, vc, light, overlay, r, g, b, a);
    }

    public void renderSealCrystal(PoseStack poseStack, VertexConsumer vc, int light, int overlay,
                                  float r, float g, float b, float a) {
        MESH_SEAL_CRYSTAL.render(poseStack, vc, light, overlay, r, g, b, a);
    }

    public void renderSealRing(PoseStack poseStack, VertexConsumer vc, int light, int overlay,
                               float r, float g, float b, float a) {
        MESH_SEAL_RING.render(poseStack, vc, light, overlay, r, g, b, a);
    }

    @Override
    public void setupAnim(VoidCrackPortalEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // Animation is driven per-element inside VoidCrackPortalRenderer
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vc, int packedLight, int packedOverlay, int color) {
        // Handled explicitly per sub-mesh in VoidCrackPortalRenderer
    }
}
