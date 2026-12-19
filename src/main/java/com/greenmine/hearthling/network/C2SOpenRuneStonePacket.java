package com.greenmine.hearthling.network;

import com.greenmine.hearthling.HearthlingMod;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> Server request to open the Rune Stone Command Map via keybind when carrying a Rune Stone.
 */
public final class C2SOpenRuneStonePacket implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<C2SOpenRuneStonePacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(HearthlingMod.MOD_ID, "c2s_open_rune_stone"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SOpenRuneStonePacket> STREAM_CODEC =
            StreamCodec.ofMember(C2SOpenRuneStonePacket::encode, C2SOpenRuneStonePacket::decode);

    public C2SOpenRuneStonePacket() {}

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void encode(C2SOpenRuneStonePacket msg, FriendlyByteBuf buf) {}

    public static C2SOpenRuneStonePacket decode(FriendlyByteBuf buf) {
        return new C2SOpenRuneStonePacket();
    }

    public static void handle(C2SOpenRuneStonePacket msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp)) return;
            if (!hasRuneStone(sp.getInventory())) {
                sp.displayClientMessage(Component.translatable("msg.hearthling.no_rune_stone"), true);
                return;
            }
            RuneStoneItem.openRuneStoneFor(sp);
        });
    }

    private static boolean hasRuneStone(Inventory inv) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.is(ModItems.RUNE_STONE.get())) {
                return true;
            }
        }
        return false;
    }
}
