package com.greenmine.hearthling.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.FastColor;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dependency pure-Forge sculpted mesh builder for chibi anime Minecraft models.
 * Emits precomputed tapered frustums, curved volumetric hair ribbons, and expression decal quads
 * directly into Minecraft's VertexConsumer using exact ModelPart coordinates (1/16 block per unit).
 */
public final class ChibiMeshBuilder {
    public static final float MODEL_SCALE = 1.0F / 16.0F;

    private final float texW;
    private final float texH;
    private final List<Quad> quads = new ArrayList<>();

    public ChibiMeshBuilder(float texW, float texH) {
        this.texW = texW;
        this.texH = texH;
    }

    /** Normalized UV rectangle in texture pixel coordinates [u0, v0] to [u1, v1]. */
    public record UvRect(float u0, float v0, float u1, float v1) {
        public UvRect flipU() {
            return new UvRect(u1, v0, u0, v1);
        }
    }

    /** Per-face UV mapping for a tapered box / frustum. Any null face is omitted. */
    public record BoxUv(UvRect front, UvRect back, UvRect right, UvRect left, UvRect top, UvRect bottom) {
        public static BoxUv uniform(UvRect uv) {
            return new BoxUv(uv, uv, uv, uv, uv, uv);
        }

        public static BoxUv sidesAndCaps(UvRect front, UvRect sides, UvRect top, UvRect bottom) {
            return new BoxUv(front, sides, sides, sides, top, bottom);
        }
    }

    /** Cross-section station along a 3D curved hair/vine ribbon. */
    public record RibbonNode(float x, float y, float z, float halfWidth, float halfThick, float vFrac) {}

    /** Precomputed immutable mesh that can be rendered with zero per-frame allocations. */
    public static final class Mesh {
        private final Quad[] quads;

        private Mesh(List<Quad> quads) {
            this.quads = quads.toArray(new Quad[0]);
        }

        public void render(PoseStack poseStack, VertexConsumer vc, int light, int overlay,
                           float r, float g, float b, float a) {
            PoseStack.Pose pose = poseStack.last();
            Matrix4f poseMat = pose.pose();
            Matrix3f normMat = pose.normal();
            Vector4f pos = new Vector4f();
            Vector3f nrm = new Vector3f();

            for (Quad q : this.quads) {
                nrm.set(q.nx, q.ny, q.nz).mul(normMat);
                float nx = nrm.x;
                float ny = nrm.y;
                float nz = nrm.z;

                emitVertex(vc, poseMat, pos, q.x0, q.y0, q.z0, q.u0, q.v0, r, g, b, a, overlay, light, nx, ny, nz);
                emitVertex(vc, poseMat, pos, q.x1, q.y1, q.z1, q.u1, q.v1, r, g, b, a, overlay, light, nx, ny, nz);
                emitVertex(vc, poseMat, pos, q.x2, q.y2, q.z2, q.u2, q.v2, r, g, b, a, overlay, light, nx, ny, nz);
                emitVertex(vc, poseMat, pos, q.x3, q.y3, q.z3, q.u3, q.v3, r, g, b, a, overlay, light, nx, ny, nz);
            }
        }

        private static void emitVertex(VertexConsumer vc, Matrix4f poseMat, Vector4f pos,
                                       float x, float y, float z, float u, float v,
                                       float r, float g, float b, float a,
                                       int overlay, int light, float nx, float ny, float nz) {
            pos.set(x, y, z, 1.0F).mul(poseMat);
            vc.addVertex(pos.x, pos.y, pos.z, FastColor.ARGB32.colorFromFloat(a, r, g, b), u, v, overlay, light, nx, ny, nz);
        }
    }

    private record Quad(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3,
            float nx, float ny, float nz
    ) {}

    /**
     * Adds a tapered box (frustum) between top plane yTop and bottom plane yBot (recall +Y is down).
     * Allows independent top/bottom center and dimensions for beveled jaws, narrow waists, flared skirts, and cuffs.
     */
    public ChibiMeshBuilder addTaperedBox(
            float cxTop, float yTop, float czTop, float wTop, float dTop,
            float cxBot, float yBot, float czBot, float wBot, float dBot,
            BoxUv uv) {
        float tX0 = cxTop - wTop * 0.5F, tX1 = cxTop + wTop * 0.5F;
        float tZ0 = czTop - dTop * 0.5F, tZ1 = czTop + dTop * 0.5F;
        float bX0 = cxBot - wBot * 0.5F, bX1 = cxBot + wBot * 0.5F;
        float bZ0 = czBot - dBot * 0.5F, bZ1 = czBot + dBot * 0.5F;

        // Front (-Z): outward normal (0, 0, -1)
        if (uv.front != null) {
            addQuadRaw(
                    tX0, yTop, tZ0, uv.front.u0, uv.front.v0,
                    bX0, yBot, bZ0, uv.front.u0, uv.front.v1,
                    bX1, yBot, bZ0, uv.front.u1, uv.front.v1,
                    tX1, yTop, tZ0, uv.front.u1, uv.front.v0
            );
        }
        // Back (+Z): outward normal (0, 0, +1)
        if (uv.back != null) {
            addQuadRaw(
                    tX1, yTop, tZ1, uv.back.u0, uv.back.v0,
                    bX1, yBot, bZ1, uv.back.u0, uv.back.v1,
                    bX0, yBot, bZ1, uv.back.u1, uv.back.v1,
                    tX0, yTop, tZ1, uv.back.u1, uv.back.v0
            );
        }
        // Right (-X): outward normal (-1, 0, 0)
        if (uv.right != null) {
            addQuadRaw(
                    tX0, yTop, tZ1, uv.right.u0, uv.right.v0,
                    bX0, yBot, bZ1, uv.right.u0, uv.right.v1,
                    bX0, yBot, bZ0, uv.right.u1, uv.right.v1,
                    tX0, yTop, tZ0, uv.right.u1, uv.right.v0
            );
        }
        // Left (+X): outward normal (+1, 0, 0)
        if (uv.left != null) {
            addQuadRaw(
                    tX1, yTop, tZ0, uv.left.u0, uv.left.v0,
                    bX1, yBot, bZ0, uv.left.u0, uv.left.v1,
                    bX1, yBot, bZ1, uv.left.u1, uv.left.v1,
                    tX1, yTop, tZ1, uv.left.u1, uv.left.v0
            );
        }
        // Top (-Y): outward normal (0, -1, 0)
        if (uv.top != null) {
            addQuadRaw(
                    tX0, yTop, tZ1, uv.top.u0, uv.top.v0,
                    tX0, yTop, tZ0, uv.top.u0, uv.top.v1,
                    tX1, yTop, tZ0, uv.top.u1, uv.top.v1,
                    tX1, yTop, tZ1, uv.top.u1, uv.top.v0
            );
        }
        // Bottom (+Y): outward normal (0, +1, 0)
        if (uv.bottom != null) {
            addQuadRaw(
                    bX0, yBot, bZ0, uv.bottom.u0, uv.bottom.v0,
                    bX0, yBot, bZ1, uv.bottom.u0, uv.bottom.v1,
                    bX1, yBot, bZ1, uv.bottom.u1, uv.bottom.v1,
                    bX1, yBot, bZ0, uv.bottom.u1, uv.bottom.v0
            );
        }
        return this;
    }

    /** Convenience method for an axis-aligned box with uniform or per-face UVs. */
    public ChibiMeshBuilder addBox(float x0, float y0, float z0, float w, float h, float d, BoxUv uv) {
        float cx = x0 + w * 0.5F;
        float cz = z0 + d * 0.5F;
        return addTaperedBox(cx, y0, cz, w, d, cx, y0 + h, cz, w, d, uv);
    }

    /**
     * Adds a multi-segment curved volumetric ribbon along a list of RibbonNodes,
     * oriented with width along a local width axis (wx, wy, wz) and thickness along (tx, ty, tz).
     * Ideal for sweeping anime bangs, flaring side bob locks, ahoge, and 3D vines.
     */
    public ChibiMeshBuilder addCurvedRibbon(List<RibbonNode> nodes,
                                            float wx, float wy, float wz,
                                            float tx, float ty, float tz,
                                            UvRect frontUv, UvRect backUv, UvRect sideUv) {
        if (nodes.size() < 2) return this;
        // Normalize axes
        float wLen = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
        float tLen = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (wLen < 1e-5F || tLen < 1e-5F) return this;
        wx /= wLen; wy /= wLen; wz /= wLen;
        tx /= tLen; ty /= tLen; tz /= tLen;

        for (int i = 0; i < nodes.size() - 1; i++) {
            RibbonNode a = nodes.get(i);
            RibbonNode b = nodes.get(i + 1);

            float vA = frontUv.v0 + (frontUv.v1 - frontUv.v0) * a.vFrac;
            float vB = frontUv.v0 + (frontUv.v1 - frontUv.v0) * b.vFrac;

            // Front face (-t side)
            float afL_x = a.x - wx * a.halfWidth - tx * a.halfThick;
            float afL_y = a.y - wy * a.halfWidth - ty * a.halfThick;
            float afL_z = a.z - wz * a.halfWidth - tz * a.halfThick;

            float afR_x = a.x + wx * a.halfWidth - tx * a.halfThick;
            float afR_y = a.y + wy * a.halfWidth - ty * a.halfThick;
            float afR_z = a.z + wz * a.halfWidth - tz * a.halfThick;

            float bfL_x = b.x - wx * b.halfWidth - tx * b.halfThick;
            float bfL_y = b.y - wy * b.halfWidth - ty * b.halfThick;
            float bfL_z = b.z - wz * b.halfWidth - tz * b.halfThick;

            float bfR_x = b.x + wx * b.halfWidth - tx * b.halfThick;
            float bfR_y = b.y + wy * b.halfWidth - ty * b.halfThick;
            float bfR_z = b.z + wz * b.halfWidth - tz * b.halfThick;

            addQuadRaw(
                    afL_x, afL_y, afL_z, frontUv.u0, vA,
                    bfL_x, bfL_y, bfL_z, frontUv.u0, vB,
                    bfR_x, bfR_y, bfR_z, frontUv.u1, vB,
                    afR_x, afR_y, afR_z, frontUv.u1, vA
            );

            // Back face (+t side)
            if (backUv != null) {
                float bvA = backUv.v0 + (backUv.v1 - backUv.v0) * a.vFrac;
                float bvB = backUv.v0 + (backUv.v1 - backUv.v0) * b.vFrac;

                float abL_x = a.x - wx * a.halfWidth + tx * a.halfThick;
                float abL_y = a.y - wy * a.halfWidth + ty * a.halfThick;
                float abL_z = a.z - wz * a.halfWidth + tz * a.halfThick;

                float abR_x = a.x + wx * a.halfWidth + tx * a.halfThick;
                float abR_y = a.y + wy * a.halfWidth + ty * a.halfThick;
                float abR_z = a.z + wz * a.halfWidth + tz * a.halfThick;

                float bbL_x = b.x - wx * b.halfWidth + tx * b.halfThick;
                float bbL_y = b.y - wy * b.halfWidth + ty * b.halfThick;
                float bbL_z = b.z - wz * b.halfWidth + tz * b.halfThick;

                float bbR_x = b.x + wx * b.halfWidth + tx * b.halfThick;
                float bbR_y = b.y + wy * b.halfWidth + ty * b.halfThick;
                float bbR_z = b.z + wz * b.halfWidth + tz * b.halfThick;

                addQuadRaw(
                        abR_x, abR_y, abR_z, backUv.u0, bvA,
                        bbR_x, bbR_y, bbR_z, backUv.u0, bvB,
                        bbL_x, bbL_y, bbL_z, backUv.u1, bvB,
                        abL_x, abL_y, abL_z, backUv.u1, bvA
                );

                // Side edges if thickness > 0 and sideUv provided
                if (sideUv != null && (a.halfThick > 0.05F || b.halfThick > 0.05F)) {
                    float svA = sideUv.v0 + (sideUv.v1 - sideUv.v0) * a.vFrac;
                    float svB = sideUv.v0 + (sideUv.v1 - sideUv.v0) * b.vFrac;
                    // Left edge (-w)
                    addQuadRaw(
                            abL_x, abL_y, abL_z, sideUv.u0, svA,
                            bbL_x, bbL_y, bbL_z, sideUv.u0, svB,
                            bfL_x, bfL_y, bfL_z, sideUv.u1, svB,
                            afL_x, afL_y, afL_z, sideUv.u1, svA
                    );
                    // Right edge (+w)
                    addQuadRaw(
                            afR_x, afR_y, afR_z, sideUv.u0, svA,
                            bfR_x, bfR_y, bfR_z, sideUv.u0, svB,
                            bbR_x, bbR_y, bbR_z, sideUv.u1, svB,
                            abR_x, abR_y, abR_z, sideUv.u1, svA
                    );
                }
            }
        }
        return this;
    }

    /** Adds a flat front-facing (-Z) textured quad (e.g., facial expression overlay or leaf card). */
    public ChibiMeshBuilder addFrontQuad(float x0, float y0, float x1, float y1, float z, UvRect uv) {
        return addQuadRaw(
                x0, y0, z, uv.u0, uv.v0,
                x0, y1, z, uv.u0, uv.v1,
                x1, y1, z, uv.u1, uv.v1,
                x1, y0, z, uv.u1, uv.v0
        );
    }

    /** Adds an arbitrary quad in model units, automatically computing normalized outward normal. */
    public ChibiMeshBuilder addQuadRaw(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            float x3, float y3, float z3, float u3, float v3) {
        float e1x = x1 - x0, e1y = y1 - y0, e1z = z1 - z0;
        float e2x = x2 - x0, e2y = y2 - y0, e2z = z2 - z0;
        float nx = e1y * e2z - e1z * e2y;
        float ny = e1z * e2x - e1x * e2z;
        float nz = e1x * e2y - e1y * e2x;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-6F) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0.0F;
            ny = 1.0F;
            nz = 0.0F;
        }

        quads.add(new Quad(
                x0 * MODEL_SCALE, y0 * MODEL_SCALE, z0 * MODEL_SCALE, u0 / texW, v0 / texH,
                x1 * MODEL_SCALE, y1 * MODEL_SCALE, z1 * MODEL_SCALE, u1 / texW, v1 / texH,
                x2 * MODEL_SCALE, y2 * MODEL_SCALE, z2 * MODEL_SCALE, u2 / texW, v2 / texH,
                x3 * MODEL_SCALE, y3 * MODEL_SCALE, z3 * MODEL_SCALE, u3 / texW, v3 / texH,
                nx, ny, nz
        ));
        return this;
    }

    public Mesh build() {
        return new Mesh(this.quads);
    }
}
