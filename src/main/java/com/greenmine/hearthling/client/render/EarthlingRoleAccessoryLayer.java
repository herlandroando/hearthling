package com.greenmine.hearthling.client.render;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.BoxUv;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.Mesh;
import com.greenmine.hearthling.client.render.ChibiMeshBuilder.UvRect;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.settlement.WorkAreaType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.Map;

/**
 * Automatic sculpted 3D headpiece accessory layer driven by an Earthling's active Work Area role.
 * Zero per-frame allocations (all 8 role meshes are precomputed once at class load).
 */
public final class EarthlingRoleAccessoryLayer extends RenderLayer<EarthlingEntity, EarthlingModel> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "textures/entity/earthling_accessories.png");
    private static final RenderType CUTOUT_TYPE = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType LAMP_GLOW_TYPE = RenderType.eyes(TEXTURE);

    private static final float TEX = 512.0F;

    // 4x4 tile atlas (each tile 128x128 with 2px inset)
    private static UvRect tile(int col, int row) {
        return new UvRect(col * 128 + 2, row * 128 + 2, (col + 1) * 128 - 2, (row + 1) * 128 - 2);
    }

    private static final UvRect UV_CHEF_WHITE = tile(0, 0);
    private static final UvRect UV_CHEF_BAND = tile(1, 0);
    private static final UvRect UV_STRAW_WEAVE = tile(2, 0);
    private static final UvRect UV_FARM_RIBBON = tile(3, 0);
    private static final UvRect UV_MINER_YELLOW = tile(0, 1);
    private static final UvRect UV_MINER_COPPER = tile(1, 1);
    private static final UvRect UV_MINER_LAMP = tile(2, 1);
    private static final UvRect UV_GUARD_IRON = tile(3, 1);
    private static final UvRect UV_GUARD_PLUME = tile(0, 2);
    private static final UvRect UV_GUARD_GEM = tile(1, 2);
    private static final UvRect UV_BARN_LEATHER = tile(2, 2);
    private static final UvRect UV_BARN_BAND = tile(3, 2);
    private static final UvRect UV_BUILD_AMETH = tile(0, 3);
    private static final UvRect UV_FOREST_WOOL = tile(1, 3);
    private static final UvRect UV_STORAGE_NAVY = tile(2, 3);
    private static final UvRect UV_GOLD_TRIM = tile(3, 3);

    private static final Map<WorkAreaType, Mesh> ROLE_MESHES = buildAllRoleMeshes();
    private static final Mesh MINER_HELMET_MESH = buildMinerHelmetMesh();
    private static final Mesh MINER_LAMP_EMISSIVE = buildMinerLampEmissiveMesh();
    private static final Mesh SHRINE_CRYSTAL_EMISSIVE = buildShrineCrystalEmissiveMesh();

    public EarthlingRoleAccessoryLayer(RenderLayerParent<EarthlingEntity, EarthlingModel> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       EarthlingEntity entity, float limbSwing, float limbSwingAmount,
                       float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isMinerActive()) {
            poseStack.pushPose();
            this.getParentModel().translateToHead(poseStack);

            VertexConsumer vc = buffer.getBuffer(CUTOUT_TYPE);
            MINER_HELMET_MESH.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            VertexConsumer glowVc = buffer.getBuffer(LAMP_GLOW_TYPE);
            MINER_LAMP_EMISSIVE.render(poseStack, glowVc, 0xF000F0, OverlayTexture.NO_OVERLAY, 1.0F, 0.96F, 0.85F, 0.95F);

            poseStack.popPose();
            return;
        }

        WorkAreaType role = entity.getActiveWorkRole();
        if (role == null && entity.getActiveTaskMode() == com.greenmine.hearthling.earthling.task.EarthlingTaskMode.FISH) {
            role = WorkAreaType.FISHING;
        }
        if (role == null) return;
        Mesh mesh = ROLE_MESHES.get(role);
        if (mesh == null) return;

        poseStack.pushPose();
        this.getParentModel().translateToHead(poseStack);

        VertexConsumer vc = buffer.getBuffer(CUTOUT_TYPE);
        mesh.render(poseStack, vc, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        if (role == WorkAreaType.SHRINE) {
            VertexConsumer glowVc = buffer.getBuffer(LAMP_GLOW_TYPE);
            SHRINE_CRYSTAL_EMISSIVE.render(poseStack, glowVc, 0xF000F0, OverlayTexture.NO_OVERLAY, 0.88F, 0.62F, 1.0F, 0.95F);
        }

        poseStack.popPose();
    }

    private static Map<WorkAreaType, Mesh> buildAllRoleMeshes() {
        Map<WorkAreaType, Mesh> map = new EnumMap<>(WorkAreaType.class);
        map.put(WorkAreaType.COOK, buildChefHatMesh());
        map.put(WorkAreaType.FARM, buildStrawHatMesh());
        map.put(WorkAreaType.GUARD, buildGuardCrestMesh());
        map.put(WorkAreaType.BARN, buildRancherHatMesh());
        map.put(WorkAreaType.BUILDING, buildBuilderCapMesh());
        map.put(WorkAreaType.FORESTRY, buildForesterBeanieMesh());
        map.put(WorkAreaType.STORAGE, buildQuartermasterCapMesh());
        map.put(WorkAreaType.SHRINE, buildMysticHatMesh());
        map.put(WorkAreaType.FISHING, buildAnglerHatMesh());
        return map;
    }

    /** COOK: Fluffy pleated white Chef Toque perched playfully on the crown with crimson-gold band. */
    private static Mesh buildChefHatMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv white = BoxUv.uniform(UV_CHEF_WHITE);
        BoxUv band = BoxUv.uniform(UV_CHEF_BAND);
        // Snug headband collar
        b.addTaperedBox(0, -32.2F, 0.4F, 22.8F, 21.4F, 0, -28.0F, 0.4F, 24.4F, 23.0F, band);
        // Lower toque base
        b.addTaperedBox(0, -35.8F, 0.4F, 24.4F, 22.8F, 0, -32.0F, 0.4F, 22.4F, 21.0F, white);
        // Fluffy pleated chef puff dome (3 overlapping lobes for cute anime silhouette)
        b.addTaperedBox(0, -42.5F, 0.4F, 22.0F, 21.0F, 0, -35.4F, 0.4F, 27.6F, 25.8F, white);
        b.addTaperedBox(-6.5F, -41.4F, 0.2F, 12.0F, 13.0F, -7.2F, -35.6F, 0.2F, 15.0F, 15.4F, white);
        b.addTaperedBox(6.5F, -41.4F, 0.2F, 12.0F, 13.0F, 7.2F, -35.6F, 0.2F, 15.0F, 15.4F, white);
        return b.build();
    }

    /** FARM: Wide-brim woven golden Straw Sun Hat with mossy emerald ribbon & side bow. */
    private static Mesh buildStrawHatMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv straw = BoxUv.uniform(UV_STRAW_WEAVE);
        BoxUv ribbon = BoxUv.uniform(UV_FARM_RIBBON);
        // Wide sun-shade brim
        b.addTaperedBox(0, -29.2F, 0.4F, 41.0F, 39.0F, 0, -27.4F, 0.4F, 42.6F, 40.6F, straw);
        // Mossy green hatband ribbon
        b.addTaperedBox(0, -32.0F, 0.4F, 25.2F, 23.8F, 0, -29.0F, 0.4F, 26.2F, 24.8F, ribbon);
        // Cute side bow knot on left side
        b.addTaperedBox(13.2F, -31.8F, -2.5F, 3.6F, 5.2F, 13.6F, -29.2F, -2.5F, 4.4F, 6.2F, ribbon);
        // Tapered straw crown dome
        b.addTaperedBox(0, -36.8F, 0.4F, 20.6F, 19.6F, 0, -31.8F, 0.4F, 24.8F, 23.4F, straw);
        return b.build();
    }

    /** MINING: Classic golden-yellow Miner Hard Hat with copper rim & front headlamp housing. */
    private static Mesh buildMinerHelmetMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv yellow = BoxUv.uniform(UV_MINER_YELLOW);
        BoxUv copper = BoxUv.uniform(UV_MINER_COPPER);
        // Hard hat brim + front visor
        b.addTaperedBox(0, -28.8F, 0.0F, 31.6F, 30.0F, 0, -27.0F, -0.4F, 32.4F, 31.2F, yellow);
        b.addTaperedBox(0, -28.4F, -15.6F, 22.0F, 5.4F, 0, -26.8F, -16.4F, 20.0F, 5.8F, copper);
        // Rounded helmet dome + center reinforcement ridge
        b.addTaperedBox(0, -34.2F, 0.4F, 26.4F, 25.0F, 0, -28.6F, 0.4F, 30.0F, 28.4F, yellow);
        b.addTaperedBox(0, -37.2F, 0.4F, 19.2F, 18.4F, 0, -34.0F, 0.4F, 26.0F, 24.6F, yellow);
        b.addTaperedBox(0, -38.4F, 0.4F, 4.6F, 22.0F, 0, -34.0F, 0.4F, 5.4F, 25.2F, copper);
        // Front headlamp copper bezel
        b.addTaperedBox(0, -35.6F, -13.6F, 7.2F, 4.0F, 0, -30.2F, -14.2F, 7.6F, 4.2F, copper);
        return b.build();
    }

    /** Emissive front crystal lens for the Miner Hard Hat. */
    private static Mesh buildMinerLampEmissiveMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, -34.9F, -15.4F, 5.2F, 1.4F, 0, -30.9F, -15.7F, 5.4F, 1.4F, BoxUv.uniform(UV_MINER_LAMP));
        return b.build();
    }

    /** GUARD: Astral-Iron Knight Circlet/Helm Crest with amethyst gem & sweeping crimson plume. */
    private static Mesh buildGuardCrestMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv iron = BoxUv.uniform(UV_GUARD_IRON);
        BoxUv plume = BoxUv.uniform(UV_GUARD_PLUME);
        BoxUv gem = BoxUv.uniform(UV_GUARD_GEM);
        // Armored iron brow circlet + side wing guards
        b.addTaperedBox(0, -30.2F, 0.4F, 29.8F, 27.4F, 0, -26.8F, 0.4F, 30.8F, 28.4F, iron);
        b.addTaperedBox(0, -35.0F, 0.4F, 23.8F, 22.8F, 0, -30.0F, 0.4F, 28.6F, 26.8F, iron);
        // Front amethyst forehead shield emblem
        b.addTaperedBox(0, -32.6F, -14.4F, 5.4F, 2.2F, 0, -27.4F, -14.8F, 4.4F, 2.2F, gem);
        // Sweeping crimson knight plume crest running front-to-back
        b.addTaperedBox(0, -41.4F, 1.2F, 4.4F, 24.0F, 0, -34.6F, 0.4F, 5.6F, 21.0F, plume);
        b.addTaperedBox(0, -38.8F, 13.8F, 4.0F, 8.6F, 0, -31.0F, 15.2F, 5.0F, 6.2F, plume);
        return b.build();
    }

    /** BARN: Warm leather Rancher / Cowboy Hat with curved side brims & braided band. */
    private static Mesh buildRancherHatMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv leather = BoxUv.uniform(UV_BARN_LEATHER);
        BoxUv band = BoxUv.uniform(UV_BARN_BAND);
        // Wide cowboy brim + slightly upturned side wings
        b.addTaperedBox(0, -29.0F, 0.4F, 38.6F, 37.6F, 0, -27.4F, 0.4F, 39.4F, 38.6F, leather);
        b.addTaperedBox(-19.2F, -30.8F, 0.4F, 4.0F, 30.0F, -18.2F, -28.4F, 0.4F, 4.4F, 32.0F, leather);
        b.addTaperedBox(19.2F, -30.8F, 0.4F, 4.0F, 30.0F, 18.2F, -28.4F, 0.4F, 4.4F, 32.0F, leather);
        // Braided band
        b.addTaperedBox(0, -31.8F, 0.4F, 25.4F, 24.4F, 0, -28.8F, 0.4F, 26.2F, 25.2F, band);
        // Pinched cowboy crown
        b.addTaperedBox(0, -37.2F, 0.4F, 19.0F, 20.6F, 0, -31.6F, 0.4F, 24.8F, 23.8F, leather);
        return b.build();
    }

    /** BUILDING: Astral-Amethyst Foreman Builder Cap with gold trim badge & front bill. */
    private static Mesh buildBuilderCapMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv ameth = BoxUv.uniform(UV_BUILD_AMETH);
        BoxUv gold = BoxUv.uniform(UV_GOLD_TRIM);
        // Cap dome
        b.addTaperedBox(0, -34.2F, 0.4F, 26.8F, 25.4F, 0, -28.0F, 0.4F, 30.2F, 28.4F, ameth);
        b.addTaperedBox(0, -36.8F, 0.4F, 20.4F, 19.6F, 0, -34.0F, 0.4F, 26.4F, 25.0F, ameth);
        // Forward visor bill
        b.addTaperedBox(0, -29.2F, -15.8F, 23.0F, 7.6F, 0, -27.4F, -16.8F, 21.0F, 8.2F, ameth);
        // Gold foreman emblem on front
        b.addTaperedBox(0, -34.2F, -13.8F, 7.0F, 1.8F, 0, -30.4F, -14.2F, 7.0F, 1.8F, gold);
        return b.build();
    }

    /** FORESTRY: Cozy knit Forest-Green Lumberjack Beanie with folded cuff & cute pom-pom. */
    private static Mesh buildForesterBeanieMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv wool = BoxUv.uniform(UV_FOREST_WOOL);
        BoxUv copper = BoxUv.uniform(UV_MINER_COPPER);
        // Thick folded ribbed cuff
        b.addTaperedBox(0, -31.2F, 0.4F, 29.8F, 28.2F, 0, -27.2F, 0.4F, 30.6F, 29.0F, wool);
        // Rounded knit crown
        b.addTaperedBox(0, -36.8F, 0.6F, 23.6F, 22.8F, 0, -31.0F, 0.4F, 28.6F, 27.2F, wool);
        // Cozy pom-pom on top
        b.addTaperedBox(0, -40.8F, 1.2F, 7.0F, 7.0F, 0, -36.4F, 1.2F, 7.4F, 7.4F, copper);
        return b.build();
    }

    /** STORAGE: Deep Indigo-Slate Quartermaster Visor Cap with gold band & chest crest. */
    private static Mesh buildQuartermasterCapMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv navy = BoxUv.uniform(UV_STORAGE_NAVY);
        BoxUv gold = BoxUv.uniform(UV_GOLD_TRIM);
        // Structured cap band + gold braid
        b.addTaperedBox(0, -31.2F, 0.4F, 28.6F, 27.2F, 0, -27.8F, 0.4F, 29.6F, 28.2F, navy);
        b.addTaperedBox(0, -29.2F, -14.2F, 23.6F, 1.8F, 0, -27.8F, -14.4F, 24.0F, 1.8F, gold);
        // Glossy peaked front visor
        b.addTaperedBox(0, -28.4F, -16.4F, 22.6F, 6.8F, 0, -26.8F, -17.4F, 19.6F, 7.2F, navy);
        // Flared flat-top officer crown
        b.addTaperedBox(0, -35.8F, 0.4F, 32.0F, 30.6F, 0, -31.0F, 0.4F, 28.2F, 26.8F, navy);
        // Gold quartermaster crest badge
        b.addTaperedBox(0, -34.8F, -14.8F, 6.0F, 2.0F, 0, -31.4F, -14.4F, 5.4F, 2.0F, gold);
        return b.build();
    }

    /** SHRINE: Pointed Mystic Wizard Hat with wide brim, copper rune band & slanted arcane spire. */
    private static Mesh buildMysticHatMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv navy = BoxUv.uniform(UV_STORAGE_NAVY);
        BoxUv ameth = BoxUv.uniform(UV_BUILD_AMETH);
        BoxUv copper = BoxUv.uniform(UV_MINER_COPPER);
        BoxUv gold = BoxUv.uniform(UV_GOLD_TRIM);
        // Wide tilted wizard brim
        b.addTaperedBox(0, -29.2F, 0.4F, 41.0F, 40.0F, 0, -27.2F, 0.4F, 43.0F, 41.6F, navy);
        // Copper & gold hatband collar
        b.addTaperedBox(0, -32.2F, 0.4F, 24.4F, 23.4F, 0, -29.0F, 0.4F, 26.0F, 25.0F, copper);
        b.addTaperedBox(0, -30.8F, -12.8F, 5.4F, 1.8F, 0, -29.0F, -13.0F, 5.4F, 1.8F, gold);
        // Tapered pointed arcane cone tilting jauntily backward
        b.addTaperedBox(0, -39.0F, 2.4F, 15.6F, 15.6F, 0, -32.0F, 0.4F, 23.6F, 22.8F, ameth);
        b.addTaperedBox(0, -45.5F, 6.2F, 8.2F, 8.2F, 0, -38.8F, 2.4F, 15.0F, 15.0F, ameth);
        b.addTaperedBox(0, -49.5F, 10.6F, 3.2F, 3.4F, 0, -45.2F, 6.2F, 7.6F, 7.6F, navy);
        return b.build();
    }

    /** FISHING: Wide-brimmed Deep-Navy & Gold Angler Bucket Hat with bright lure badge. */
    private static Mesh buildAnglerHatMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        BoxUv navy = BoxUv.uniform(UV_STORAGE_NAVY);
        BoxUv gold = BoxUv.uniform(UV_GOLD_TRIM);
        BoxUv lure = BoxUv.uniform(UV_GUARD_PLUME);
        // Sloped rain-shedding bucket brim
        b.addTaperedBox(0, -30.2F, 0.4F, 34.0F, 32.8F, 0, -27.4F, 0.4F, 40.0F, 38.6F, navy);
        // Gold hatband
        b.addTaperedBox(0, -32.2F, 0.4F, 26.8F, 25.4F, 0, -30.0F, 0.4F, 28.4F, 27.0F, gold);
        // Rounded bucket crown
        b.addTaperedBox(0, -37.2F, 0.4F, 23.2F, 22.0F, 0, -32.0F, 0.4F, 26.6F, 25.2F, navy);
        // Cute crimson bobber-lure pin on front-right band
        b.addTaperedBox(-10.4F, -32.6F, -12.6F, 4.4F, 3.0F, -10.8F, -29.8F, -13.2F, 4.4F, 3.0F, lure);
        return b.build();
    }

    /** Emissive front amethyst rune crystal on the Mystic Wizard Hat. */
    private static Mesh buildShrineCrystalEmissiveMesh() {
        ChibiMeshBuilder b = new ChibiMeshBuilder(TEX, TEX);
        b.addTaperedBox(0, -35.6F, -11.6F, 3.8F, 1.6F, 0, -31.8F, -12.6F, 4.4F, 1.8F, BoxUv.uniform(UV_GUARD_GEM));
        return b.build();
    }
}
