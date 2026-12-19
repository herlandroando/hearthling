package com.greenmine.hearthling.earthling;

import com.greenmine.hearthling.earthling.task.EarthlingTaskMode;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import com.greenmine.hearthling.entity.EarthlingVoiceController.VoiceCategory;
import com.greenmine.hearthling.entity.EarthlingVoiceController.VoiceCue;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EarthlingVoiceControllerTest {

    @Test
    void globalAndCategoryCooldownsThrottlePlayback() {
        EarthlingVoiceController controller = new EarthlingVoiceController();

        VoiceCue first = controller.tryAcquireCue(100L, 60, VoiceCategory.GREETING, 100, null, b -> 0);
        assertNotNull(first);

        // Blocked by global cooldown (only 30 ticks elapsed < 60)
        assertNull(controller.tryAcquireCue(130L, 60, VoiceCategory.FOLLOW, 160, null, b -> 0));

        // Allowed for different category after global cooldown (60 ticks elapsed)
        VoiceCue follow = controller.tryAcquireCue(160L, 60, VoiceCategory.FOLLOW, 160, null, b -> 0);
        assertEquals(VoiceCue.RIGHT_BEHIND_YOU, follow);

        // GREETING still blocked by its own 100-tick category cooldown at t=190 (only 90 ticks since t=100)
        assertNull(controller.tryAcquireCue(220L, 60, VoiceCategory.FOLLOW, 160, null, b -> 0));

        // At t=220, GREETING has 120 ticks since t=100 and 60 ticks since global t=160 -> allowed
        VoiceCue secondGreeting = controller.tryAcquireCue(220L, 60, VoiceCategory.GREETING, 100, null, b -> 0);
        assertNotNull(secondGreeting);
        assertNotEquals(first, secondGreeting);
    }

    @Test
    void multiCueCategoryDoesNotRepeatPreviousLine() {
        EarthlingVoiceController controller = new EarthlingVoiceController();

        VoiceCue first = controller.tryAcquireCue(0L, 10, VoiceCategory.ORE_FOUND, 20, null, b -> 0);
        VoiceCue second = controller.tryAcquireCue(100L, 10, VoiceCategory.ORE_FOUND, 20, null, b -> 0);
        VoiceCue third = controller.tryAcquireCue(200L, 10, VoiceCategory.ORE_FOUND, 20, null, b -> 0);

        assertEquals(VoiceCue.SHINY, first);
        assertEquals(VoiceCue.FOUND_SOME, second);
        assertEquals(VoiceCue.SHINY, third);
    }

    @Test
    void diggingCueOnlyIncludedForExcavationTaskModes() {
        List<VoiceCue> mineCandidates = EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.MINE);
        List<VoiceCue> wayCandidates = EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.MAKE_WAY);
        List<VoiceCue> stairCandidates = EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.MAKE_STAIR);
        List<VoiceCue> buildCandidates = EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.BUILD);

        assertTrue(mineCandidates.contains(VoiceCue.DIGGING_TIME));
        assertTrue(wayCandidates.contains(VoiceCue.DIGGING_TIME));
        assertTrue(stairCandidates.contains(VoiceCue.DIGGING_TIME));
        assertFalse(buildCandidates.contains(VoiceCue.DIGGING_TIME));
        assertEquals(List.of(VoiceCue.TASK_BUILD, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME), buildCandidates);
        assertEquals(List.of(VoiceCue.TASK_COOK, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME),
                EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.COOK));
        assertEquals(List.of(VoiceCue.TASK_FARM, VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME),
                EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.FARM));
        assertEquals(List.of(VoiceCue.ON_IT, VoiceCue.LEAVE_TO_ME),
                EarthlingVoiceController.getCandidates(VoiceCategory.TASK_START, EarthlingTaskMode.MANAGE_STORAGE));
    }

    @Test
    void newKawaiiCategoriesProvideExpectedCandidates() {
        assertEquals(List.of(VoiceCue.MASTER_HI, VoiceCue.MASTER_YAY, VoiceCue.MASTER_NOTICED),
                EarthlingVoiceController.getCandidates(VoiceCategory.CALL_MASTER, null));
        assertEquals(List.of(VoiceCue.EAT_YUMMY, VoiceCue.EAT_TASTY),
                EarthlingVoiceController.getCandidates(VoiceCategory.EAT_HAPPY, null));
        assertEquals(List.of(VoiceCue.HURT_OUCHIE, VoiceCue.HURT_EEK),
                EarthlingVoiceController.getCandidates(VoiceCategory.HURT, null));
        assertEquals(List.of(VoiceCue.RETREAT_TOTEM),
                EarthlingVoiceController.getCandidates(VoiceCategory.RETREAT, null));
        assertEquals(List.of(VoiceCue.GUARD_STAY_BACK, VoiceCue.GUARD_PROTECT),
                EarthlingVoiceController.getCandidates(VoiceCategory.COMBAT_ENGAGE, null));
        assertEquals(List.of(VoiceCue.IDLE_CHIRP),
                EarthlingVoiceController.getCandidates(VoiceCategory.IDLE_HAPPY, null));
    }
}
