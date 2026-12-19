package com.greenmine.hearthling.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * Common (server-enforced) configuration for Earthling companion limits and tuning.
 */
public final class EarthlingServerConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_ACTIVE_EARTHLINGS_PER_PLAYER;
    public static final ModConfigSpec.IntValue MAX_MINING_RADIUS;
    public static final ModConfigSpec.IntValue LINKED_CHEST_REMOTE_ACCESS_RANGE;
    public static final ModConfigSpec.DoubleValue MOOD_DRAIN_PER_ACTION;
    public static final ModConfigSpec.IntValue DEFEAT_RETREAT_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue ENABLE_GOLEM_LIFT;
    public static final ModConfigSpec.IntValue GOLEM_LIFT_MAX_GRAPPLE_RANGE;
    public static final ModConfigSpec.BooleanValue ENABLE_AUTO_DROP_SNATCH;
    public static final ModConfigSpec.BooleanValue ENABLE_EARTHLING_VOICE;
    public static final ModConfigSpec.DoubleValue EARTHLING_VOICE_VOLUME;
    public static final ModConfigSpec.IntValue EARTHLING_VOICE_GLOBAL_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue MAX_BASE_AUTOMATION_RADIUS;
    public static final ModConfigSpec.BooleanValue ENABLE_MOB_CAPTURE_HOSTILES;
    public static final ModConfigSpec.DoubleValue SIM_REST_MOOD_RECOVERY_PER_SECOND;
    public static final ModConfigSpec.DoubleValue SWIM_MOOD_DRAIN_PER_SECOND;
    public static final ModConfigSpec.DoubleValue DARKNESS_MOOD_DRAIN_PER_SECOND;
    public static final ModConfigSpec.BooleanValue PREVENT_ALLIED_SUMMON_FRIENDLY_FIRE;
    public static final ModConfigSpec.DoubleValue BRIGHT_TORCH_DECAY_HP_PER_MINUTE;
    public static final ModConfigSpec.DoubleValue BRIGHT_TORCH_GUARDED_DECAY_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue BRIGHT_TORCH_SHADOW_SURGE_ENABLED;
    public static final ModConfigSpec.BooleanValue NIGHT_UMBRAL_RAIDS_ENABLED;
    public static final ModConfigSpec.IntValue NIGHT_UMBRAL_RAID_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue NIGHT_UMBRAL_RAID_FIRST_DELAY_SECONDS;
    public static final ModConfigSpec.IntValue NIGHT_UMBRAL_RAID_MAX_LEVEL;
    public static final ModConfigSpec.IntValue NIGHT_UMBRAL_RAID_MAX_WAVE_SIZE;
    public static final ModConfigSpec.BooleanValue NIGHT_UMBRAL_RAIDS_AFTER_AWAKENING;
    public static final ModConfigSpec.BooleanValue ALLOW_UMBRAL_INCENSE_AFTER_AWAKENING;
    public static final ModConfigSpec.DoubleValue UMBRAL_MOB_HEALTH_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue UMBRAL_MOB_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue ECLIPSE_WARDEN_HALBERD_FRAGMENT_DROP_CHANCE;
    public static final ModConfigSpec.BooleanValue ENABLE_UMBRAL_WALL_SIEGE;
    public static final ModConfigSpec.DoubleValue UMBRAL_WALL_BREACH_SPEED_MULTIPLIER;
    public static final ModConfigSpec.IntValue UMBRAL_WALL_SIEGE_ALERT_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue MOBILE_BRIGHT_TORCH_RADIUS;
    public static final ModConfigSpec.IntValue MOBILE_BRIGHT_TORCH_BURN_SECONDS_PER_HP;
    public static final ModConfigSpec.DoubleValue BRIGHT_AURA_HP_REGEN_PER_SECOND;
    public static final ModConfigSpec.IntValue MYSTIC_AURA_RADIUS;
    public static final ModConfigSpec.IntValue MYSTIC_AOE_DURATION_TICKS;
    public static final ModConfigSpec.IntValue MYSTIC_SINGLE_DURATION_TICKS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ALLOWED_FURNACE_FUELS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GUARD_HOSTILE_WHITELIST;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GUARD_HOSTILE_BLACKLIST;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("earthling");

        MAX_ACTIVE_EARTHLINGS_PER_PLAYER = builder
                .comment("Maximum number of Earthlings a single player can own at their Hearthling Totem.")
                .defineInRange("maxActiveEarthlingsPerPlayer", 8, 1, 16);

        MAX_MINING_RADIUS = builder
                .comment("Maximum radius in blocks for Earthling ore hunting and mining tasks.")
                .defineInRange("maxMiningRadius", 24, 6, 48);

        LINKED_CHEST_REMOTE_ACCESS_RANGE = builder
                .comment("Maximum distance in blocks to open a linked chest remotely via Totem (-1 for unlimited in loaded chunks).")
                .defineInRange("linkedChestRemoteAccessRange", -1, -1, 4096);

        MOOD_DRAIN_PER_ACTION = builder
                .comment("Amount of Mood drained per block mined or placed by an Earthling.")
                .defineInRange("moodDrainPerAction", 0.35, 0.0, 5.0);

        DEFEAT_RETREAT_COOLDOWN_TICKS = builder
                .comment("Cooldown in ticks before a defeated Earthling can be re-summoned from its Totem (20 ticks = 1 second).")
                .defineInRange("defeatRetreatCooldownTicks", 200, 20, 6000);

        ENABLE_GOLEM_LIFT = builder
                .comment("Allow Earthlings to use Golem Lift abilities (Vine Grapple, Earthen Pillar, Copper-Spring Bounce).")
                .define("enableGolemLift", true);

        GOLEM_LIFT_MAX_GRAPPLE_RANGE = builder
                .comment("Maximum horizontal/vertical range in blocks for Moss & Vine Grappling Tendrils.")
                .defineInRange("golemLiftMaxGrappleRange", 9, 4, 16);

        ENABLE_AUTO_DROP_SNATCH = builder
                .comment("Allow Earthlings to automatically snatch loose drops nearby and on high ledges/ceilings.")
                .define("enableAutoDropSnatch", true);

        ENABLE_EARTHLING_VOICE = builder
                .comment("Enable Earthling companion voice lines.")
                .define("enableEarthlingVoice", true);

        EARTHLING_VOICE_VOLUME = builder
                .comment("Playback volume multiplier for Earthling voice lines (scaled gently by default).")
                .defineInRange("earthlingVoiceVolume", 0.55, 0.0, 1.0);

        EARTHLING_VOICE_GLOBAL_COOLDOWN_TICKS = builder
                .comment("Minimum ticks between any two voice lines per Earthling (20 ticks = 1 second).")
                .defineInRange("earthlingVoiceGlobalCooldownTicks", 60, 0, 600);

        MAX_BASE_AUTOMATION_RADIUS = builder
                .comment("Maximum base automation radius in blocks around Work Origin for Farming, Cooking, Livestock, Capture, and Base Sim.")
                .defineInRange("maxBaseAutomationRadius", 24, 8, 48);

        ENABLE_MOB_CAPTURE_HOSTILES = builder
                .comment("Allow Earthlings to capture hostile mobs when Hostile capture is enabled.")
                .define("enableMobCaptureHostiles", true);

        SIM_REST_MOOD_RECOVERY_PER_SECOND = builder
                .comment("Mood points recovered per second while an Earthling rests near a lit campfire in Base Sim.")
                .defineInRange("simRestMoodRecoveryPerSecond", 0.5, 0.0, 5.0);

        SWIM_MOOD_DRAIN_PER_SECOND = builder
                .comment("Mood points drained per second while an Earthling is swimming in water.")
                .defineInRange("swimMoodDrainPerSecond", 1.0, 0.0, 10.0);

        DARKNESS_MOOD_DRAIN_PER_SECOND = builder
                .comment("Mood points drained per second when an Earthling is outside Bright Aura (Scared).")
                .defineInRange("darknessMoodDrainPerSecond", 4.0, 0.5, 20.0);

        PREVENT_ALLIED_SUMMON_FRIENDLY_FIRE = builder
                .comment("Prevent allied summons/minions from targeting or damaging their owner's Earthlings.")
                .define("preventAlliedSummonFriendlyFire", true);

        BRIGHT_TORCH_DECAY_HP_PER_MINUTE = builder
                .comment("Fuel/HP lost per minute by a lit placed Bright Torch (40 HP total; 0 disables passive burnout).")
                .defineInRange("brightTorchDecayHpPerMinute", 2.0, 0.0, 20.0);

        BRIGHT_TORCH_GUARDED_DECAY_MULTIPLIER = builder
                .comment("Multiplier applied to placed Bright Torch decay when an active Guard Earthling is nearby (0.25 = 75% slower).")
                .defineInRange("brightTorchGuardedDecayMultiplier", 0.25, 0.0, 1.0);

        BRIGHT_TORCH_SHADOW_SURGE_ENABLED = builder
                .comment("Trigger a localized Shadow Surge (Mood shock + 1-2 hostile attackers if unguarded) when a Bright Torch burns out to 0 HP.")
                .define("brightTorchShadowSurgeEnabled", true);

        NIGHT_UMBRAL_RAIDS_ENABLED = builder
                .comment("Spawn periodic night-only Umbral raids outside Bright Aura while the Totem is activated and at least one Earthling is active.")
                .define("nightUmbralRaidsEnabled", true);

        NIGHT_UMBRAL_RAID_COOLDOWN_SECONDS = builder
                .comment("Cooldown in seconds between night-only Umbral raids per settlement (default 210s = ~1-2 raids per night).")
                .defineInRange("nightUmbralRaidCooldownSeconds", 210, 60, 600);

        NIGHT_UMBRAL_RAID_FIRST_DELAY_SECONDS = builder
                .comment("Grace delay in seconds after activating the Totem before the first night Umbral raid can spawn.")
                .defineInRange("nightUmbralRaidFirstDelaySeconds", 30, 5, 300);

        NIGHT_UMBRAL_RAID_MAX_LEVEL = builder
                .comment("Maximum progressive Raid Level a settlement can reach by clearing night Umbral raids.")
                .defineInRange("nightUmbralRaidMaxLevel", 10, 1, 20);

        NIGHT_UMBRAL_RAID_MAX_WAVE_SIZE = builder
                .comment("Maximum number of Umbral raiders spawned in a single progressive raid wave.")
                .defineInRange("nightUmbralRaidMaxWaveSize", 12, 2, 24);

        NIGHT_UMBRAL_RAIDS_AFTER_AWAKENING = builder
                .comment("Allow night Umbral raids to continue after Awakening the Hearthling Totem with a Hearth Core.")
                .define("nightUmbralRaidsAfterAwakening", false);

        ALLOW_UMBRAL_INCENSE_AFTER_AWAKENING = builder
                .comment("Allow Umbral Incense to manually summon Umbral raids even after Awakening the Hearthling Totem with a Hearth Core.")
                .define("allowUmbralIncenseAfterAwakening", true);

        UMBRAL_MOB_HEALTH_MULTIPLIER = builder
                .comment("Global max health multiplier for Hearthling Umbral mobs and bosses (1.0 = default balanced stats).")
                .defineInRange("umbralMobHealthMultiplier", 1.0, 0.25, 3.0);

        UMBRAL_MOB_DAMAGE_MULTIPLIER = builder
                .comment("Global damage multiplier for Hearthling Umbral mobs and bosses (1.0 = default balanced stats).")
                .defineInRange("umbralMobDamageMultiplier", 1.0, 0.25, 3.0);

        ENABLE_UMBRAL_WALL_SIEGE = builder
                .comment("Allow Umbral ground enemies to build temporary siege stairs or mine through player walls with effort when blocked.")
                .define("enableUmbralWallSiege", true);

        UMBRAL_WALL_BREACH_SPEED_MULTIPLIER = builder
                .comment("Speed multiplier for Umbral ground enemies breaking through blocking wall blocks (1.0 = ~2s wood, ~5s cobble, ~9s deepslate).")
                .defineInRange("umbralWallBreachSpeedMultiplier", 1.0, 0.25, 4.0);

        UMBRAL_WALL_SIEGE_ALERT_COOLDOWN_SECONDS = builder
                .comment("Minimum seconds between wall-siege HUD toast notifications sent to a player.")
                .defineInRange("umbralWallSiegeAlertCooldownSeconds", 20, 5, 120);

        ECLIPSE_WARDEN_HALBERD_FRAGMENT_DROP_CHANCE = builder
                .comment("Base drop chance (0.0 - 1.0) for an Eclipse Warden to drop an Eclipse Halberd Fragment (+0.03 per Looting level).")
                .defineInRange("eclipseWardenHalberdFragmentDropChance", 0.07, 0.0, 1.0);

        MOBILE_BRIGHT_TORCH_RADIUS = builder
                .comment("Horizontal Bright Aura radius in blocks for mobile Bright Torches carried in player offhand or Earthling inventory.")
                .defineInRange("mobileBrightTorchRadius", 14, 6, 24);

        MOBILE_BRIGHT_TORCH_BURN_SECONDS_PER_HP = builder
                .comment("Seconds per 1 fuel/HP consumed while carrying an active mobile Bright Torch (40 fuel total).")
                .defineInRange("mobileBrightTorchBurnSecondsPerHp", 20, 5, 120);

        BRIGHT_AURA_HP_REGEN_PER_SECOND = builder
                .comment("Passive HP regenerated per second by Earthlings inside active Bright Aura (0 disables).")
                .defineInRange("brightAuraHpRegenPerSecond", 0.25, 0.0, 2.0);

        MYSTIC_AURA_RADIUS = builder
                .comment("Horizontal radius in blocks for Mystic AoE blessing pulses.")
                .defineInRange("mysticAuraRadius", 14, 6, 24);

        MYSTIC_AOE_DURATION_TICKS = builder
                .comment("Base buff duration in ticks for Mystic AoE blessing pulses (20 ticks = 1 second).")
                .defineInRange("mysticAoeDurationTicks", 900, 200, 6000);

        MYSTIC_SINGLE_DURATION_TICKS = builder
                .comment("Base buff duration in ticks for Mystic Single-Target beams (20 ticks = 1 second).")
                .defineInRange("mysticSingleDurationTicks", 1200, 200, 6000);

        ALLOWED_FURNACE_FUELS = builder
                .comment(
                        "Allowed item IDs and #item_tags that Earthlings may load into Furnaces, Smokers, and Blast Furnaces as fuel.",
                        "Supports exact IDs (e.g. \"minecraft:coal\", \"minecraft:coal_block\") and tags (e.g. \"#minecraft:coals\", \"#minecraft:planks\").",
                        "Leave empty [] to disable automatic furnace fueling."
                )
                .defineListAllowEmpty(
                        "allowedFurnaceFuels",
                        List.of("minecraft:coal", "minecraft:charcoal"),
                        () -> "",
                        o -> o instanceof String s && !s.isBlank()
                );

        GUARD_HOSTILE_WHITELIST = builder
                .comment(
                        "Extra entity IDs, namespace wildcards, or #entity_type tags always treated as hostile by Guards and settlement threat checks.",
                        "Examples: \"modid:hostile_knight\", \"badmobs:*\", \"#c:bosses\"."
                )
                .defineListAllowEmpty(
                        "guardHostileWhitelist",
                        List.of(),
                        () -> "",
                        o -> o instanceof String s && !s.isBlank()
                );

        GUARD_HOSTILE_BLACKLIST = builder
                .comment(
                        "Entity IDs, namespace wildcards, or #entity_type tags never targeted by Guards or settlement threat checks.",
                        "Useful for friendly modded NPCs or pets registered under MobCategory.MONSTER or Enemy."
                )
                .defineListAllowEmpty(
                        "guardHostileBlacklist",
                        List.of(),
                        () -> "",
                        o -> o instanceof String s && !s.isBlank()
                );

        builder.pop();
        SPEC = builder.build();
    }

    public static int getMobileBrightTorchRadius() {
        return SPEC.isLoaded() ? MOBILE_BRIGHT_TORCH_RADIUS.get() : 14;
    }

    public static double getBrightTorchDecayHpPerMinute() {
        return SPEC.isLoaded() ? BRIGHT_TORCH_DECAY_HP_PER_MINUTE.get() : 2.0;
    }

    public static double getBrightTorchGuardedDecayMultiplier() {
        return SPEC.isLoaded() ? BRIGHT_TORCH_GUARDED_DECAY_MULTIPLIER.get() : 0.25;
    }

    public static boolean isBrightTorchShadowSurgeEnabled() {
        return !SPEC.isLoaded() || BRIGHT_TORCH_SHADOW_SURGE_ENABLED.get();
    }

    public static boolean isNightUmbralRaidsEnabled() {
        return !SPEC.isLoaded() || NIGHT_UMBRAL_RAIDS_ENABLED.get();
    }

    public static int getNightUmbralRaidCooldownTicks() {
        int seconds = SPEC.isLoaded() ? NIGHT_UMBRAL_RAID_COOLDOWN_SECONDS.get() : 210;
        return Math.max(200, seconds * 20);
    }

    public static int getNightUmbralRaidFirstDelayTicks() {
        int seconds = SPEC.isLoaded() ? NIGHT_UMBRAL_RAID_FIRST_DELAY_SECONDS.get() : 30;
        return Math.max(100, seconds * 20);
    }

    public static int getNightUmbralRaidMaxLevel() {
        return SPEC.isLoaded() ? NIGHT_UMBRAL_RAID_MAX_LEVEL.get() : 10;
    }

    public static int getNightUmbralRaidMaxWaveSize() {
        return SPEC.isLoaded() ? NIGHT_UMBRAL_RAID_MAX_WAVE_SIZE.get() : 12;
    }

    public static boolean isNightUmbralRaidsAfterAwakening() {
        return SPEC.isLoaded() && NIGHT_UMBRAL_RAIDS_AFTER_AWAKENING.get();
    }

    public static boolean isUmbralIncenseAllowedAfterAwakening() {
        return !SPEC.isLoaded() || ALLOW_UMBRAL_INCENSE_AFTER_AWAKENING.get();
    }

    public static double getUmbralMobHealthMultiplier() {
        return SPEC.isLoaded() ? UMBRAL_MOB_HEALTH_MULTIPLIER.get() : 1.0D;
    }

    public static double getUmbralMobDamageMultiplier() {
        return SPEC.isLoaded() ? UMBRAL_MOB_DAMAGE_MULTIPLIER.get() : 1.0D;
    }

    public static boolean isUmbralWallSiegeEnabled() {
        return !SPEC.isLoaded() || ENABLE_UMBRAL_WALL_SIEGE.get();
    }

    public static float getUmbralWallBreachSpeedMultiplier() {
        return SPEC.isLoaded() ? UMBRAL_WALL_BREACH_SPEED_MULTIPLIER.get().floatValue() : 1.0F;
    }

    public static long getUmbralWallSiegeAlertCooldownTicks() {
        int seconds = SPEC.isLoaded() ? UMBRAL_WALL_SIEGE_ALERT_COOLDOWN_SECONDS.get() : 20;
        return Math.max(20L, seconds * 20L);
    }

    public static int getMobileBrightTorchBurnSecondsPerHp() {
        return SPEC.isLoaded() ? MOBILE_BRIGHT_TORCH_BURN_SECONDS_PER_HP.get() : 20;
    }

    public static float getBrightAuraHpRegenPerSecond() {
        return SPEC.isLoaded() ? BRIGHT_AURA_HP_REGEN_PER_SECOND.get().floatValue() : 0.25f;
    }

    public static int getMysticAuraRadius() {
        return SPEC.isLoaded() ? MYSTIC_AURA_RADIUS.get() : 14;
    }

    public static int getMysticAoeDurationTicks() {
        return SPEC.isLoaded() ? MYSTIC_AOE_DURATION_TICKS.get() : 900;
    }

    public static int getMysticSingleDurationTicks() {
        return SPEC.isLoaded() ? MYSTIC_SINGLE_DURATION_TICKS.get() : 1200;
    }

    public static List<String> getAllowedFurnaceFuels() {
        return SPEC.isLoaded()
                ? List.copyOf(ALLOWED_FURNACE_FUELS.get())
                : List.of("minecraft:coal", "minecraft:charcoal");
    }

    public static List<String> getGuardHostileWhitelist() {
        return SPEC.isLoaded() ? List.copyOf(GUARD_HOSTILE_WHITELIST.get()) : List.of();
    }

    public static List<String> getGuardHostileBlacklist() {
        return SPEC.isLoaded() ? List.copyOf(GUARD_HOSTILE_BLACKLIST.get()) : List.of();
    }

    public static double getEclipseWardenHalberdFragmentDropChance() {
        return SPEC.isLoaded() ? ECLIPSE_WARDEN_HALBERD_FRAGMENT_DROP_CHANCE.get() : 0.07D;
    }

    private EarthlingServerConfig() {}
}
