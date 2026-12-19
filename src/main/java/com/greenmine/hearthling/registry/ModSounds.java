package com.greenmine.hearthling.registry;

import com.greenmine.hearthling.HearthlingMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * SoundEvent registry for Earthling companion voice cues.
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, HearthlingMod.MOD_ID);

    // [REVIEW: existing] Original 13 voice cues
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_READY = register("earthling.voice.ready");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_HI = register("earthling.voice.hi");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_SLEEPY = register("earthling.voice.sleepy");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_REST = register("earthling.voice.rest");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_ON_IT = register("earthling.voice.on_it");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_DIGGING_TIME = register("earthling.voice.digging_time");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_LEAVE_TO_ME = register("earthling.voice.leave_to_me");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_SHINY = register("earthling.voice.shiny");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_FOUND_SOME = register("earthling.voice.found_some");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_BAG_GLOWING = register("earthling.voice.bag_glowing");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_UP_WE_GO = register("earthling.voice.up_we_go");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_CATCHING_IT = register("earthling.voice.catching_it");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_RIGHT_BEHIND_YOU = register("earthling.voice.right_behind_you");

    // New kawaii voice cues
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_EAT_YUMMY = register("earthling.voice.eat_yummy");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_EAT_TASTY = register("earthling.voice.eat_tasty");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_HURT_OUCHIE = register("earthling.voice.hurt_ouchie");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_HURT_EEK = register("earthling.voice.hurt_eek");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_RETREAT_TOTEM = register("earthling.voice.retreat_totem");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_GUARD_STAY_BACK = register("earthling.voice.guard_stay_back");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_GUARD_PROTECT = register("earthling.voice.guard_protect");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_TASK_FARM = register("earthling.voice.task_farm");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_TASK_COOK = register("earthling.voice.task_cook");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_TASK_BUILD = register("earthling.voice.task_build");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_IDLE_CHIRP = register("earthling.voice.idle_chirp");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_MASTER_HI = register("earthling.voice.master_hi");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_MASTER_YAY = register("earthling.voice.master_yay");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTHLING_MASTER_NOTICED = register("earthling.voice.master_noticed");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, name)));
    }

    private ModSounds() {}
}
