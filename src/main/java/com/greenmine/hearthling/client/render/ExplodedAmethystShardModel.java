package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Faceted 3D flying shard mesh for {@code ExplodedAmethystShardEntity}.
 */
public final class ExplodedAmethystShardModel {
    private static final UvRect UV_SHARD = new UvRect(2.0F, 2.0F, 126.0F, 126.0F);
    private static final Mesh MESH_SHARD = buildShardMesh();

    private ExplodedAmethystShardModel() {}

    private static Mesh buildShardMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(128.0F, 128.0F);
        BoxUv uv = BoxUv.uniform(UV_SHARD);
        // Double-ended razor crystal shard aligned along Y (rotated along velocity by renderer)
        b.addTaperedBox(0, -10.0F, 0, 0.8F, 0.8F, 0, 0.0F, 0, 4.4F, 4.4F, uv);
        b.addTaperedBox(0, 0.0F, 0, 4.4F, 4.4F, 0, 7.0F, 0, 1.0F, 1.0F, uv);
        return b.build();
    }

    public static void render(PoseStack poseStack, VertexConsumer vc, int light, int overlay) {
        MESH_SHARD.render(poseStack, vc, light, overlay, 1.0F, 0.92F, 1.0F, 1.0F);
    }
}
