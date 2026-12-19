package com.greenmine.hearthling.client;

import com.greenmine.hearthling.client.gui.ChestLinkScreen;
import com.greenmine.hearthling.client.gui.HearthlingTotemScreen;
import com.greenmine.hearthling.client.gui.MineShaftGateScreen;
import com.greenmine.hearthling.client.gui.RuneStoneScreen;
import com.greenmine.hearthling.client.gui.WorkStationScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/**
 * Client-only handlers invoked from S2C network payloads so dedicated servers never classload Screen/Minecraft.
 */
public final class ClientPacketHandlers {
    private ClientPacketHandlers() {}

    public static void handleAlert(String translationKey, boolean isError) {
        ClientAlertHandler.onAlert(translationKey, isError);
    }

    public static void handlePing(int entityId, String name, double x, double y, double z, int durationTicks) {
        EarthlingPingManager.onPingReceived(entityId, name, x, y, z, durationTicks);
    }

    public static void handleMapSlice(int centerX, int sliceY, int centerZ, int step, boolean surfaceMode, int[] pixels) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RuneStoneScreen screen) {
            screen.updateMapSlice(centerX, sliceY, centerZ, step, surfaceMode, pixels);
        }
    }

    public static void handleOpenTotemScreen(BlockPos totemPos, CompoundTag settlementNbt, String feedbackMessage) {
        ClientSettlementCache.update(settlementNbt);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof HearthlingTotemScreen screen) {
            screen.refreshSnapshot(settlementNbt, feedbackMessage);
        } else {
            mc.setScreen(new HearthlingTotemScreen(totemPos, settlementNbt, feedbackMessage));
        }
    }

    public static void handleSettlementSnapshot(String dimension, BlockPos mapCenter, CompoundTag settlementNbt,
                                               boolean openScreen, String feedback) {
        ClientSettlementCache.update(settlementNbt);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof RuneStoneScreen screen) {
            screen.updateSettlement(settlementNbt, feedback);
        } else if (openScreen) {
            mc.setScreen(new RuneStoneScreen(dimension, mapCenter, settlementNbt, feedback));
        }
    }

    public static void handleOpenChestLinkScreen(BlockPos chestPos, String dimension, String containerName, CompoundTag settlementNbt) {
        ClientSettlementCache.update(settlementNbt);
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ChestLinkScreen(chestPos, dimension, containerName, settlementNbt));
    }

    public static void handleOpenMineGateScreen(BlockPos gatePos, java.util.UUID gateId, CompoundTag settlementNbt, String feedbackMessage) {
        ClientSettlementCache.update(settlementNbt);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MineShaftGateScreen screen && screen.isForGate(gateId)) {
            screen.refreshSnapshot(settlementNbt, feedbackMessage);
        } else {
            mc.setScreen(new MineShaftGateScreen(gatePos, gateId, settlementNbt, feedbackMessage));
        }
    }

    public static void handleOpenWorkStationScreen(
            BlockPos stationPos,
            java.util.UUID areaId,
            CompoundTag settlementNbt,
            CompoundTag stationSummaryNbt,
            String feedbackMessage
    ) {
        ClientSettlementCache.update(settlementNbt);
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof WorkStationScreen screen && screen.isForArea(areaId)) {
            screen.refreshSnapshot(settlementNbt, stationSummaryNbt, feedbackMessage);
        } else {
            mc.setScreen(new WorkStationScreen(stationPos, areaId, settlementNbt, stationSummaryNbt, feedbackMessage));
        }
    }

    public static void handleVoidWeaverHud(
            boolean darkSight,
            boolean brightAura,
            boolean bound,
            int swingsDone,
            int swingsRequired,
            int bindTicksRemaining,
            int bindTotalTicks,
            int openCrackCount
    ) {
        ClientVoidWeaverState.update(
                darkSight,
                brightAura,
                bound,
                swingsDone,
                swingsRequired,
                bindTicksRemaining,
                bindTotalTicks,
                openCrackCount
        );
    }

    public static void handleVoidWeaverDrama(
            float shakeIntensity,
            int shakeDurationTicks,
            int flashColorArgb,
            int flashDurationTicks
    ) {
        ClientVoidWeaverState.triggerDrama(
                shakeIntensity,
                shakeDurationTicks,
                flashColorArgb,
                flashDurationTicks
        );
    }
}
