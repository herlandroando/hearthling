package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * Manages Earthling voice cue selection, non-repeating rotation, and per-category/global cooldowns.
 */
public final class EarthlingVoiceController {
    public static final int ROUTINE_CHEST_ROUTE_COOLDOWN_TICKS = 400;

    public enum VoiceCategory {
        GREETING(100),
        FOLLOW(160),
        TASK_START(80),
        ORE_FOUND(240),
        BAG_GLOWING(240),
        GOLEM_LIFT(200),
        DROP_SNATCH(200),
        LOW_MOOD(300),
        EAT_HAPPY(120),
        HURT(60),
        RETREAT(200),
        COMBAT_ENGAGE(180),
        IDLE_HAPPY(600),
        CALL_MASTER(1200);

        private final int defaultCooldownTicks;

        VoiceCategory(int defaultCooldownTicks) {
            this.defaultCooldownTicks = defaultCooldownTicks;
        }

        public int getDefaultCooldownTicks() {
            return defaultCooldownTicks;
        }
    }

    public enum VoiceCue {
        READY,
        HI,
        SLEEPY,
        REST,
        ON_IT,
        DIGGING_TIME,
        LEAVE_TO_ME,
        SHINY,
        FOUND_SOME,
        BAG_GLOWING,
        UP_WE_GO,
        CATCHING_IT,
        RIGHT_BEHIND_YOU,
        EAT_YUMMY,
        EAT_TASTY,
        HURT_OUCHIE,
        HURT_EEK,
        RETREAT_TOTEM,
        GUARD_STAY_BACK,
        GUARD_PROTECT,
        TASK_FARM,
        TASK_COOK,
        TASK_BUILD,
        IDLE_CHIRP,
        MASTER_HI,
        MASTER_YAY,
        MASTER_NOTICED
    }

    private final Map<VoiceCategory, Long> lastCategoryTick = new EnumMap<>(VoiceCategory.class);
    private final Map<VoiceCategory, VoiceCue> lastCueByCategory = new EnumMap<>(VoiceCategory.class);
    private long lastGlobalTick = Long.MIN_VALUE / 4;

    public boolean tryPlay(ServerLevel level, BlockPos pos, VoiceCategory category) {
        return tryPlay(level, pos, category, null, category.getDefaultCooldownTicks());
    }

    public boolean tryPlay(ServerLevel level, BlockPos pos, VoiceCategory category, EarthlingTaskMode taskMode) {
        return tryPlay(level, pos, category, taskMode, category.getDefaultCooldownTicks());
    }

    public boolean tryPlay(ServerLevel level, BlockPos pos, VoiceCategory category,
                           EarthlingTaskMode taskMode, int categoryCooldownTicks) {
        if (level == null || pos == null || category == null) return false;
        if (!EarthlingServerConfig.ENABLE_EARTHLING_VOICE.get()) return false;

        float volume = EarthlingServerConfig.EARTHLING_VOICE_VOLUME.get().floatValue();
        if (volume <= 0.001f) return false;

        int globalCooldown = EarthlingServerConfig.EARTHLING_VOICE_GLOBAL_COOLDOWN_TICKS.get();
        VoiceCue cue = tryAcquireCue(
                level.getGameTime(),
                globalCooldown,
                category,
                categoryCooldownTicks,
                taskMode,
                bound -> level.getRandom().nextInt(bound)
        );
        if (cue == null) return false;

        level.playSound(null, pos, resolveSoundEvent(cue), SoundSource.VOICE, volume, 1.0F);
        return true;
    }

    private static SoundEvent resolveSoundEvent(VoiceCue cue) {
        return switch (cue) {
            case READY -> ModSounds.EARTHLING_READY.get();
            case HI -> ModSounds.EARTHLING_HI.get();
            case SLEEPY -> ModSounds.EARTHLING_SLEEPY.get();
            case REST -> ModSounds.EARTHLING_REST.get();
            case ON_IT -> ModSounds.EARTHLING_ON_IT.get();
            case DIGGING_TIME -> ModSounds.EARTHLING_DIGGING_TIME.get();
            case LEAVE_TO_ME -> ModSounds.EARTHLING_LEAVE_TO_ME.get();
            case SHINY -> ModSounds.EARTHLING_SHINY.get();
            case FOUND_SOME -> ModSounds.EARTHLING_FOUND_SOME.get();
            case BAG_GLOWING -> ModSounds.EARTHLING_BAG_GLOWING.get();
            case UP_WE_GO -> ModSounds.EARTHLING_UP_WE_GO.get();
            case CATCHING_IT -> ModSounds.EARTHLING_CATCHING_IT.get();
            case RIGHT_BEHIND_YOU -> ModSounds.EARTHLING_RIGHT_BEHIND_YOU.get();
            case EAT_YUMMY -> ModSounds.EARTHLING_EAT_YUMMY.get();
            case EAT_TASTY -> ModSounds.EARTHLING_EAT_TASTY.get();
            case HURT_OUCHIE -> ModSounds.EARTHLING_HURT_OUCHIE.get();
            case HURT_EEK -> ModSounds.EARTHLING_HURT_EEK.get();
            case RETREAT_TOTEM -> ModSounds.EARTHLING_RETREAT_TOTEM.get();
            case GUARD_STAY_BACK -> ModSounds.EARTHLING_GUARD_STAY_BACK.get();
            case GUARD_PROTECT -> ModSounds.EARTHLING_GUARD_PROTECT.get();
            case TASK_FARM -> ModSounds.EARTHLING_TASK_FARM.get();
            case TASK_COOK -> ModSounds.EARTHLING_TASK_COOK.get();
            case TASK_BUILD -> ModSounds.EARTHLING_TASK_BUILD.get();
            case IDLE_CHIRP -> ModSounds.EARTHLING_IDLE_CHIRP.get();
            case MASTER_HI -> ModSounds.EARTHLING_MASTER_HI.get();
            case MASTER_YAY -> ModSounds.EARTHLING_MASTER_YAY.get();
            case MASTER_NOTICED -> ModSounds.EARTHLING_MASTER_NOTICED.get();
        };
    }

    /**
     * Pure cooldown and non-repeating cue selection logic for unit testing and server playback.
     */
    public VoiceCue tryAcquireCue(long gameTime, int globalCooldownTicks, VoiceCategory category,
                                  int categoryCooldownTicks, EarthlingTaskMode taskMode,
                                  IntUnaryOperator randomIndex) {
        if (category == null) return null;
        if (gameTime - lastGlobalTick < Math.max(0, globalCooldownTicks)) {
            return null;
        }

        long prevCatTick = lastCategoryTick.getOrDefault(category, Long.MIN_VALUE / 4);
        if (gameTime - prevCatTick < Math.max(0, categoryCooldownTicks)) {
            return null;
        }

        List<VoiceCue> candidates = getCandidates(category, taskMode);
        if (candidates.isEmpty()) return null;

        VoiceCue chosen = chooseNonRepeating(candidates, lastCueByCategory.get(category), randomIndex);
        lastGlobalTick = gameTime;
        lastCategoryTick.put(category, gameTime);
        lastCueByCategory.put(category, chosen);
        return chosen;
    }

    public static List<VoiceCue> getCandidates(VoiceCategory category, EarthlingTaskMode taskMode) {
        return switch (category) {
            case GREETING -> List.of(VoiceCue.READY, VoiceCue.HI);
            case FOLLOW -> List.of(VoiceCue.RIGHT_BEHIND_YOU);
            case TASK_START -> {
                if (isDiggingMode(taskMode)) {
                    yield List.of(VoiceCue.ON_IT, VoiceCue.DIGGING_TIME, VoiceCue.LEAVE_TO_ME);
                }
                if (taskMode == EarthlingTaskMode.BUILD) {
                    yield List.of(VoiceCue.TASK_BUILD, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME);
                }
                if (taskMode == EarthlingTaskMode.COOK) {
                    yield List.of(VoiceCue.TASK_COOK, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME);
                }
                if (taskMode == EarthlingTaskMode.BLACKSMITH) {
                    yield List.of(VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME);
                }
                if (taskMode == EarthlingTaskMode.FARM
                        || taskMode == EarthlingTaskMode.LIVESTOCK
                        || taskMode == EarthlingTaskMode.FORESTRY
                        || taskMode == EarthlingTaskMode.FISH) {
                    yield List.of(VoiceCue.TASK_FARM, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME);
                }
                yield List.of(VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME);
            }
            case ORE_FOUND -> List.of(VoiceCue.SHINY, VoiceCue.FOUND_SOME);
            case BAG_GLOWING -> List.of(VoiceCue.BAG_GLOWING);
            case GOLEM_LIFT -> List.of(VoiceCue.UP_WE_GO);
            case DROP_SNATCH -> List.of(VoiceCue.CATCHING_IT);
            case LOW_MOOD -> List.of(VoiceCue.SLEEPY, VoiceCue.REST);
            case EAT_HAPPY -> List.of(VoiceCue.EAT_YUMMY, VoiceCue.EAT_TASTY);
            case HURT -> List.of(VoiceCue.HURT_OUCHIE, VoiceCue.HURT_EEK);
            case RETREAT -> List.of(VoiceCue.RETREAT_TOTEM);
            case COMBAT_ENGAGE -> List.of(VoiceCue.GUARD_STAY_BACK, VoiceCue.GUARD_PROTECT);
            case IDLE_HAPPY -> List.of(VoiceCue.IDLE_CHIRP);
            case CALL_MASTER -> List.of(VoiceCue.MASTER_HI, VoiceCue.MASTER_YAY, VoiceCue.MASTER_NOTICED);
        };
    }

    public static boolean isDiggingMode(EarthlingTaskMode mode) {
        return mode == EarthlingTaskMode.MINE
                || mode == EarthlingTaskMode.MAKE_WAY
                || mode == EarthlingTaskMode.MAKE_STAIR;
    }

    private static VoiceCue chooseNonRepeating(List<VoiceCue> candidates, VoiceCue previous, IntUnaryOperator randomIndex) {
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        List<VoiceCue> pool = new ArrayList<>(candidates.size());
        for (VoiceCue cue : candidates) {
            if (cue != previous) {
                pool.add(cue);
            }
        }
        if (pool.isEmpty()) {
            pool.addAll(candidates);
        }
        int idx = Math.floorMod(randomIndex.applyAsInt(pool.size()), pool.size());
        return pool.get(idx);
    }
}
