package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.TaskSettings;

/**
 * Pure priority scheduler deciding which base-automation chore an Earthling should perform next.
 */
public final class SimChoreScheduler {
    public enum ChoreType {
        COLLECT_COOKED,
        LIVESTOCK,
        FARM,
        FORESTRY,
        LOAD_COOKING,
        CAPTURE,
        MANAGE_STORAGE,
        COLLECT_SMELTED,
        REPAIR_GEAR,
        CRAFT_NEEDED_GEAR,
        LOAD_SMELTING,
        FISH,
        IDLE_REST
    }

    public record ChoreReadiness(
            boolean hasCookedOutput,
            boolean hasLivestockChore,
            boolean hasFarmChore,
            boolean hasCookingInput,
            boolean hasCaptureTarget,
            boolean hasForestryChore,
            boolean hasStorageChore,
            boolean hasSmeltedOutput,
            boolean hasRepairTarget,
            boolean hasNeededCraft,
            boolean hasSmeltingInput,
            boolean hasFishChore
    ) {
        public ChoreReadiness(
                boolean hasCookedOutput,
                boolean hasLivestockChore,
                boolean hasFarmChore,
                boolean hasCookingInput,
                boolean hasCaptureTarget,
                boolean hasForestryChore,
                boolean hasStorageChore,
                boolean hasSmeltedOutput,
                boolean hasRepairTarget,
                boolean hasNeededCraft,
                boolean hasSmeltingInput
        ) {
            this(hasCookedOutput, hasLivestockChore, hasFarmChore, hasCookingInput, hasCaptureTarget,
                    hasForestryChore, hasStorageChore, hasSmeltedOutput, hasRepairTarget, hasNeededCraft, hasSmeltingInput, false);
        }
        public ChoreReadiness(
                boolean hasCookedOutput,
                boolean hasLivestockChore,
                boolean hasFarmChore,
                boolean hasCookingInput,
                boolean hasCaptureTarget
        ) {
            this(hasCookedOutput, hasLivestockChore, hasFarmChore, hasCookingInput, hasCaptureTarget,
                    false, false, false, false, false, false);
        }

        public ChoreReadiness(
                boolean hasCookedOutput,
                boolean hasLivestockChore,
                boolean hasFarmChore,
                boolean hasCookingInput,
                boolean hasCaptureTarget,
                boolean hasForestryChore
        ) {
            this(hasCookedOutput, hasLivestockChore, hasFarmChore, hasCookingInput, hasCaptureTarget,
                    hasForestryChore, false, false, false, false, false);
        }

        public ChoreReadiness(
                boolean hasCookedOutput,
                boolean hasLivestockChore,
                boolean hasFarmChore,
                boolean hasCookingInput,
                boolean hasCaptureTarget,
                boolean hasForestryChore,
                boolean hasStorageChore
        ) {
            this(hasCookedOutput, hasLivestockChore, hasFarmChore, hasCookingInput, hasCaptureTarget,
                    hasForestryChore, hasStorageChore, false, false, false, false);
        }
    }

    private SimChoreScheduler() {}

    public static ChoreType selectNextChore(
            EarthlingTaskMode mode,
            TaskSettings settings,
            ChoreReadiness readiness
    ) {
        if (mode == null || settings == null || readiness == null) {
            return ChoreType.IDLE_REST;
        }
        return switch (mode) {
            case FARM -> readiness.hasFarmChore() ? ChoreType.FARM : ChoreType.IDLE_REST;
            case FORESTRY -> readiness.hasForestryChore() ? ChoreType.FORESTRY : ChoreType.IDLE_REST;
            case COOK -> {
                if (readiness.hasCookedOutput()) yield ChoreType.COLLECT_COOKED;
                if (readiness.hasCookingInput()) yield ChoreType.LOAD_COOKING;
                yield ChoreType.IDLE_REST;
            }
            case BLACKSMITH -> {
                if (readiness.hasSmeltedOutput()) yield ChoreType.COLLECT_SMELTED;
                if (readiness.hasRepairTarget()) yield ChoreType.REPAIR_GEAR;
                if (readiness.hasNeededCraft()) yield ChoreType.CRAFT_NEEDED_GEAR;
                if (readiness.hasSmeltingInput()) yield ChoreType.LOAD_SMELTING;
                yield ChoreType.IDLE_REST;
            }
            case LIVESTOCK -> readiness.hasLivestockChore() ? ChoreType.LIVESTOCK : ChoreType.IDLE_REST;
            case CAPTURE -> readiness.hasCaptureTarget() ? ChoreType.CAPTURE : ChoreType.IDLE_REST;
            case MANAGE_STORAGE -> readiness.hasStorageChore() ? ChoreType.MANAGE_STORAGE : ChoreType.IDLE_REST;
            case FISH -> readiness.hasFishChore() ? ChoreType.FISH : ChoreType.IDLE_REST;
            case BASE_SIM -> {
                if (settings.isSimEnableCook() && readiness.hasCookedOutput()) {
                    yield ChoreType.COLLECT_COOKED;
                }
                if (settings.isSimEnableBlacksmith() && readiness.hasSmeltedOutput()) {
                    yield ChoreType.COLLECT_SMELTED;
                }
                if (settings.isSimEnableLivestock() && readiness.hasLivestockChore()) {
                    yield ChoreType.LIVESTOCK;
                }
                if (settings.isSimEnableFarm() && readiness.hasFarmChore()) {
                    yield ChoreType.FARM;
                }
                if (settings.isSimEnableCook() && readiness.hasCookingInput()) {
                    yield ChoreType.LOAD_COOKING;
                }
                if (settings.isSimEnableBlacksmith() && readiness.hasRepairTarget()) {
                    yield ChoreType.REPAIR_GEAR;
                }
                if (settings.isSimEnableBlacksmith() && readiness.hasNeededCraft()) {
                    yield ChoreType.CRAFT_NEEDED_GEAR;
                }
                if (settings.isSimEnableBlacksmith() && readiness.hasSmeltingInput()) {
                    yield ChoreType.LOAD_SMELTING;
                }
                if (settings.isSimEnableCapture() && readiness.hasCaptureTarget()) {
                    yield ChoreType.CAPTURE;
                }
                if (settings.isSimEnableStorage() && readiness.hasStorageChore()) {
                    yield ChoreType.MANAGE_STORAGE;
                }
                yield ChoreType.IDLE_REST;
            }
            default -> ChoreType.IDLE_REST;
        };
    }
}
