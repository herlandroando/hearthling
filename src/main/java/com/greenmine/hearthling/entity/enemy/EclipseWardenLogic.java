package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.block.CrackedRiftStoneBlock;
import com.greenmine.hearthling.block.HearthlingTotemBlock;
import com.greenmine.hearthling.block.MineShaftGateBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Pure-logic planner and math helpers for the Eclipse Warden Tier 3 Mini-Boss:
 * Rift Slam (Cracked Rift Stone), Amethyst Crystal waves, Exploded Shard bursts,
 * Halberd Seismic Cleave, Crescent Ring Shard Volley, and Phase 2 Eclipse Overdrive.
 */
public final class EclipseWardenLogic {
    public static final double WARDEN_MAX_HEALTH = 140.0D;
    public static final double WARDEN_ARMOR = 8.0D;
    public static final double WARDEN_BASE_MELEE_DAMAGE = 8.5D;
    public static final float WARDEN_OVERDRIVE_THRESHOLD = 0.50F;
    public static final int WARDEN_STAGGER_TICKS = 50;
    public static final float WARDEN_STAGGER_DAMAGE_MULT = 1.25F;
    public static final float WARDEN_STAGGER_RESONANCE_DAMAGE = 12.0F;

    public static final int RIFT_DURATION_NORMAL_TICKS = 100;
    public static final int RIFT_DURATION_OVERDRIVE_TICKS = 80;
    public static final float CRYSTAL_MAX_HEALTH = 10.0F;
    public static final int CRYSTAL_BURST_SHARD_COUNT = 6;
    public static final double CRYSTAL_BURST_SHARD_SPEED = 0.85D;
    public static final double CRYSTAL_BURST_AOE_RADIUS = 2.6D;
    public static final float CRYSTAL_BURST_AOE_DAMAGE = 4.5F;
    public static final float CRYSTAL_BURST_SHARD_DAMAGE = 4.5F;

    public static final int CLEAVE_WINDUP_TICKS = 18;
    public static final int CLEAVE_STRIKE_TICKS = 6;
    public static final int CLEAVE_RECOVERY_TICKS = 10;

    public static final int RIFT_SLAM_WINDUP_TICKS = 18;
    public static final int RIFT_SLAM_STRIKE_TICKS = 5;
    public static final int RIFT_SLAM_RECOVERY_TICKS = 16;

    public static final int VOLLEY_WINDUP_TICKS = 12;
    public static final int VOLLEY_RECOVERY_TICKS = 8;

    public static final int MELEE_SWEEP_WINDUP_TICKS = 8;
    public static final int MELEE_SWEEP_STRIKE_TICKS = 5;
    public static final int MELEE_SWEEP_RECOVERY_TICKS = 7;

    public static final int MELEE_BACKHAND_WINDUP_TICKS = 8;
    public static final int MELEE_BACKHAND_STRIKE_TICKS = 5;
    public static final int MELEE_BACKHAND_RECOVERY_TICKS = 7;

    public static final int MELEE_THRUST_WINDUP_TICKS = 7;
    public static final int MELEE_THRUST_STRIKE_TICKS = 5;
    public static final int MELEE_THRUST_RECOVERY_TICKS = 8;

    public static final double CLEAVE_RANGE = 4.0D;
    public static final float CLEAVE_DAMAGE = 10.5F;
    public static final float SHARD_VOLLEY_DAMAGE = 4.5F;
    public static final double VOLLEY_MIN_DIST_SQ = 4.8D * 4.8D;
    public static final double VOLLEY_MAX_DIST_SQ = 22.0D * 22.0D;
    public static final double RIFT_SLAM_MAX_DIST_SQ = 12.0D * 12.0D;

    public static final double HALBERD_FRAGMENT_BASE_DROP_CHANCE = 0.07D;
    public static final double HALBERD_FRAGMENT_LOOTING_BONUS_PER_LEVEL = 0.03D;

    private static final Set<String> PROTECTED_BLOCK_IDS = Set.of(
            "minecraft:bedrock",
            "minecraft:obsidian",
            "minecraft:crying_obsidian",
            "minecraft:reinforced_deepslate",
            "minecraft:barrier",
            "minecraft:end_portal_frame",
            "minecraft:end_portal",
            "minecraft:nether_portal",
            "minecraft:command_block",
            "minecraft:chain_command_block",
            "minecraft:repeating_command_block",
            "minecraft:spawner"
    );

    public enum ActionState {
        IDLE,
        CLEAVE_WINDUP,
        CLEAVE_STRIKE,
        CLEAVE_RECOVERY,
        RIFT_SLAM_WINDUP,
        RIFT_SLAM_STRIKE,
        RIFT_SLAM_RECOVERY,
        VOLLEY_WINDUP,
        VOLLEY_RECOVERY,
        MELEE_SWEEP_WINDUP,
        MELEE_SWEEP_STRIKE,
        MELEE_SWEEP_RECOVERY,
        MELEE_BACKHAND_WINDUP,
        MELEE_BACKHAND_STRIKE,
        MELEE_BACKHAND_RECOVERY,
        MELEE_THRUST_WINDUP,
        MELEE_THRUST_STRIKE,
        MELEE_THRUST_RECOVERY,
        STAGGERED
    }

    public enum WardenSkill {
        NONE,
        RIFT_SLAM,
        SEISMIC_CLEAVE,
        SHARD_VOLLEY,
        SHADOW_VEIL
    }

    private EclipseWardenLogic() {}

    /**
     * Maps remaining rift countdown ticks to visual crack stage {@code 0..3},
     * where {@code 0} is freshly cracked and {@code 3} is critical / about to seal & explode.
     */
    public static int computeCrackStage(int remainingTicks, int totalTicks) {
        if (totalTicks <= 0) return 3;
        float elapsedFrac = 1.0F - (Math.max(0, Math.min(totalTicks, remainingTicks)) / (float) totalTicks);
        if (elapsedFrac >= 0.75F) return 3;
        if (elapsedFrac >= 0.50F) return 2;
        if (elapsedFrac >= 0.25F) return 1;
        return 0;
    }

    /**
     * Pure predicate deciding whether a ground block may be temporarily transformed
     * into {@link CrackedRiftStoneBlock} and later restored.
     */
    public static boolean isCrackableGroundBlock(
            String blockId,
            boolean isAir,
            boolean hasFluid,
            boolean hasBlockEntity,
            boolean hasCollision,
            float destroySpeed
    ) {
        if (blockId == null || blockId.isEmpty() || isAir || hasFluid || hasBlockEntity || !hasCollision) {
            return false;
        }
        if (destroySpeed < 0.0F) {
            return false;
        }
        if (PROTECTED_BLOCK_IDS.contains(blockId)) {
            return false;
        }
        return !blockId.startsWith("hearthling:");
    }

    /**
     * Live {@link BlockState} overload excluding settlement blocks, block entities, fluids, and unbreakable blocks.
     */
    public static boolean isCrackableGroundBlock(BlockState state, boolean hasBlockEntity) {
        if (state == null || state.isAir() || hasBlockEntity || !state.getFluidState().isEmpty()) {
            return false;
        }
        Block block = state.getBlock();
        if (block instanceof HearthlingTotemBlock
                || block instanceof BrightTorchBlock
                || block instanceof MineShaftGateBlock
                || block instanceof CrackedRiftStoneBlock
                || block instanceof ChestBlock) {
            return false;
        }
        if (state.is(Blocks.BEDROCK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.REINFORCED_DEEPSLATE)) {
            return false;
        }
        String id = BuiltInRegistries.BLOCK.getKey(block).toString();
        boolean hasCollision = !state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        return isCrackableGroundBlock(id, state.isAir(), !state.getFluidState().isEmpty(), hasBlockEntity, hasCollision, block.defaultDestroyTime());
    }

    /**
     * Returns relative horizontal fissure offsets around the Rift Slam center.
     * Phase 1 produces 7 tiles (3 crystal anchors); Phase 2 Overdrive produces 11 tiles (5 crystal anchors).
     */
    public static List<BlockPos> planFissureOffsets(boolean overdrive) {
        List<BlockPos> offsets = new ArrayList<>(overdrive ? 11 : 7);
        offsets.add(new BlockPos(0, 0, 0));
        offsets.add(new BlockPos(2, 0, 0));
        offsets.add(new BlockPos(-2, 0, 0));
        offsets.add(new BlockPos(0, 0, 2));
        offsets.add(new BlockPos(0, 0, -2));
        offsets.add(new BlockPos(1, 0, 1));
        offsets.add(new BlockPos(-1, 0, -1));
        if (overdrive) {
            offsets.add(new BlockPos(3, 0, -1));
            offsets.add(new BlockPos(-3, 0, 1));
            offsets.add(new BlockPos(1, 0, -3));
            offsets.add(new BlockPos(-1, 0, 3));
        }
        return offsets;
    }

    /**
     * Picks well-spaced indices from the fissure list to erupt Amethyst Crystal spires.
     */
    public static List<Integer> selectCrystalIndices(int fissureCount, boolean overdrive) {
        int desired = overdrive ? 5 : 3;
        int count = Math.min(fissureCount, desired);
        List<Integer> indices = new ArrayList<>(count);
        if (count <= 0) return indices;
        if (count == 1) {
            indices.add(0);
            return indices;
        }
        // Always include spread-out anchors (skipping center 0 if enough outer tiles exist)
        int start = fissureCount > count ? 1 : 0;
        int span = fissureCount - start;
        for (int i = 0; i < count; i++) {
            int idx = start + ((i * span) / count);
            if (!indices.contains(idx)) {
                indices.add(idx);
            }
        }
        for (int idx = 0; idx < fissureCount && indices.size() < count; idx++) {
            if (!indices.contains(idx)) {
                indices.add(idx);
            }
        }
        return indices;
    }

    /**
     * Computes evenly distributed 360-degree radial shard burst velocity vectors with upward loft.
     */
    public static List<double[]> computeRadialShardVelocities(int count, double horizontalSpeed, double upwardY) {
        List<double[]> out = new ArrayList<>(Math.max(0, count));
        if (count <= 0) return out;
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0D * i) / count;
            out.add(new double[]{
                    Math.cos(angle) * horizontalSpeed,
                    upwardY,
                    Math.sin(angle) * horizontalSpeed
            });
        }
        return out;
    }

    /**
     * Computes aimed fan-spread projectile velocities for the Crescent Ring Shard Volley.
     */
    public static List<double[]> computeFanVolleyVelocities(
            double dx,
            double dy,
            double dz,
            int count,
            float totalSpreadRadians,
            double speed
    ) {
        List<double[]> out = new ArrayList<>(Math.max(0, count));
        if (count <= 0 || speed <= 0.0D) return out;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double ux = len > 1.0E-5D ? dx / len : 0.0D;
        double uy = len > 1.0E-5D ? dy / len : 0.0D;
        double uz = len > 1.0E-5D ? dz / len : 1.0D;

        for (int i = 0; i < count; i++) {
            float t = (count == 1) ? 0.0F : ((float) i / (count - 1)) - 0.5F;
            double yawOffset = t * totalSpreadRadians;
            double cos = Math.cos(yawOffset);
            double sin = Math.sin(yawOffset);
            double rx = ux * cos - uz * sin;
            double rz = ux * sin + uz * cos;
            out.add(new double[]{rx * speed, uy * speed, rz * speed});
        }
        return out;
    }

    /**
     * Deterministic skill priority selector for the Eclipse Warden mini-boss.
     */
    public static WardenSkill selectNextSkill(
            ActionState currentAction,
            boolean hasTarget,
            double targetDistSq,
            boolean hasLineOfSight,
            int riftSlamCd,
            int cleaveCd,
            int volleyCd,
            int veilCd,
            boolean veilActive,
            boolean hasActiveCrystalWave
    ) {
        if (currentAction != ActionState.IDLE || !hasTarget) {
            return WardenSkill.NONE;
        }
        if (riftSlamCd <= 0 && !hasActiveCrystalWave && targetDistSq <= RIFT_SLAM_MAX_DIST_SQ) {
            return WardenSkill.RIFT_SLAM;
        }
        if (cleaveCd <= 0 && targetDistSq <= CLEAVE_RANGE * CLEAVE_RANGE && hasLineOfSight) {
            return WardenSkill.SEISMIC_CLEAVE;
        }
        if (volleyCd <= 0 && hasLineOfSight && targetDistSq >= VOLLEY_MIN_DIST_SQ && targetDistSq <= VOLLEY_MAX_DIST_SQ) {
            return WardenSkill.SHARD_VOLLEY;
        }
        if (UmbralEnemyLogic.shouldCastShadowVeil(veilCd, veilActive, targetDistSq)) {
            return WardenSkill.SHADOW_VEIL;
        }
        return WardenSkill.NONE;
    }

    /**
     * Returns duration in ticks for an action state, with slightly faster strike/recovery cadence in Overdrive.
     */
    public static int getStateDurationTicks(ActionState state, boolean overdrive) {
        int base = switch (state) {
            case CLEAVE_WINDUP -> CLEAVE_WINDUP_TICKS;
            case CLEAVE_STRIKE -> CLEAVE_STRIKE_TICKS;
            case CLEAVE_RECOVERY -> CLEAVE_RECOVERY_TICKS;
            case RIFT_SLAM_WINDUP -> RIFT_SLAM_WINDUP_TICKS;
            case RIFT_SLAM_STRIKE -> RIFT_SLAM_STRIKE_TICKS;
            case RIFT_SLAM_RECOVERY -> RIFT_SLAM_RECOVERY_TICKS;
            case VOLLEY_WINDUP -> VOLLEY_WINDUP_TICKS;
            case VOLLEY_RECOVERY -> VOLLEY_RECOVERY_TICKS;
            case MELEE_SWEEP_WINDUP -> MELEE_SWEEP_WINDUP_TICKS;
            case MELEE_SWEEP_STRIKE -> MELEE_SWEEP_STRIKE_TICKS;
            case MELEE_SWEEP_RECOVERY -> MELEE_SWEEP_RECOVERY_TICKS;
            case MELEE_BACKHAND_WINDUP -> MELEE_BACKHAND_WINDUP_TICKS;
            case MELEE_BACKHAND_STRIKE -> MELEE_BACKHAND_STRIKE_TICKS;
            case MELEE_BACKHAND_RECOVERY -> MELEE_BACKHAND_RECOVERY_TICKS;
            case MELEE_THRUST_WINDUP -> MELEE_THRUST_WINDUP_TICKS;
            case MELEE_THRUST_STRIKE -> MELEE_THRUST_STRIKE_TICKS;
            case MELEE_THRUST_RECOVERY -> MELEE_THRUST_RECOVERY_TICKS;
            case STAGGERED -> WARDEN_STAGGER_TICKS;
            case IDLE -> 0;
        };
        if (!overdrive || base <= 0 || state == ActionState.STAGGERED) {
            return base;
        }
        return switch (state) {
            case CLEAVE_RECOVERY, RIFT_SLAM_RECOVERY, VOLLEY_RECOVERY,
                 MELEE_SWEEP_RECOVERY, MELEE_BACKHAND_RECOVERY, MELEE_THRUST_RECOVERY -> Math.max(4, (base * 3) / 4);
            case MELEE_SWEEP_WINDUP, MELEE_BACKHAND_WINDUP, MELEE_THRUST_WINDUP -> Math.max(5, base - 1);
            case CLEAVE_STRIKE, RIFT_SLAM_STRIKE, MELEE_SWEEP_STRIKE, MELEE_BACKHAND_STRIKE, MELEE_THRUST_STRIKE ->
                    Math.max(4, base - 1);
            default -> base;
        };
    }

    /**
     * Exact tick within a {@code *_STRIKE} phase when damage/rift impact fires (aligned to blade cross-center).
     */
    public static int getHitFrameTick(ActionState strikeState, boolean overdrive) {
        int dur = getStateDurationTicks(strikeState, overdrive);
        if (dur <= 0) return 0;
        return switch (strikeState) {
            case RIFT_SLAM_STRIKE -> dur; // impact lands exactly as blade hits the ground
            case CLEAVE_STRIKE, MELEE_SWEEP_STRIKE, MELEE_BACKHAND_STRIKE -> Math.max(1, (dur + 1) / 2);
            case MELEE_THRUST_STRIKE -> Math.max(1, Math.min(dur, (dur * 2) / 3));
            default -> 0;
        };
    }

    /**
     * Cycles through the 3-move basic melee halberd combo.
     */
    public static ActionState getNextMeleeWindup(int comboIndex) {
        int step = Math.floorMod(comboIndex, 3);
        return switch (step) {
            case 0 -> ActionState.MELEE_SWEEP_WINDUP;
            case 1 -> ActionState.MELEE_BACKHAND_WINDUP;
            default -> ActionState.MELEE_THRUST_WINDUP;
        };
    }

    /**
     * True while an attack's blade is moving fast enough to emit the 3D crescent slash ribbon trail.
     */
    public static boolean isStrikeTrailState(ActionState state) {
        return state == ActionState.CLEAVE_STRIKE
                || state == ActionState.RIFT_SLAM_STRIKE
                || state == ActionState.MELEE_SWEEP_STRIKE
                || state == ActionState.MELEE_BACKHAND_STRIKE
                || state == ActionState.MELEE_THRUST_STRIKE;
    }

    /**
     * True while any attack windup, strike, or recovery is playing.
     */
    public static boolean isAttackActiveOrWindup(ActionState state) {
        return state != null && state != ActionState.IDLE && state != ActionState.STAGGERED;
    }

    /**
     * Maps an active attack state to its next sequential phase ({@code IDLE} after recovery).
     */
    public static ActionState getNextPhase(ActionState state) {
        return switch (state) {
            case CLEAVE_WINDUP -> ActionState.CLEAVE_STRIKE;
            case CLEAVE_STRIKE -> ActionState.CLEAVE_RECOVERY;
            case RIFT_SLAM_WINDUP -> ActionState.RIFT_SLAM_STRIKE;
            case RIFT_SLAM_STRIKE -> ActionState.RIFT_SLAM_RECOVERY;
            case VOLLEY_WINDUP -> ActionState.VOLLEY_RECOVERY;
            case MELEE_SWEEP_WINDUP -> ActionState.MELEE_SWEEP_STRIKE;
            case MELEE_SWEEP_STRIKE -> ActionState.MELEE_SWEEP_RECOVERY;
            case MELEE_BACKHAND_WINDUP -> ActionState.MELEE_BACKHAND_STRIKE;
            case MELEE_BACKHAND_STRIKE -> ActionState.MELEE_BACKHAND_RECOVERY;
            case MELEE_THRUST_WINDUP -> ActionState.MELEE_THRUST_STRIKE;
            case MELEE_THRUST_STRIKE -> ActionState.MELEE_THRUST_RECOVERY;
            default -> ActionState.IDLE;
        };
    }

    /**
     * Computes the Eclipse Halberd Fragment drop chance given a base chance and Looting level.
     */
    public static double computeHalberdFragmentDropChance(double baseChance, int lootingLevel) {
        if (baseChance <= 0.0D) {
            return 0.0D;
        }
        int clampedLooting = Math.max(0, lootingLevel);
        return Math.min(1.0D, baseChance + clampedLooting * HALBERD_FRAGMENT_LOOTING_BONUS_PER_LEVEL);
    }

    /**
     * Evaluates whether an Eclipse Halberd Fragment should drop for the given RNG roll in [0, 1).
     */
    public static boolean shouldDropHalberdFragment(double baseChance, int lootingLevel, double roll) {
        double chance = computeHalberdFragmentDropChance(baseChance, lootingLevel);
        return chance > 0.0D && roll >= 0.0D && roll < chance;
    }
}
