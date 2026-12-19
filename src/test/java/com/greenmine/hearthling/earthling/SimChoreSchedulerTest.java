package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.sim.SimChoreScheduler;
import com.greenmine.hearthling.earthling.sim.SimChoreScheduler.ChoreReadiness;
import com.greenmine.hearthling.earthling.sim.SimChoreScheduler.ChoreType;
import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SimChoreSchedulerTest {
    @Test
    void baseSimFollowsPriorityOrder() {
        TaskSettings settings = new TaskSettings();
        settings.setSimEnableCook(true);
        settings.setSimEnableLivestock(true);
        settings.setSimEnableFarm(true);
        settings.setSimEnableCapture(true);
        settings.setSimEnableStorage(true);

        assertEquals(ChoreType.COLLECT_COOKED, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(true, true, true, true, true, false, true)));

        assertEquals(ChoreType.LIVESTOCK, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, true, true, true, true, false, true)));

        assertEquals(ChoreType.FARM, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, false, true, true, true, false, true)));

        assertEquals(ChoreType.LOAD_COOKING, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, false, false, true, true, false, true)));

        assertEquals(ChoreType.CAPTURE, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, false, false, false, true, false, true)));

        assertEquals(ChoreType.MANAGE_STORAGE, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, false, false, false, false, false, true)));

        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BASE_SIM, settings,
                new ChoreReadiness(false, false, false, false, false, false, false)));
    }

    @Test
    void baseSimRespectsChoreEnableFlags() {
        TaskSettings settings = new TaskSettings();
        settings.setSimEnableCook(false);
        settings.setSimEnableLivestock(false);
        settings.setSimEnableFarm(true);
        settings.setSimEnableCapture(false);

        ChoreReadiness allReady = new ChoreReadiness(true, true, true, true, true);
        assertEquals(ChoreType.FARM, SimChoreScheduler.selectNextChore(EarthlingTaskMode.BASE_SIM, settings, allReady));

        settings.setSimEnableFarm(false);
        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(EarthlingTaskMode.BASE_SIM, settings, allReady));
    }

    @Test
    void specialistModesIsolateOwnChore() {
        TaskSettings settings = new TaskSettings();
        ChoreReadiness allReady = new ChoreReadiness(true, true, true, true, true);

        assertEquals(ChoreType.FARM, SimChoreScheduler.selectNextChore(EarthlingTaskMode.FARM, settings, allReady));
        assertEquals(ChoreType.COLLECT_COOKED, SimChoreScheduler.selectNextChore(EarthlingTaskMode.COOK, settings, allReady));
        assertEquals(ChoreType.LOAD_COOKING, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.COOK, settings, new ChoreReadiness(false, true, true, true, true)));
        assertEquals(ChoreType.LIVESTOCK, SimChoreScheduler.selectNextChore(EarthlingTaskMode.LIVESTOCK, settings, allReady));
        assertEquals(ChoreType.CAPTURE, SimChoreScheduler.selectNextChore(EarthlingTaskMode.CAPTURE, settings, allReady));
        assertEquals(ChoreType.FORESTRY, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.FORESTRY, settings, new ChoreReadiness(false, false, false, false, false, true)));
        assertEquals(ChoreType.MANAGE_STORAGE, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.MANAGE_STORAGE, settings, new ChoreReadiness(false, false, false, false, false, false, true)));
        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(EarthlingTaskMode.FORESTRY, settings, allReady));
        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(EarthlingTaskMode.MANAGE_STORAGE, settings, allReady));
        assertEquals(ChoreType.FISH, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.FISH, settings,
                new ChoreReadiness(false, false, false, false, false, false, false, false, false, false, false, true)));
        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(EarthlingTaskMode.FISH, settings, allReady));
    }

    @Test
    void blacksmithPriorityOrderPrefersCollectRepairCraftThenLoad() {
        TaskSettings settings = new TaskSettings();

        assertEquals(ChoreType.COLLECT_SMELTED, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BLACKSMITH, settings,
                new ChoreReadiness(false, false, false, false, false, false, false, true, true, true, true)));

        assertEquals(ChoreType.REPAIR_GEAR, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BLACKSMITH, settings,
                new ChoreReadiness(false, false, false, false, false, false, false, false, true, true, true)));

        assertEquals(ChoreType.CRAFT_NEEDED_GEAR, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BLACKSMITH, settings,
                new ChoreReadiness(false, false, false, false, false, false, false, false, false, true, true)));

        assertEquals(ChoreType.LOAD_SMELTING, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BLACKSMITH, settings,
                new ChoreReadiness(false, false, false, false, false, false, false, false, false, false, true)));

        assertEquals(ChoreType.IDLE_REST, SimChoreScheduler.selectNextChore(
                EarthlingTaskMode.BLACKSMITH, settings,
                new ChoreReadiness(true, true, true, true, true, true, true, false, false, false, false)));
    }

    @Test
    void shortCircuitPriorityMatchesFullReadinessEvaluation() {
        TaskSettings settings = new TaskSettings();
        settings.setSimEnableCook(true);
        settings.setSimEnableLivestock(true);
        settings.setSimEnableFarm(true);
        settings.setSimEnableCapture(true);
        settings.setSimEnableStorage(true);

        boolean[] bits = {false, true};
        for (boolean cookOut : bits) {
            for (boolean livestock : bits) {
                for (boolean farm : bits) {
                    for (boolean cookIn : bits) {
                        for (boolean capture : bits) {
                            for (boolean storage : bits) {
                                ChoreReadiness full = new ChoreReadiness(
                                        cookOut, livestock, farm, cookIn, capture, false, storage);
                                ChoreReadiness shortCircuited = new ChoreReadiness(
                                        cookOut,
                                        !cookOut && livestock,
                                        !cookOut && !livestock && farm,
                                        !cookOut && !livestock && !farm && cookIn,
                                        !cookOut && !livestock && !farm && !cookIn && capture,
                                        false,
                                        !cookOut && !livestock && !farm && !cookIn && !capture && storage
                                );
                                assertEquals(
                                        SimChoreScheduler.selectNextChore(EarthlingTaskMode.BASE_SIM, settings, full),
                                        SimChoreScheduler.selectNextChore(EarthlingTaskMode.BASE_SIM, settings, shortCircuited)
                                );
                            }
                        }
                    }
                }
            }
        }
    }
}
