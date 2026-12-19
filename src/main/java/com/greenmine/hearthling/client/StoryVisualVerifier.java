package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.ChronicleScreen;
import com.greenmine.hearthling.client.gui.HearthlingTotemScreen;
import com.greenmine.hearthling.block.CrackedRiftStoneBlock;
import com.greenmine.hearthling.entity.boss.VoidCrackPortalEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverEntity;
import com.greenmine.hearthling.entity.boss.VoidWeaverPhaseLogic;
import com.greenmine.hearthling.entity.enemy.AmethystCrystalEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenEntity;
import com.greenmine.hearthling.entity.enemy.EclipseWardenLogic;
import com.greenmine.hearthling.entity.enemy.HollowHuskEntity;
import com.greenmine.hearthling.entity.enemy.HollowMysticEntity;
import com.greenmine.hearthling.entity.enemy.UmbralWispEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2COpenTotemScreenPacket;
import com.greenmine.hearthling.registry.ModBlocks;
import com.greenmine.hearthling.registry.ModEntities;
import com.greenmine.hearthling.registry.ModItems;
import com.greenmine.hearthling.settlement.ChronicleProgress;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.InfusionTrack;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import com.greenmine.hearthling.settlement.VoidCrackValidator;
import com.greenmine.hearthling.settlement.VoidPalaceBlueprint;
import com.greenmine.hearthling.settlement.VoidPalaceGenerator;
import com.greenmine.hearthling.settlement.VoidPalaceSavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

/**
 * Automated in-game visual & live verification harness for Milestones 1-5
 * (Hollow Eclipse story, Umbral enemies, Void Palace, Void Weaver boss,
 * Full Awakening, Tier 5 Infusions, and Chronicle UI).
 * Active ONLY when -Dhearthling.storyVerify=true.
 */
public final class StoryVisualVerifier {
    private static final Logger LOGGER = LoggerFactory.getLogger("HearthlingStoryVerify");
    private static final boolean ENABLED = Boolean.getBoolean("hearthling.storyVerify");

    private static int phase = 0;
    private static int delay = 0;
    private static volatile boolean clientReady = false;
    private static volatile boolean finished = false;
    private static volatile String pendingScreenshot = null;
    private static volatile boolean openInfuseTabNow = false;
    private static volatile boolean openChronicleNow = false;
    private static volatile boolean closeScreenNow = false;

    private static int passed = 0;
    private static int failed = 0;

    private static BlockPos totemOrigin;
    private static BlockPos riftBase;
    private static VoidPalaceBlueprint.PalacePlan palacePlan;
    private static UUID bossUuid;
    private static UUID wardenUuid;
    private static UUID earthlingId;

    private StoryVisualVerifier() {}

    public static void onClientTick(Minecraft mc) {
        if (!ENABLED) return;
        mc.options.pauseOnLostFocus = false;
        if (finished) {
            finished = false;
            LOGGER.info("STORY_VERIFY_SUMMARY: passed={} failed={}", passed, failed);
            mc.stop();
            return;
        }
        if (mc.player == null || mc.level == null) return;

        if (!clientReady && mc.screen == null && mc.player.tickCount > 20) {
            clientReady = true;
        }

        if (openInfuseTabNow && mc.screen instanceof HearthlingTotemScreen screen) {
            openInfuseTabNow = false;
            screen.openInfuseTabForTest();
        }
        if (openChronicleNow && mc.screen instanceof HearthlingTotemScreen screen) {
            openChronicleNow = false;
            PlayerSettlement s = ClientSettlementCache.get();
            mc.setScreen(new ChronicleScreen(s, screen));
        }
        if (closeScreenNow && mc.screen != null) {
            closeScreenNow = false;
            mc.setScreen(null);
        }

        String shot = pendingScreenshot;
        if (shot != null) {
            pendingScreenshot = null;
            Screenshot.grab(mc.gameDirectory, shot, mc.getMainRenderTarget(), m -> {});
            LOGGER.info("STORY_VERIFY_SCREENSHOT: {}", shot);
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (!ENABLED || finished || !clientReady) return;
        if (delay > 0) {
            delay--;
            return;
        }

        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        ServerPlayer player = players.get(0);

        switch (phase) {
            case 0 -> {
                // Stage 0: Setup Totem + Earthling + Enemy Lineup
                level.setDayTime(13800L); // Dusk/night to see glow layers clearly
                BlockPos base = player.blockPosition();
                totemOrigin = new BlockPos(base.getX(), Math.max(80, base.getY()), base.getZ());

                // Clear flat stone platform for enemy lineup & remove leftover entities from prior runs
                List<net.minecraft.world.entity.Entity> stale = level.getEntities(player, new AABB(totemOrigin).inflate(24.0, 16.0, 24.0));
                for (net.minecraft.world.entity.Entity e : stale) {
                    e.discard();
                }
                for (int dx = -10; dx <= 10; dx++) {
                    for (int dz = -10; dz <= 10; dz++) {
                        level.setBlockAndUpdate(totemOrigin.offset(dx, -1, dz), Blocks.DEEPSLATE_TILES.defaultBlockState());
                        for (int dy = 0; dy <= 10; dy++) {
                            level.setBlockAndUpdate(totemOrigin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                        }
                    }
                }

                // Place Totem & Bright Torch for warm lighting
                level.setBlockAndUpdate(totemOrigin, ModBlocks.HEARTHLING_TOTEM.get().defaultBlockState());
                level.setBlockAndUpdate(totemOrigin.offset(-3, 0, 2), ModBlocks.BRIGHT_TORCH.get().defaultBlockState());

                SettlementSavedData data = SettlementSavedData.get(server);
                PlayerSettlement settlement = data.getOrCreate(player.getUUID());
                settlement.removeTotemForRelocation();
                settlement.tryPlaceTotem(level.dimension().location().toString(), totemOrigin);
                data.setDirty();

                // Summon 1 Earthling
                player.setGameMode(GameType.SURVIVAL);
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 300, 4, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20 * 300, 4, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 300, 0, false, false));
                player.getInventory().add(new ItemStack(Items.MOSS_BLOCK, 4));
                player.getInventory().add(new ItemStack(Items.COPPER_INGOT, 8));
                player.getInventory().add(new ItemStack(Items.IRON_INGOT, 8));
                player.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 64));
                // Spawn Umbral Wisp, Hollow Husk (Staff & Bow), Hollow Mystic, Eclipse Warden in a neat row
                UmbralWispEntity wisp = ModEntities.UMBRAL_WISP.get().create(level);
                HollowHuskEntity husk = ModEntities.HOLLOW_HUSK.get().create(level);
                HollowHuskEntity huskArcher = ModEntities.HOLLOW_HUSK.get().create(level);
                HollowMysticEntity mystic = ModEntities.HOLLOW_MYSTIC.get().create(level);
                EclipseWardenEntity warden = ModEntities.ECLIPSE_WARDEN.get().create(level);
                if (wisp != null) {
                    wisp.setNoAi(true);
                    wisp.moveTo(totemOrigin.getX() - 2.3, totemOrigin.getY() + 1.0, totemOrigin.getZ() + 4.6, 180.0F, 0.0F);
                    wisp.setYHeadRot(180.0F);
                    level.addFreshEntity(wisp);
                }
                if (husk != null) {
                    husk.setNoAi(true);
                    husk.applyUpgradeTiers(2, 2, 2, true);
                    husk.moveTo(totemOrigin.getX() - 0.8, totemOrigin.getY(), totemOrigin.getZ() + 4.2, 180.0F, 0.0F);
                    husk.setYHeadRot(180.0F);
                    level.addFreshEntity(husk);
                }
                if (huskArcher != null) {
                    huskArcher.setNoAi(true);
                    huskArcher.applyUpgradeTiers(3, 3, 3, true);
                    huskArcher.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                    huskArcher.moveTo(totemOrigin.getX() + 0.6, totemOrigin.getY(), totemOrigin.getZ() + 4.6, 180.0F, 0.0F);
                    huskArcher.setYHeadRot(180.0F);
                    level.addFreshEntity(huskArcher);
                }
                if (mystic != null) {
                    mystic.setNoAi(true);
                    mystic.initSpawnLoadout(level, 2.0F, false);
                    mystic.moveTo(totemOrigin.getX() + 2.0, totemOrigin.getY(), totemOrigin.getZ() + 4.2, 180.0F, 0.0F);
                    mystic.setYHeadRot(180.0F);
                    level.addFreshEntity(mystic);
                }
                if (warden != null) {
                    warden.setNoAi(true);
                    warden.moveTo(totemOrigin.getX() + 3.6, totemOrigin.getY(), totemOrigin.getZ() + 4.8, 180.0F, 0.0F);
                    warden.setYHeadRot(180.0F);
                    level.addFreshEntity(warden);
                    wardenUuid = warden.getUUID();
                }
                assertTrue("All Umbral enemy tiers spawned", wisp != null && husk != null && huskArcher != null && mystic != null && warden != null);

                // Position player cleanly clear of the Totem, framing the full enemy lineup & Eclipse Warden
                teleportLookAt(player,
                        new Vec3(totemOrigin.getX() + 1.8, totemOrigin.getY() + 0.1, totemOrigin.getZ() + 0.8),
                        new Vec3(totemOrigin.getX() + 1.6, totemOrigin.getY() + 1.35, totemOrigin.getZ() + 4.6));

                phase = 1;
                delay = 14;
            }
            case 1 -> {
                pendingScreenshot = "ss_story_01_enemies.png";
                phase = 1001;
                delay = 8;
            }
            case 1001 -> {
                // Close-up pose check: Warden CLEAVE_STRIKE (two-handed horizontal sweep + blade edge + trail)
                if (wardenUuid != null && level.getEntity(wardenUuid) instanceof EclipseWardenEntity w) {
                    w.forceActionStateForVerifier(EclipseWardenLogic.ActionState.CLEAVE_STRIKE, 4, true);
                    teleportLookAt(player,
                            new Vec3(w.getX() - 2.6, w.getY() + 1.5, w.getZ() - 3.6),
                            new Vec3(w.getX(), w.getY() + 1.2, w.getZ()));
                }
                phase = 1002;
                delay = 8;
            }
            case 1002 -> {
                pendingScreenshot = "ss_story_01a_warden_cleave.png";
                phase = 1003;
                delay = 6;
            }
            case 1003 -> {
                // Close-up pose check: Warden RIFT_SLAM_STRIKE (overhead slam down + grounded lunge)
                if (wardenUuid != null && level.getEntity(wardenUuid) instanceof EclipseWardenEntity w) {
                    w.forceActionStateForVerifier(EclipseWardenLogic.ActionState.RIFT_SLAM_STRIKE, 5, true);
                    teleportLookAt(player,
                            new Vec3(w.getX() + 3.2, w.getY() + 1.3, w.getZ() - 2.8),
                            new Vec3(w.getX(), w.getY() + 1.1, w.getZ()));
                }
                phase = 1004;
                delay = 8;
            }
            case 1004 -> {
                pendingScreenshot = "ss_story_01a2_warden_slam.png";
                phase = 101;
                delay = 6;
            }
            case 101 -> {
                // Trigger Eclipse Warden Rift Slam (Cracked Rift Stone + Amethyst Crystals)
                if (wardenUuid != null && level.getEntity(wardenUuid) instanceof EclipseWardenEntity w) {
                    w.forceActionStateForVerifier(EclipseWardenLogic.ActionState.RIFT_SLAM_RECOVERY, 2, true);
                    int crystals = w.executeRiftSlam(level);
                    int crackedCount = countCrackedRiftStoneNear(level, w.blockPosition(), 6);
                    assertTrue("Warden Rift Slam cracked stone (" + crackedCount + ") and spawned crystals (" + crystals + ")",
                            crackedCount > 0 && crystals == 3);
                    teleportLookAt(player,
                            new Vec3(w.getX() + 3.6, w.getY() + 1.6, w.getZ() - 5.2),
                            new Vec3(w.getX(), w.getY() + 0.75, w.getZ() - 1.4));
                }
                phase = 102;
                delay = 36;
            }
            case 102 -> {
                pendingScreenshot = "ss_story_01b_warden_rift.png";
                phase = 103;
                delay = 78;
            }
            case 103 -> {
                if (wardenUuid != null && level.getEntity(wardenUuid) instanceof EclipseWardenEntity w) {
                    int remainingCracked = countCrackedRiftStoneNear(level, w.blockPosition(), 6);
                    int remainingCrystals = level.getEntitiesOfClass(
                            AmethystCrystalEntity.class, w.getBoundingBox().inflate(8.0)).size();
                    assertTrue("Cracked Rift Stone closed/restored & crystals detonated",
                            remainingCracked == 0 && remainingCrystals == 0);

                    // Second slam: disarm all crystals early to verify Crystal Resonance Stagger
                    w.executeRiftSlam(level);
                    List<AmethystCrystalEntity> waveCrystals = level.getEntitiesOfClass(
                            AmethystCrystalEntity.class, w.getBoundingBox().inflate(8.0));
                    for (AmethystCrystalEntity c : waveCrystals) {
                        c.hurt(level.damageSources().playerAttack(player), 100.0F);
                    }
                    assertTrue("Disarming all crystals staggered Eclipse Warden",
                            w.getActionState() == EclipseWardenLogic.ActionState.STAGGERED);
                }
                phase = 2;
                delay = 10;
            }
            case 2 -> {
                // Summon Aria now (after enemy screenshot)
                SettlementSavedData data = SettlementSavedData.get(server);
                PlayerSettlement settlement = data.getOrCreate(player.getUUID());
                TotemRitualService.summonNamedEarthling(level, player, totemOrigin, "Aria");
                EarthlingRecord first = settlement.getEarthlings().stream().findFirst().orElse(null);
                assertTrue("Earthling summoned", first != null);
                if (first != null) {
                    earthlingId = first.getEarthlingId();
                }

                // Stage 2: Open Void Crack & Void Citadel 160 blocks away (with 10s cracking ritual)
                riftBase = totemOrigin.offset(160, 0, 0);
                // Ensure clear air above riftBase for VoidCrackValidator (80+ headroom, 45-wide citadel)
                // Ground pad only beneath the crater (dx, dz in [-12, 12]); clear any stale blocks under staircase/citadel!
                for (int dx = -24; dx <= 24; dx++) {
                    for (int dz = -12; dz <= 85; dz++) {
                        if (Math.abs(dx) <= 12 && Math.abs(dz) <= 12) {
                            level.setBlockAndUpdate(riftBase.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                            level.setBlockAndUpdate(riftBase.offset(dx, -2, dz), Blocks.STONE.defaultBlockState());
                            level.setBlockAndUpdate(riftBase.offset(dx, -3, dz), Blocks.STONE.defaultBlockState());
                        } else {
                            for (int dy = -3; dy <= -1; dy++) {
                                BlockPos low = riftBase.offset(dx, dy, dz);
                                if (!level.getBlockState(low).isAir()) {
                                    level.setBlockAndUpdate(low, Blocks.AIR.defaultBlockState());
                                }
                            }
                        }
                        for (int dy = 0; dy <= 86; dy++) {
                            BlockPos p = riftBase.offset(dx, dy, dz);
                            if (!level.getBlockState(p).isAir()) {
                                level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                            }
                        }
                    }
                }

                String dimStr = level.dimension().location().toString();
                BlockPos nearPos = totemOrigin.offset(20, 0, 0);
                VoidCrackValidator.ValidationResult nearCheck = VoidCrackValidator.validatePlacement(
                        true, nearPos.getY(), level.getMaxBuildHeight(),
                        settlement, dimStr, nearPos);
                assertTrue("VoidCrackValidator rejects near totem",
                        nearCheck.kind() == VoidCrackValidator.ResultKind.TOO_CLOSE_TO_TOTEM);

                VoidCrackValidator.ValidationResult validCheck = VoidCrackValidator.validatePlacement(
                        level.canSeeSky(riftBase), riftBase.getY(), level.getMaxBuildHeight(),
                        settlement, dimStr, riftBase);
                assertTrue("VoidCrackValidator accepts 160 blocks away: " + validCheck.kind(),
                        validCheck.kind() == VoidCrackValidator.ResultKind.OK);

                palacePlan = VoidPalaceGenerator.startVoidCrackRitual(level, player, riftBase, Direction.SOUTH);
                assertTrue("Void Crack 10s cracking ritual started", palacePlan != null);

                // Frame ground crater + rising stairs + cracking sky-rift mid-ritual (~5.7s) from midair
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                teleportLookAt(player,
                        new Vec3(riftBase.getX() - 16.0, riftBase.getY() + 14.0, riftBase.getZ() - 16.0),
                        new Vec3(riftBase.getX() + 0.5, riftBase.getY() + 34.0, riftBase.getZ() + 48.0));
                phase = 201;
                delay = 115;
            }
            case 201 -> {
                pendingScreenshot = "ss_story_02a_void_cracking.png";
                phase = 202;
                delay = 95;
            }
            case 202 -> {
                assertTrue("Citadel completed & chronicle recorded after 10s ritual",
                        settlementRecorded(server, player)
                                && VoidPalaceSavedData.get(server).getActivePalaces().stream()
                                .allMatch(VoidPalaceSavedData.ActivePalace::isRitualComplete));
                // Frame completed crater, grand 6-wide staircase, floating Grand Citadel, and parallax sky-rift
                teleportLookAt(player,
                        new Vec3(riftBase.getX() - 28.0, riftBase.getY() + 18.0, riftBase.getZ() - 12.0),
                        new Vec3(riftBase.getX() + 0.5, riftBase.getY() + 38.0, riftBase.getZ() + 56.0));
                phase = 3;
                delay = 24;
            }
            case 3 -> {
                pendingScreenshot = "ss_story_02_palace_exterior.png";
                phase = 4;
                delay = 8;
            }
            case 4 -> {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
                // Stage 3: Inside Void Palace looking at dormant Void Weaver; entering triggers 3s Awakening
                BlockPos bossPos = palacePlan.bossSpawnPos();
                List<VoidWeaverEntity> bosses = level.getEntitiesOfClass(
                        VoidWeaverEntity.class, new AABB(bossPos).inflate(16.0));
                assertTrue("VoidWeaverEntity spawned in Palace", !bosses.isEmpty());
                if (!bosses.isEmpty()) {
                    VoidWeaverEntity boss = bosses.get(0);
                    bossUuid = boss.getUUID();
                    assertTrue("VoidWeaver starts in WAITING phase",
                            boss.getCurrentPhase() == VoidWeaverPhaseLogic.Phase.WAITING);
                }

                // Stand inside Palace entrance facing Void Weaver head-on (triggers Awakening sequence)
                Direction towardEntrance = palacePlan.forward().getOpposite();
                BlockPos viewPos = bossPos.relative(towardEntrance, 8);
                teleportLookAt(player,
                        new Vec3(viewPos.getX() + 0.5, bossPos.getY() - 0.5, viewPos.getZ() + 0.5),
                        new Vec3(bossPos.getX() + 0.5, bossPos.getY() + 2.0, bossPos.getZ() + 0.5));
                phase = 5;
                delay = 36;
            }
            case 5 -> {
                VoidWeaverEntity boss = findBoss(level);
                assertTrue("Void Weaver entered AWAKENING sequence",
                        boss != null && (boss.getAwakenTicks() > 0
                                || boss.getCurrentPhase() == VoidWeaverPhaseLogic.Phase.PHASE_1_THREADS_OF_DUSK));
                if (boss != null) {
                    Direction towardEntrance = palacePlan.forward().getOpposite();
                    Vec3 bPos = boss.position();
                    Vec3 cam = bPos.add(towardEntrance.getStepX() * 7.8, -1.2, towardEntrance.getStepZ() * 7.8);
                    teleportLookAt(player, cam, bPos.add(0.0, 2.0, 0.0));
                }
                pendingScreenshot = "ss_story_03_boss_awakening.png";
                phase = 51;
                delay = 42;
            }
            case 51 -> {
                // Wait for Awakening roar climax to finish before combat damage assertions
                VoidWeaverEntity boss = findBoss(level);
                if (boss != null && boss.getAwakenTicks() > 0) {
                    delay = 12;
                    return;
                }
                assertTrue("Void Weaver completed AWAKENING sequence", boss != null && boss.getAwakenTicks() == 0);
                phase = 6;
                delay = 4;
            }
            case 6 -> {
                // Stage 4a: Approach & trigger Void Weaver Crack Portal hide phase
                VoidWeaverEntity boss = findBoss(level);
                assertTrue("Boss found for combat", boss != null);
                if (boss != null) {
                    BlockPos bp = boss.blockPosition();
                    // Hurt boss to 50% -> enters Crack Portal Hide Phase
                    boss.invulnerableTime = 0;
                    boss.hurt(level.damageSources().playerAttack(player), boss.getMaxHealth() * 0.50F);
                    assertTrue("Void Weaver hid in Crack Portals at <=85% HP", boss.isHiddenInCracks());
                    List<VoidCrackPortalEntity> portals1 = level.getEntitiesOfClass(
                            VoidCrackPortalEntity.class, new AABB(bp).inflate(24.0));
                    assertTrue("Void Crack Portals spawned", !portals1.isEmpty());
                    if (!portals1.isEmpty()) {
                        VoidCrackPortalEntity p = portals1.get(0);
                        Vec3 pPos = p.position().add(0.0, 1.45, 0.0);
                        Vec3 dirToCenter = new Vec3(bp.getX() + 0.5 - pPos.x, 0.0, bp.getZ() + 0.5 - pPos.z);
                        if (dirToCenter.lengthSqr() < 1.0E-3) dirToCenter = new Vec3(0, 0, -1);
                        Vec3 cam = pPos.add(dirToCenter.normalize().scale(5.4)).add(0.0, 0.55, 0.0);
                        teleportLookAt(player, cam, pPos);
                    }
                }
                phase = 61;
                delay = 22;
            }
            case 61 -> {
                pendingScreenshot = "ss_story_03b_crack_portal.png";
                phase = 62;
                delay = 8;
            }
            case 62 -> {
                // Stage 4b: Verify core deflection & shatter orbiting Void Seals -> boss returns
                VoidWeaverEntity boss = findBoss(level);
                if (boss != null) {
                    BlockPos bp = boss.blockPosition();
                    List<VoidCrackPortalEntity> portals1 = level.getEntitiesOfClass(
                            VoidCrackPortalEntity.class, new AABB(bp).inflate(24.0));
                    for (VoidCrackPortalEntity portal : portals1) {
                        for (int s = 0; s < VoidWeaverPhaseLogic.CRACK_PORTAL_SEAL_COUNT; s++) {
                            portal.shatterSeal(s, level.damageSources().playerAttack(player));
                        }
                        portal.forceCollapseInstantForDebug(level);
                    }
                    assertTrue("Void Weaver returned after closing portals", !boss.isHiddenInCracks());

                    // Clear i-frames and hurt to 20% -> Phase 3, close portals so boss triggers Phase 3 transition roar
                    boss.invulnerableTime = 0;
                    boss.hurt(level.damageSources().playerAttack(player), boss.getMaxHealth() * 0.30F);
                    for (VoidCrackPortalEntity portal : level.getEntitiesOfClass(
                            VoidCrackPortalEntity.class, new AABB(bp).inflate(24.0))) {
                        portal.forceCollapseInstantForDebug(level);
                    }
                    Direction towardEntrance = palacePlan.forward().getOpposite();
                    Vec3 bPos = boss.position();
                    Vec3 cam = bPos.add(towardEntrance.getStepX() * 8.2, -0.6, towardEntrance.getStepZ() * 8.2);
                    teleportLookAt(player, cam, bPos.add(0.0, 1.8, 0.0));
                }
                phase = 7;
                delay = 14;
            }
            case 7 -> {
                VoidWeaverEntity boss = findBoss(level);
                assertTrue("Boss transitioned to Phase 3",
                        boss != null && boss.getCurrentPhase() == VoidWeaverPhaseLogic.Phase.PHASE_3_ECLIPSE_ABYSS);
                if (boss != null) {
                    Direction towardEntrance = palacePlan.forward().getOpposite();
                    Vec3 bPos = boss.position();
                    Vec3 cam = bPos.add(towardEntrance.getStepX() * 7.8, -0.4, towardEntrance.getStepZ() * 7.8);
                    teleportLookAt(player, cam, bPos.add(0.0, 1.8, 0.0));
                }
                pendingScreenshot = "ss_story_04_boss_combat.png";
                phase = 71;
                delay = 36;
            }
            case 71 -> {
                // Wait for any active Phase 3 transition roar to finish before lethal strike
                VoidWeaverEntity boss = findBoss(level);
                if (boss != null && boss.getTransitionTicks() > 0) {
                    delay = 12;
                    return;
                }
                phase = 8;
                delay = 4;
            }
            case 8 -> {
                // Stage 5a: Defeat Void Weaver -> triggers 4s Ender-Dragon-style death disintegration beams
                VoidWeaverEntity boss = findBoss(level);
                if (boss != null) {
                    for (VoidCrackPortalEntity portal : level.getEntitiesOfClass(
                            VoidCrackPortalEntity.class, new AABB(boss.blockPosition()).inflate(28.0))) {
                        portal.forceCollapseInstantForDebug(level);
                    }
                    boss.invulnerableTime = 0;
                    boss.hurt(level.damageSources().playerAttack(player), boss.getMaxHealth() + 100.0F);
                    Direction towardEntrance = palacePlan.forward().getOpposite();
                    Vec3 bPos = boss.position();
                    Vec3 cam = bPos.add(towardEntrance.getStepX() * 8.8, -0.2, towardEntrance.getStepZ() * 8.8);
                    teleportLookAt(player, cam, bPos.add(0.0, 2.2, 0.0));
                }
                phase = 81;
                delay = 50;
            }
            case 81 -> {
                VoidWeaverEntity boss = findBoss(level);
                assertTrue("Boss playing Ender-Dragon-style death beams",
                        boss != null && boss.isDeadOrDying() && boss.getDeathSequenceTicks() > 0);
                if (boss != null) {
                    Direction towardEntrance = palacePlan.forward().getOpposite();
                    Vec3 bPos = boss.position();
                    Vec3 cam = bPos.add(towardEntrance.getStepX() * 8.8, -0.2, towardEntrance.getStepZ() * 8.8);
                    teleportLookAt(player, cam, bPos.add(0.0, 2.0, 0.0));
                }
                pendingScreenshot = "ss_story_04b_boss_death_beams.png";
                phase = 9;
                delay = 46;
            }
            case 9 -> {
                BlockPos bossPos = palacePlan.bossSpawnPos();
                List<ItemEntity> drops = level.getEntitiesOfClass(
                        ItemEntity.class,
                        new AABB(bossPos).inflate(14.0),
                        e -> e.getItem().is(ModItems.HEARTH_CORE.get()));
                assertTrue("Void Weaver dropped Hearth Core", !drops.isEmpty());

                SettlementSavedData data = SettlementSavedData.get(server);
                PlayerSettlement settlement = data.getOrCreate(player.getUUID());
                assertTrue("CH6 unlocked after boss defeat",
                        settlement.getChronicle().isUnlocked(ChronicleProgress.Chapter.CH6_HEART_OF_THE_WEAVER));

                boolean hasDissolve = VoidPalaceSavedData.get(server).getActivePalaces().stream()
                        .anyMatch(VoidPalaceSavedData.ActivePalace::isDissolving);
                assertTrue("Void Palace dissolution scheduled", hasDissolve);

                pendingScreenshot = "ss_story_05_boss_defeat.png";
                phase = 10;
                delay = 8;
            }
            case 10 -> {
                // Stage 6: Return to Totem, open Totem UI Infuse Tab (Pre-Awakening)
                teleportLookAt(player,
                        new Vec3(totemOrigin.getX() + 0.5, totemOrigin.getY(), totemOrigin.getZ() - 2.5),
                        new Vec3(totemOrigin.getX() + 0.5, totemOrigin.getY() + 0.5, totemOrigin.getZ() + 0.5));
                player.getInventory().add(new ItemStack(ModItems.HEARTH_CORE.get(), 4));
                player.getInventory().add(new ItemStack(Items.AMETHYST_SHARD, 64));
                player.getInventory().add(new ItemStack(Items.GOLD_INGOT, 16));
                player.getInventory().add(new ItemStack(Items.DIAMOND, 16));
                player.getInventory().add(new ItemStack(Items.NETHERITE_SCRAP, 4));

                SettlementSavedData data = SettlementSavedData.get(server);
                PlayerSettlement settlement = data.getOrCreate(player.getUUID());
                PacketDistributor.sendToPlayer(player,
                        new S2COpenTotemScreenPacket(totemOrigin, settlement.toNbt()));
                phase = 11;
                delay = 6;
            }
            case 11 -> {
                openInfuseTabNow = true;
                phase = 12;
                delay = 6;
            }
            case 12 -> {
                pendingScreenshot = "ss_story_06_totem_infuse_pre.png";
                phase = 13;
                delay = 6;
            }
            case 13 -> {
                // Stage 7: Awaken Totem + Tier 5 Awakened Infusion
                TotemRitualService.awakenTotemWithHearthCore(level, player, totemOrigin);
                SettlementSavedData data = SettlementSavedData.get(server);
                PlayerSettlement settlement = data.getOrCreate(player.getUUID());
                assertTrue("Totem awakened (CH7 unlocked)",
                        settlement.isTotemAwakened()
                                && settlement.getChronicle().isUnlocked(ChronicleProgress.Chapter.CH7_INNER_HEARTH));

                if (earthlingId != null) {
                    for (int t = 0; t < 5; t++) {
                        TotemRitualService.infuseTrack(level, player, totemOrigin, earthlingId, InfusionTrack.VITALITY);
                    }
                    EarthlingRecord rec = settlement.getEarthling(earthlingId);
                    assertTrue("Earthling reached Tier 5 Awakened Vitality",
                            rec != null && rec.getTierForTrack(InfusionTrack.VITALITY) == 5);
                }

                RuneStoneItem.syncSettlementSnapshot(player);
                PacketDistributor.sendToPlayer(player,
                        new S2COpenTotemScreenPacket(totemOrigin, settlement.toNbt()));
                phase = 14;
                delay = 6;
            }
            case 14 -> {
                openInfuseTabNow = true;
                phase = 15;
                delay = 6;
            }
            case 15 -> {
                pendingScreenshot = "ss_story_07_totem_awakened.png";
                phase = 16;
                delay = 6;
            }
            case 16 -> {
                // Stage 8: Open Chronicle UI with all 7 chapters
                openChronicleNow = true;
                phase = 17;
                delay = 8;
            }
            case 17 -> {
                pendingScreenshot = "ss_story_08_chronicle_ui.png";
                phase = 18;
                delay = 8;
            }
            case 18 -> {
                closeScreenNow = true;
                finished = true;
            }
        }
    }

    private static int countCrackedRiftStoneNear(ServerLevel level, BlockPos center, int radius) {
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (level.getBlockState(center.offset(dx, dy, dz)).getBlock() instanceof CrackedRiftStoneBlock) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static boolean settlementRecorded(MinecraftServer server, ServerPlayer player) {
        PlayerSettlement s = SettlementSavedData.get(server).getOrCreate(player.getUUID());
        return s.getChronicle().getVoidCracksOpened() >= 1;
    }

    private static VoidWeaverEntity findBoss(ServerLevel level) {
        if (bossUuid != null && level.getEntity(bossUuid) instanceof VoidWeaverEntity bw) {
            return bw;
        }
        return null;
    }

    private static void teleportLookAt(ServerPlayer player, Vec3 from, Vec3 target) {
        double dx = target.x - from.x;
        double dy = target.y - (from.y + player.getEyeHeight());
        double dz = target.z - from.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) (Math.toDegrees(-Math.atan2(dy, horiz)));
        player.teleportTo(player.serverLevel(), from.x, from.y, from.z, yaw, pitch);
    }

    private static void assertTrue(String label, boolean cond) {
        if (cond) {
            passed++;
            LOGGER.info("PASS: {}", label);
        } else {
            failed++;
            LOGGER.error("FAIL: {}", label);
        }
    }
}
