package com.greenmine.hearthling.entity.enemy;

import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.UUID;

/**
 * Server-side helper linking Umbral enemy defeats & Eclipse Sigil drops back to
 * the responsible player's ChronicleProgress.
 */
public final class UmbralChronicleHooks {
    private UmbralChronicleHooks() {}

    public static void recordEnemyDefeat(ServerLevel level, DamageSource source, String enemyId) {
        if (level == null || source == null || enemyId == null || enemyId.isBlank()) return;
        UUID ownerUuid = resolveOwnerUuid(source);
        if (ownerUuid == null) return;

        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getIfPresent(ownerUuid);
        if (settlement == null) return;

        settlement.getChronicle().recordEnemyDefeat(enemyId);
        data.setDirty();

        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (sp != null) {
            RuneStoneItem.syncSettlementSnapshot(sp);
        }
    }

    public static void recordSigilPickupOrDrop(ServerLevel level, DamageSource source, int count) {
        if (level == null || source == null || count <= 0) return;
        UUID ownerUuid = resolveOwnerUuid(source);
        if (ownerUuid == null) return;

        SettlementSavedData data = SettlementSavedData.get(level.getServer());
        PlayerSettlement settlement = data.getIfPresent(ownerUuid);
        if (settlement == null) return;

        settlement.getChronicle().recordEclipseSigilCollected(count);
        data.setDirty();

        ServerPlayer sp = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (sp != null) {
            RuneStoneItem.syncSettlementSnapshot(sp);
        }
    }

    private static UUID resolveOwnerUuid(DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker instanceof ServerPlayer sp) {
            return sp.getUUID();
        }
        if (attacker instanceof EarthlingEntity earthling && earthling.getOwnerUuid() != null) {
            return earthling.getOwnerUuid();
        }
        Entity direct = source.getDirectEntity();
        if (direct instanceof ServerPlayer sp) {
            return sp.getUUID();
        }
        if (direct instanceof EarthlingEntity earthling && earthling.getOwnerUuid() != null) {
            return earthling.getOwnerUuid();
        }
        return null;
    }
}
