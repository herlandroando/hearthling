package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.client.ClientVoidPalaceState;
import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * S2C sync of active/cracking Void Palaces in the player's current dimension
 * so the client renders the 10-second sky-cracking ritual and dimensional parallax void rift.
 */
public record S2CVoidPalaceSyncPacket(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(
            UUID id,
            BlockPos riftBase,
            BlockPos palaceCenter,
            BlockPos skyRiftAnchor,
            int forwardOrdinal,
            long spawnGameTime,
            int ritualTicks,
            int ritualTotalTicks,
            boolean ritualComplete,
            boolean dissolving,
            long dissolveReadyTick
    ) {
        public static final StreamCodec<ByteBuf, Entry> STREAM_CODEC = StreamCodec.of(
                (buf, val) -> {
                    buf.writeLong(val.id.getMostSignificantBits());
                    buf.writeLong(val.id.getLeastSignificantBits());
                    BlockPos.STREAM_CODEC.encode(buf, val.riftBase);
                    BlockPos.STREAM_CODEC.encode(buf, val.palaceCenter);
                    BlockPos.STREAM_CODEC.encode(buf, val.skyRiftAnchor);
                    buf.writeByte(val.forwardOrdinal);
                    buf.writeLong(val.spawnGameTime);
                    buf.writeInt(val.ritualTicks);
                    buf.writeInt(val.ritualTotalTicks);
                    buf.writeBoolean(val.ritualComplete);
                    buf.writeBoolean(val.dissolving);
                    buf.writeLong(val.dissolveReadyTick);
                },
                buf -> new Entry(
                        new UUID(buf.readLong(), buf.readLong()),
                        BlockPos.STREAM_CODEC.decode(buf),
                        BlockPos.STREAM_CODEC.decode(buf),
                        BlockPos.STREAM_CODEC.decode(buf),
                        buf.readByte(),
                        buf.readLong(),
                        buf.readInt(),
                        buf.readInt(),
                        buf.readBoolean(),
                        buf.readBoolean(),
                        buf.readLong()
                )
        );
    }

    public static final Type<S2CVoidPalaceSyncPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "void_palace_sync"));

    public static final StreamCodec<ByteBuf, S2CVoidPalaceSyncPacket> STREAM_CODEC = StreamCodec.composite(
            Entry.STREAM_CODEC.apply(ByteBufCodecs.list()),
            S2CVoidPalaceSyncPacket::entries,
            S2CVoidPalaceSyncPacket::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(S2CVoidPalaceSyncPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;
            List<ClientVoidPalaceState.PalaceVisualEntry> list = new ArrayList<>(packet.entries().size());
            for (Entry e : packet.entries()) {
                Direction dir = Direction.from3DDataValue(e.forwardOrdinal());
                if (!dir.getAxis().isHorizontal()) {
                    dir = Direction.NORTH;
                }
                list.add(new ClientVoidPalaceState.PalaceVisualEntry(
                        e.id(),
                        e.riftBase(),
                        e.palaceCenter(),
                        e.skyRiftAnchor(),
                        dir,
                        e.spawnGameTime(),
                        e.ritualTicks(),
                        e.ritualTotalTicks(),
                        e.ritualComplete(),
                        e.dissolving(),
                        e.dissolveReadyTick(),
                        gameTime
                ));
            }
            ClientVoidPalaceState.update(list, gameTime);
        });
    }
}
