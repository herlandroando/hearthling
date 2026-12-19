package com.greenmine.hearthling.client;

import com.greenmine.hearthling.settlement.PlayerSettlement;
import net.minecraft.nbt.CompoundTag;

/**
 * Client-side cache of the player's latest settlement snapshot (Totem, Bright Torches, Work Areas)
 * used for rendering in-world 3D Bright Aura rings and Work Area wireframes.
 */
public final class ClientSettlementCache {
    private static PlayerSettlement cachedSettlement;

    private ClientSettlementCache() {}

    public static void update(CompoundTag settlementNbt) {
        if (settlementNbt != null && !settlementNbt.isEmpty()) {
            cachedSettlement = PlayerSettlement.fromNbt(settlementNbt);
        }
    }

    public static PlayerSettlement get() {
        return cachedSettlement;
    }

    public static void clear() {
        cachedSettlement = null;
    }
}
