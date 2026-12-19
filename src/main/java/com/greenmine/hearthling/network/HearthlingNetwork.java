package com.greenmine.hearthling.network;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * NeoForge Payload networking for Hearthling Totem, Rune Stone Map, Earthling tasks, and alerts.
 */
public final class HearthlingNetwork {
    private static final String PROTOCOL_VERSION = "12";

    private HearthlingNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        registrar.playToServer(
                C2SUpdateEarthlingTaskPacket.TYPE,
                C2SUpdateEarthlingTaskPacket.STREAM_CODEC,
                C2SUpdateEarthlingTaskPacket::handle
        );
        registrar.playToServer(
                C2SEarthlingActionPacket.TYPE,
                C2SEarthlingActionPacket.STREAM_CODEC,
                C2SEarthlingActionPacket::handle
        );
        registrar.playToClient(
                S2CEarthlingAlertPacket.TYPE,
                S2CEarthlingAlertPacket.STREAM_CODEC,
                S2CEarthlingAlertPacket::handle
        );
        registrar.playToServer(
                C2SPingEarthlingPacket.TYPE,
                C2SPingEarthlingPacket.STREAM_CODEC,
                C2SPingEarthlingPacket::handle
        );
        registrar.playToClient(
                S2CEarthlingPingPacket.TYPE,
                S2CEarthlingPingPacket.STREAM_CODEC,
                S2CEarthlingPingPacket::handle
        );
        registrar.playToClient(
                S2COpenTotemScreenPacket.TYPE,
                S2COpenTotemScreenPacket.STREAM_CODEC,
                S2COpenTotemScreenPacket::handle
        );
        registrar.playToServer(
                C2STotemActionPacket.TYPE,
                C2STotemActionPacket.STREAM_CODEC,
                C2STotemActionPacket::handle
        );
        registrar.playToClient(
                S2CSettlementSnapshotPacket.TYPE,
                S2CSettlementSnapshotPacket.STREAM_CODEC,
                S2CSettlementSnapshotPacket::handle
        );
        registrar.playToServer(
                C2SRequestMapSlicePacket.TYPE,
                C2SRequestMapSlicePacket.STREAM_CODEC,
                C2SRequestMapSlicePacket::handle
        );
        registrar.playToClient(
                S2CMapSlicePacket.TYPE,
                S2CMapSlicePacket.STREAM_CODEC,
                S2CMapSlicePacket::handle
        );
        registrar.playToServer(
                C2SWorkAreaCommandPacket.TYPE,
                C2SWorkAreaCommandPacket.STREAM_CODEC,
                C2SWorkAreaCommandPacket::handle
        );
        registrar.playToServer(
                C2SOpenRuneStonePacket.TYPE,
                C2SOpenRuneStonePacket.STREAM_CODEC,
                C2SOpenRuneStonePacket::handle
        );
        registrar.playToClient(
                S2COpenChestLinkScreenPacket.TYPE,
                S2COpenChestLinkScreenPacket.STREAM_CODEC,
                S2COpenChestLinkScreenPacket::handle
        );
        registrar.playToServer(
                C2SSaveChestLinksPacket.TYPE,
                C2SSaveChestLinksPacket.STREAM_CODEC,
                C2SSaveChestLinksPacket::handle
        );
        registrar.playToClient(
                S2COpenMineGateScreenPacket.TYPE,
                S2COpenMineGateScreenPacket.STREAM_CODEC,
                S2COpenMineGateScreenPacket::handle
        );
        registrar.playToServer(
                C2SMineGateActionPacket.TYPE,
                C2SMineGateActionPacket.STREAM_CODEC,
                C2SMineGateActionPacket::handle
        );
        registrar.playToServer(
                C2SWeaveSwingPacket.TYPE,
                C2SWeaveSwingPacket.STREAM_CODEC,
                C2SWeaveSwingPacket::handle
        );
        registrar.playToClient(
                S2CVoidWeaverHudPacket.TYPE,
                S2CVoidWeaverHudPacket.STREAM_CODEC,
                S2CVoidWeaverHudPacket::handle
        );
        registrar.playToClient(
                S2CVoidWeaverDramaPacket.TYPE,
                S2CVoidWeaverDramaPacket.STREAM_CODEC,
                S2CVoidWeaverDramaPacket::handle
        );
        registrar.playToClient(
                S2CVoidPalaceSyncPacket.TYPE,
                S2CVoidPalaceSyncPacket.STREAM_CODEC,
                S2CVoidPalaceSyncPacket::handle
        );
        registrar.playToClient(
                S2COpenWorkStationScreenPacket.TYPE,
                S2COpenWorkStationScreenPacket.STREAM_CODEC,
                S2COpenWorkStationScreenPacket::handle
        );
        registrar.playToServer(
                C2SWorkStationActionPacket.TYPE,
                C2SWorkStationActionPacket.STREAM_CODEC,
                C2SWorkStationActionPacket::handle
        );
    }
}
