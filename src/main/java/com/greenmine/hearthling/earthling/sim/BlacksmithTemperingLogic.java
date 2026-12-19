package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.TemperingCatalyst;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * Earthling Anvil repair tray & material-dependent Hearth-Forged tempering logic.
 * - Forge Fuel: Coal or Charcoal
 * - Catalysts:
 *   - Copper Ingot: Durability +30% save chance
 *   - Redstone Dust: Mining / Work Speed +25%
 *   - Amethyst Shard: Attack Power +2.0
 *   - Lapis Lazuli: XP / Luck Affinity +25%
 */
public final class BlacksmithTemperingLogic {
    public static final String TAG_TEMPER = "hearthling_temper";

    private BlacksmithTemperingLogic() {}

    public static boolean isTemperableGear(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem()) return false;
        return stack.getItem() instanceof TieredItem || stack.getItem() instanceof ArmorItem || stack.getMaxDamage() > 0;
    }

    public static TemperingCatalyst getAppliedTemper(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return null;
        CompoundTag tag = cd.copyTag();
        if (!tag.contains(TAG_TEMPER)) return null;
        TemperingCatalyst cat = TemperingCatalyst.byNameOrDefault(tag.getString(TAG_TEMPER), null);
        return cat == TemperingCatalyst.AUTO ? null : cat;
    }

    public static void applyTemper(ItemStack stack, TemperingCatalyst catalyst) {
        if (stack == null || stack.isEmpty() || catalyst == null || catalyst == TemperingCatalyst.AUTO) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TAG_TEMPER, catalyst.getId()));
    }

    public static boolean shouldSaveDurability(ItemStack stack, RandomSource random) {
        return getAppliedTemper(stack) == TemperingCatalyst.COPPER && random.nextFloat() < 0.30F;
    }

    public static float computeBreakSpeedMultiplier(ItemStack stack) {
        return getAppliedTemper(stack) == TemperingCatalyst.REDSTONE ? 1.25F : 1.0F;
    }

    public static float computeBonusAttackDamage(ItemStack stack) {
        return getAppliedTemper(stack) == TemperingCatalyst.AMETHYST ? 2.0F : 0.0F;
    }

    public static int computeBonusXp(ItemStack stack, int baseXp) {
        if (baseXp <= 0 || getAppliedTemper(stack) != TemperingCatalyst.LAPIS) return baseXp;
        return baseXp + Math.max(1, Math.round(baseXp * 0.25F));
    }

    /**
     * Pure-logic check for whether Anvil station tray repair or tempering can currently make progress.
     */
    public static boolean canPerformAnvilTrayAction(
            boolean autoRepairEnabled,
            boolean temperingEnabled,
            boolean hasDamagedGear,
            boolean hasRepairMaterial,
            boolean hasGearNeedingTemper,
            boolean hasFuel,
            boolean hasCatalyst
    ) {
        if (autoRepairEnabled && hasDamagedGear && hasRepairMaterial) {
            return true;
        }
        return temperingEnabled && hasGearNeedingTemper && hasFuel && hasCatalyst;
    }

    /**
     * Returns true only when the Anvil's 9-slot tray has damaged gear with available repair material,
     * or gear needing tempering with both Coal/Charcoal fuel and a matching catalyst available.
     */
    public static boolean hasActionableAnvilStationWork(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        if (level == null || earthling == null || area == null || !area.hasStationPos()) return false;
        if (!area.isAutoRepairEnabled() && !area.isTemperingEnabled()) return false;
        BlockPos stationPos = area.getStationPos();
        if (!level.isLoaded(stationPos)) return false;
        if (!(level.getBlockEntity(stationPos) instanceof WorkStationBlockEntity stationBe)) return false;

        ItemStackHandler buffer = stationBe.getBuffer();
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        if (area.isAutoRepairEnabled()) {
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack gear = buffer.getStackInSlot(i);
                if (!gear.isEmpty() && gear.isDamaged()
                        && hasRepairMaterial(buffer, inv, chestLevel, chestPos, gear)) {
                    return true;
                }
            }
        }

        if (area.isTemperingEnabled()) {
            TemperingCatalyst desired = area.getTemperingCatalyst();
            boolean needsTemper = false;
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack gear = buffer.getStackInSlot(i);
                if (!isTemperableGear(gear)) continue;
                TemperingCatalyst existing = getAppliedTemper(gear);
                if (existing == null || (desired != TemperingCatalyst.AUTO && existing != desired)) {
                    needsTemper = true;
                    break;
                }
            }
            if (needsTemper
                    && hasForgeFuel(buffer, inv, chestLevel, chestPos)
                    && findAvailableCatalyst(buffer, inv, chestLevel, chestPos, desired) != null) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRepairMaterial(
            ItemStackHandler buffer,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            ItemStack gear
    ) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack candidate = buffer.getStackInSlot(i);
            if (!candidate.isEmpty() && BlacksmithRepairPlanner.isValidRepairMaterial(gear, candidate)) {
                return true;
            }
        }
        return inv.hasMatching(s -> BlacksmithRepairPlanner.isValidRepairMaterial(gear, s), chestLevel, chestPos);
    }

    /**
     * Executed by a Blacksmith Earthling at the Earthling Anvil:
     * 1. Repairs any damaged gear placed in the Anvil's 9-slot repair tray (no anvil wear).
     * 2. If tempering is enabled, consumes Coal/Charcoal fuel + selected catalyst (Copper/Redstone/Amethyst/Lapis)
     *    to temper untempered gear in the Anvil's tray.
     */
    public static boolean executeAnvilStationWork(
            ServerLevel level,
            EarthlingEntity earthling,
            WorkArea area
    ) {
        if (level == null || earthling == null || area == null || !area.hasStationPos()) return false;
        BlockPos stationPos = area.getStationPos();
        if (!level.isLoaded(stationPos)) return false;
        if (!(level.getBlockEntity(stationPos) instanceof WorkStationBlockEntity stationBe)) return false;

        ItemStackHandler buffer = stationBe.getBuffer();
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        // 1. Auto-Repair damaged gear in the Anvil's tray
        if (area.isAutoRepairEnabled()) {
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack gear = buffer.getStackInSlot(i);
                if (gear.isEmpty() || !gear.isDamaged()) continue;
                ItemStack mat = consumeRepairMaterial(buffer, inv, chestLevel, chestPos, gear);
                if (!mat.isEmpty()) {
                    int heal = Math.max(1, gear.getMaxDamage() / 3);
                    gear.setDamageValue(Math.max(0, gear.getDamageValue() - heal));
                    buffer.setStackInSlot(i, gear);
                    if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, stationPos)
                            && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BLACKSMITH_FLUX_REFUND_CHANCE, level.random.nextDouble())) {
                        earthling.getEarthlingInventory().insertItem(mat.copyWithCount(1));
                    }
                    playAnvilFx(level, stationPos, false);
                    return true;
                }
            }
        }

        // 2. Toggleable Material Tempering (Coal/Charcoal fuel + Copper/Redstone/Amethyst/Lapis catalyst)
        if (area.isTemperingEnabled()) {
            TemperingCatalyst desired = area.getTemperingCatalyst();
            for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
                ItemStack gear = buffer.getStackInSlot(i);
                if (!isTemperableGear(gear)) continue;
                TemperingCatalyst existing = getAppliedTemper(gear);
                if (existing != null && (desired == TemperingCatalyst.AUTO || existing == desired)) continue;

                // Check fuel (Coal/Charcoal) and catalyst availability before consuming
                if (!hasForgeFuel(buffer, inv, chestLevel, chestPos)) return false;
                TemperingCatalyst foundCat = findAvailableCatalyst(buffer, inv, chestLevel, chestPos, desired);
                if (foundCat == null) return false;

                if (consumeForgeFuel(buffer, inv, chestLevel, chestPos)
                        && consumeCatalyst(buffer, inv, chestLevel, chestPos, foundCat)) {
                    applyTemper(gear, foundCat);
                    buffer.setStackInSlot(i, gear);
                    if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, stationPos)
                            && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BLACKSMITH_FLUX_REFUND_CHANCE, level.random.nextDouble())) {
                        earthling.getEarthlingInventory().insertItem(new ItemStack(net.minecraft.world.item.Items.COAL, 1));
                    }
                    playAnvilFx(level, stationPos, true);
                    return true;
                }
            }
        }
        return false;
    }

    private static ItemStack consumeRepairMaterial(
            ItemStackHandler buffer,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            ItemStack gear
    ) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack candidate = buffer.getStackInSlot(i);
            if (!candidate.isEmpty() && BlacksmithRepairPlanner.isValidRepairMaterial(gear, candidate)) {
                return buffer.extractItem(i, 1, false);
            }
        }
        return inv.extractOne(s -> BlacksmithRepairPlanner.isValidRepairMaterial(gear, s), chestLevel, chestPos);
    }

    private static boolean hasForgeFuel(ItemStackHandler buffer, EarthlingInventory inv, ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            if (TemperingCatalyst.isForgeFuel(buffer.getStackInSlot(i))) return true;
        }
        return inv.hasMatching(TemperingCatalyst::isForgeFuel, chestLevel, chestPos);
    }

    private static boolean consumeForgeFuel(ItemStackHandler buffer, EarthlingInventory inv, ServerLevel chestLevel, BlockPos chestPos) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            if (TemperingCatalyst.isForgeFuel(buffer.getStackInSlot(i))) {
                return !buffer.extractItem(i, 1, false).isEmpty();
            }
        }
        return !inv.extractOne(TemperingCatalyst::isForgeFuel, chestLevel, chestPos).isEmpty();
    }

    private static TemperingCatalyst findAvailableCatalyst(
            ItemStackHandler buffer,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            TemperingCatalyst desired
    ) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack s = buffer.getStackInSlot(i);
            if (desired.matchesItem(s)) {
                return desired == TemperingCatalyst.AUTO ? TemperingCatalyst.fromItem(s) : desired;
            }
        }
        for (ItemStack s : inv.collectAvailableItemPool(chestLevel, chestPos, 64)) {
            if (desired.matchesItem(s)) {
                return desired == TemperingCatalyst.AUTO ? TemperingCatalyst.fromItem(s) : desired;
            }
        }
        return null;
    }

    private static boolean consumeCatalyst(
            ItemStackHandler buffer,
            EarthlingInventory inv,
            ServerLevel chestLevel,
            BlockPos chestPos,
            TemperingCatalyst catalyst
    ) {
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            if (catalyst.matchesItem(buffer.getStackInSlot(i))) {
                return !buffer.extractItem(i, 1, false).isEmpty();
            }
        }
        return !inv.extractOne(catalyst::matchesItem, chestLevel, chestPos).isEmpty();
    }

    private static void playAnvilFx(ServerLevel level, BlockPos pos, boolean tempered) {
        level.playSound(null, pos,
                tempered ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.ANVIL_USE,
                SoundSource.BLOCKS, 0.7F, tempered ? 1.25F : 1.1F);
        level.sendParticles(
                tempered ? ParticleTypes.ENCHANT : ParticleTypes.CRIT,
                pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                10, 0.28, 0.25, 0.28, 0.04);
    }

    // ---- NeoForge Gameplay Event Hooks ----

    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        if (player == null) return;
        float mult = computeBreakSpeedMultiplier(player.getMainHandItem());
        if (mult > 1.0F) {
            event.setNewSpeed(event.getNewSpeed() * mult);
        }
    }

    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            float bonus = computeBonusAttackDamage(attacker.getMainHandItem());
            if (bonus > 0.0F) {
                event.setAmount(event.getAmount() + bonus);
            }
        }
    }

    public static void onLivingExperienceDrop(LivingExperienceDropEvent event) {
        Player attacker = event.getAttackingPlayer();
        if (attacker == null) return;
        int boosted = computeBonusXp(attacker.getMainHandItem(), event.getDroppedExperience());
        if (boosted != event.getDroppedExperience()) {
            event.setDroppedExperience(boosted);
        }
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        TemperingCatalyst cat = getAppliedTemper(event.getItemStack());
        if (cat != null) {
            ChatFormatting fmt = switch (cat) {
                case COPPER -> ChatFormatting.GOLD;
                case REDSTONE -> ChatFormatting.RED;
                case AMETHYST -> ChatFormatting.LIGHT_PURPLE;
                case LAPIS -> ChatFormatting.BLUE;
                default -> ChatFormatting.GRAY;
            };
            event.getToolTip().add(Component.literal("★ Hearth-Forged: " + cat.getDisplayLabel()).withStyle(fmt));
        }
    }
}
