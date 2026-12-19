package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.settlement.MysticSpellFocus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

/**
 * Pure, unit-testable rules for Mystic Staff reagents, Arcane Charge costs,
 * smart AUTO spell selection, delivery mode (AoE vs Single-Target), and bonus roll math.
 */
public final class MysticMagicLogic {
    public static final int AOE_CAST_COST = 25;
    public static final int SINGLE_CAST_COST = 15;
    public static final int DEFAULT_AOE_DURATION_TICKS = 900;     // 45s
    public static final int DEFAULT_SINGLE_DURATION_TICKS = 1200; // 60s
    public static final int CATALYST_EMPOWER_BONUS_TICKS = 300; // +15s
    public static final int REFILL_TRIGGER_THRESHOLD = 30;
    public static final double REFRESH_RATIO_THRESHOLD = 0.15D;

    public static final TagKey<Item> TAG_INGOTS_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/copper"));
    public static final TagKey<Item> TAG_INGOTS_BRONZE = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "ingots/bronze"));
    public static final TagKey<Item> TAG_RAW_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "raw_materials/copper"));
    public static final TagKey<Item> TAG_NUGGETS_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "nuggets/copper"));
    public static final TagKey<Item> TAG_NUGGETS_BRONZE = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "nuggets/bronze"));
    public static final TagKey<Item> TAG_BLOCKS_COPPER = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/copper"));
    public static final TagKey<Item> TAG_BLOCKS_BRONZE = ItemTags.create(ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/bronze"));

    public enum ReagentKind {
        NONE(0, false, null),
        COPPER_INGOT(50, false, null),
        RAW_COPPER(35, false, null),
        COPPER_NUGGET(6, false, null),
        COPPER_BLOCK(450, false, null),
        CATALYST_AMETHYST(60, true, MysticSpellFocus.VITALITY_HEAL),
        CATALYST_REDSTONE(40, true, MysticSpellFocus.FORTUNE_HASTE),
        CATALYST_LAPIS(50, true, MysticSpellFocus.VALOR_WARD),
        CATALYST_GOLD(50, true, MysticSpellFocus.VALOR_WARD);

        private final int chargeValue;
        private final boolean specialtyCatalyst;
        private final MysticSpellFocus empoweredFocus;

        ReagentKind(int chargeValue, boolean specialtyCatalyst, MysticSpellFocus empoweredFocus) {
            this.chargeValue = chargeValue;
            this.specialtyCatalyst = specialtyCatalyst;
            this.empoweredFocus = empoweredFocus;
        }

        public int getChargeValue() { return chargeValue; }
        public boolean isSpecialtyCatalyst() { return specialtyCatalyst; }
        public MysticSpellFocus getEmpoweredFocus() { return empoweredFocus; }
    }

    private MysticMagicLogic() {}

    public static ReagentKind classifyReagent(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ReagentKind.NONE;
        if (stack.is(Items.COPPER_INGOT) || stack.is(TAG_INGOTS_COPPER) || stack.is(TAG_INGOTS_BRONZE)) {
            return ReagentKind.COPPER_INGOT;
        }
        if (stack.is(Items.RAW_COPPER) || stack.is(TAG_RAW_COPPER)) {
            return ReagentKind.RAW_COPPER;
        }
        if (stack.is(TAG_NUGGETS_COPPER) || stack.is(TAG_NUGGETS_BRONZE)) {
            return ReagentKind.COPPER_NUGGET;
        }
        if (stack.is(Items.COPPER_BLOCK) || stack.is(TAG_BLOCKS_COPPER) || stack.is(TAG_BLOCKS_BRONZE)) {
            return ReagentKind.COPPER_BLOCK;
        }
        if (stack.is(Items.AMETHYST_SHARD)) {
            return ReagentKind.CATALYST_AMETHYST;
        }
        if (stack.is(Items.REDSTONE)) {
            return ReagentKind.CATALYST_REDSTONE;
        }
        if (stack.is(Items.LAPIS_LAZULI)) {
            return ReagentKind.CATALYST_LAPIS;
        }
        if (stack.is(Items.GOLD_INGOT)) {
            return ReagentKind.CATALYST_GOLD;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return classifyReagentById(key != null ? key.toString() : "");
    }

    public static ReagentKind classifyReagentById(String itemId) {
        if (itemId == null || itemId.isBlank()) return ReagentKind.NONE;
        String id = itemId.toLowerCase(Locale.ROOT);
        if (id.equals("minecraft:copper_ingot") || id.endsWith(":copper_ingot") || id.endsWith(":bronze_ingot")) {
            return ReagentKind.COPPER_INGOT;
        }
        if (id.equals("minecraft:raw_copper") || id.endsWith(":raw_copper")) {
            return ReagentKind.RAW_COPPER;
        }
        if (id.endsWith(":copper_nugget") || id.endsWith(":bronze_nugget")) {
            return ReagentKind.COPPER_NUGGET;
        }
        if (id.equals("minecraft:copper_block") || id.endsWith(":copper_block") || id.endsWith(":bronze_block")) {
            return ReagentKind.COPPER_BLOCK;
        }
        if (id.equals("minecraft:amethyst_shard")) return ReagentKind.CATALYST_AMETHYST;
        if (id.equals("minecraft:redstone")) return ReagentKind.CATALYST_REDSTONE;
        if (id.equals("minecraft:lapis_lazuli")) return ReagentKind.CATALYST_LAPIS;
        if (id.equals("minecraft:gold_ingot")) return ReagentKind.CATALYST_GOLD;
        return ReagentKind.NONE;
    }

    public static boolean isAllowedReagent(ReagentKind kind, boolean allowSpecialtyCatalysts) {
        if (kind == null || kind == ReagentKind.NONE) return false;
        return !kind.isSpecialtyCatalyst() || allowSpecialtyCatalysts;
    }

    public static boolean isAllowedReagentStack(ItemStack stack, boolean allowSpecialtyCatalysts) {
        return isAllowedReagent(classifyReagent(stack), allowSpecialtyCatalysts);
    }

    /**
     * Resolves the effective spell focus for AUTO mode based on nearby battlefield/base context.
     */
    public static MysticSpellFocus chooseAutoFocus(
            boolean anyAllyNeedsHealingOrMood,
            boolean hostilesThreatening,
            boolean hasFarmOrBarnContext,
            boolean hasWorkerOrPlayerContext
    ) {
        if (anyAllyNeedsHealingOrMood) {
            return MysticSpellFocus.VITALITY_HEAL;
        }
        if (hostilesThreatening) {
            return MysticSpellFocus.VALOR_WARD;
        }
        if (hasFarmOrBarnContext) {
            return MysticSpellFocus.HARVEST_FLOCK;
        }
        if (hasWorkerOrPlayerContext) {
            return MysticSpellFocus.FORTUNE_HASTE;
        }
        return MysticSpellFocus.FORTUNE_HASTE;
    }

    public static boolean shouldUseSingleTarget(boolean isEscortMode, int alliesNeedingBuffCount, boolean hasZoneBloomTarget) {
        if (isEscortMode && alliesNeedingBuffCount <= 1 && !hasZoneBloomTarget) {
            return true;
        }
        return alliesNeedingBuffCount == 1 && !hasZoneBloomTarget;
    }

    public static int getCastCost(boolean singleTarget) {
        return singleTarget ? SINGLE_CAST_COST : AOE_CAST_COST;
    }

    public static boolean needsBuffRefresh(int remainingTicks, int fullDurationTicks) {
        if (remainingTicks <= 0) return true;
        int threshold = Math.max(40, (int) Math.round(Math.max(1, fullDurationTicks) * REFRESH_RATIO_THRESHOLD));
        return remainingTicks <= threshold;
    }

    public static int computeEffectiveDuration(boolean singleTarget, boolean catalystEmpowered, int aoeBaseTicks, int singleBaseTicks) {
        int base = singleTarget ? Math.max(200, singleBaseTicks) : Math.max(200, aoeBaseTicks);
        return catalystEmpowered ? base + CATALYST_EMPOWER_BONUS_TICKS : base;
    }

    public static int rollBonusDropCount(double chance, int maxBonus, double roll01) {
        if (maxBonus <= 0 || chance <= 0.0D || roll01 >= chance) return 0;
        if (maxBonus == 1) return 1;
        return roll01 < (chance * 0.35D) ? Math.min(2, maxBonus) : 1;
    }

    public static boolean shouldPreserveBuildBlock(boolean hasFortuneHasteBuff, double roll01) {
        return hasFortuneHasteBuff && roll01 < 0.15D;
    }
}
