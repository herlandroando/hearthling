package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.block.entity.WorkStationBlockEntity;
import com.greenmine.hearthling.earthling.task.CopperDrillLogic;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.lang.reflect.Field;

/**
 * Runtime Copper Boost service for all 10 Job Tool Blocks:
 * checks & refills station Copper Charge (Station Buffer -> Earthling Inventory -> Linked Chests),
 * syncs station BlockEntity visual flags, and applies particle/audio feedback.
 */
public final class StationCopperBoostService {
    private static final long REFILL_MISS_COOLDOWN_TICKS = 60L;
    private static final long EMPTY_BUBBLE_COOLDOWN_TICKS = 400L;
    private static final Field FURNACE_DATA_ACCESS_FIELD = resolveFurnaceDataField();

    private StationCopperBoostService() {}

    private static Field resolveFurnaceDataField() {
        try {
            Field f = AbstractFurnaceBlockEntity.class.getDeclaredField("dataAccess");
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Surges an active or newly loaded furnace/smoker/blast-furnace with faster cook progress
     * and +25% stretched fuel burn duration when the station's Copper Boost is active.
     */
    public static void applyFurnaceCopperSurge(
            ServerLevel level,
            BlockPos pos,
            AbstractFurnaceBlockEntity furnace,
            int progressBoost
    ) {
        if (level == null || furnace == null || FURNACE_DATA_ACCESS_FIELD == null) return;
        try {
            if (!(FURNACE_DATA_ACCESS_FIELD.get(furnace) instanceof ContainerData data)) return;
            int litTime = data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME);
            if (litTime > 0) {
                int stretched = StationCopperBoostLogic.computeStretchedBurnTime(litTime);
                data.set(AbstractFurnaceBlockEntity.DATA_LIT_TIME, stretched);
                int litDur = data.get(AbstractFurnaceBlockEntity.DATA_LIT_DURATION);
                if (stretched > litDur) {
                    data.set(AbstractFurnaceBlockEntity.DATA_LIT_DURATION, stretched);
                }
            }
            int totalTime = data.get(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME);
            if (totalTime > 1 && progressBoost > 0) {
                int cur = data.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS);
                int boosted = StationCopperBoostLogic.computeBoostedFurnaceProgress(cur, totalTime, progressBoost);
                if (boosted > cur) {
                    data.set(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS, boosted);
                }
            }
            furnace.setChanged();
            if (pos != null) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        pos.getX() + 0.5D, pos.getY() + 0.95D, pos.getZ() + 0.5D,
                        4, 0.2D, 0.15D, 0.2D, 0.03D);
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean isStationBoostReady(ServerLevel level, EarthlingEntity earthling, WorkArea area) {
        if (level == null || earthling == null || area == null || !area.isCopperBoostEnabled()) {
            if (earthling != null) {
                earthling.syncStationCopperBoostState(area);
            }
            return false;
        }
        if (area.getCopperCharge() > 0) {
            syncStationBlockEntityFlag(level, area, true);
            earthling.syncStationCopperBoostState(area);
            return true;
        }

        long now = level.getGameTime();
        if (!earthling.canAttemptStationCopperRefill(area.getId(), now, REFILL_MISS_COOLDOWN_TICKS)) {
            syncStationBlockEntityFlag(level, area, false);
            earthling.syncStationCopperBoostState(area);
            return false;
        }

        int refilled = tryRefillStationCharge(level, earthling, area);
        if (refilled > 0) {
            area.setCopperCharge(area.getCopperCharge() + refilled);
            SettlementSavedData.get(level.getServer()).setDirty();
            syncStationBlockEntityFlag(level, area, true);
            earthling.syncStationCopperBoostState(area);

            BlockPos fxPos = area.hasStationPos() ? area.getStationPos() : earthling.blockPosition();
            ServerLevel fxLevel = resolveStationLevel(level, area);
            if (fxLevel != null && fxLevel.isLoaded(fxPos)) {
                fxLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        fxPos.getX() + 0.5D, fxPos.getY() + 1.05D, fxPos.getZ() + 0.5D,
                        8, 0.25D, 0.20D, 0.25D, 0.05D);
                fxLevel.playSound(null, fxPos, SoundEvents.COPPER_HIT, SoundSource.BLOCKS, 0.55F, 1.35F);
            }
            return true;
        }

        earthling.markStationCopperRefillMiss(area.getId(), now);
        syncStationBlockEntityFlag(level, area, false);
        earthling.syncStationCopperBoostState(area);
        if (earthling.canShowStationCopperEmptyBubble(now, EMPTY_BUBBLE_COOLDOWN_TICKS)
                && !earthling.hasActiveSpeechBubble()) {
            earthling.showSpeechBubble("Need Copper Ingots for Boost!", EarthlingEntity.SpeechStyle.NORMAL, 60);
        }
        return false;
    }

    public static boolean tryConsumeBoostCharge(ServerLevel level, EarthlingEntity earthling, BlockPos fxPos) {
        if (level == null || earthling == null) return false;
        WorkArea area = earthling.resolveCurrentWorkArea(level);
        if (!isStationBoostReady(level, earthling, area)) {
            return false;
        }
        area.consumeCopperCharge(1);
        SettlementSavedData.get(level.getServer()).setDirty();
        syncStationBlockEntityFlag(level, area, area.isCopperBoostActive());
        earthling.syncStationCopperBoostState(area);

        BlockPos p = fxPos != null ? fxPos : earthling.blockPosition();
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                p.getX() + 0.5D, p.getY() + 0.65D, p.getZ() + 0.5D,
                4, 0.25D, 0.25D, 0.25D, 0.04D);
        return true;
    }

    public static void syncStationBlockEntityFlag(ServerLevel level, WorkArea area, boolean active) {
        if (level == null || area == null || !area.hasStationPos()) return;
        ServerLevel stationLevel = resolveStationLevel(level, area);
        if (stationLevel == null || !stationLevel.isLoaded(area.getStationPos())) return;
        if (stationLevel.getBlockEntity(area.getStationPos()) instanceof WorkStationBlockEntity be) {
            be.setCopperBoostActive(active);
        }
    }

    private static int tryRefillStationCharge(ServerLevel level, EarthlingEntity earthling, WorkArea area) {
        // 1. Station 9-slot buffer (prefer Ingots before Blocks)
        int fromBuffer = consumeFromStationBuffer(level, area);
        if (fromBuffer > 0) {
            return fromBuffer;
        }
        // 2 & 3. Earthling Inventory -> Linked Chests
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        return earthling.getEarthlingInventory().consumeCopperDrillFuel(chestLevel, chestPos);
    }

    private static int consumeFromStationBuffer(ServerLevel level, WorkArea area) {
        if (!area.hasStationPos()) return 0;
        ServerLevel stationLevel = resolveStationLevel(level, area);
        if (stationLevel == null || !stationLevel.isLoaded(area.getStationPos())) return 0;
        if (!(stationLevel.getBlockEntity(area.getStationPos()) instanceof WorkStationBlockEntity be)) {
            return 0;
        }
        ItemStackHandler buf = be.getBuffer();
        int blockSlot = -1;
        for (int i = 0; i < WorkStationBlockEntity.BUFFER_SLOTS; i++) {
            ItemStack s = buf.getStackInSlot(i);
            CopperDrillLogic.DrillFuelKind kind = StationCopperBoostLogic.classifyFuel(s);
            if (kind == CopperDrillLogic.DrillFuelKind.COPPER_INGOT) {
                if (!buf.extractItem(i, 1, false).isEmpty()) {
                    be.setChanged();
                    return StationCopperBoostLogic.INGOT_CHARGE;
                }
            } else if (kind == CopperDrillLogic.DrillFuelKind.COPPER_BLOCK && blockSlot < 0) {
                blockSlot = i;
            }
        }
        if (blockSlot >= 0 && !buf.extractItem(blockSlot, 1, false).isEmpty()) {
            be.setChanged();
            return StationCopperBoostLogic.BLOCK_CHARGE;
        }
        return 0;
    }

    private static ServerLevel resolveStationLevel(ServerLevel fallbackLevel, WorkArea area) {
        if (fallbackLevel == null || area == null) return null;
        if (fallbackLevel.dimension().location().toString().equals(area.getDimension())) {
            return fallbackLevel;
        }
        ResourceLocation dimRl = ResourceLocation.tryParse(area.getDimension());
        if (dimRl == null) return null;
        return fallbackLevel.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
    }
}
