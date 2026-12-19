package com.greenmine.hearthling.settlement;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.RoamingMinePlanner;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.entity.EarthlingSavedData;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Pure spatial service for capped-cylinder Bright Aura coverage
 * (Totem 64r XZ / ±24 Y, Bright Torch 24r XZ / ±12 Y, Mobile Bright Torch 14r XZ / ±12 Y),
 * Rune Stone Fog-of-War visibility, and nearest safe-point lookup for Scared Earthlings.
 */
public final class BrightAuraService {
    public static final int TOTEM_AURA_RADIUS = 64;
    public static final int TOTEM_AURA_Y_RADIUS = 24;
    public static final int BRIGHT_TORCH_RADIUS = BrightTorchRecord.DEFAULT_RADIUS;
    public static final int BRIGHT_TORCH_Y_RADIUS = BrightTorchRecord.DEFAULT_Y_RADIUS;
    public static final int MOBILE_BRIGHT_TORCH_RADIUS = 14;
    public static final int MOBILE_BRIGHT_TORCH_Y_RADIUS = 12;

    public record MobileAuraSource(String dimension, BlockPos pos, int radius, int yRadius) {
        public MobileAuraSource(String dimension, BlockPos pos, int radius) {
            this(dimension, pos, radius, MOBILE_BRIGHT_TORCH_Y_RADIUS);
        }
    }

    private record CachedMobileAuras(int tickCount, List<MobileAuraSource> sources) {}
    private static final int MOBILE_AURA_CACHE_TICKS = 10;
    private static final Map<MinecraftServer, Map<UUID, CachedMobileAuras>> MOBILE_AURA_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    private BrightAuraService() {}

    public static boolean isInsideBrightAura(PlayerSettlement settlement, String dimension, BlockPos pos) {
        return isInsideBrightAura(settlement, dimension, pos, List.of());
    }

    public static boolean isInsideBrightAura(
            PlayerSettlement settlement,
            String dimension,
            BlockPos pos,
            Collection<MobileAuraSource> mobileSources
    ) {
        if (settlement == null || dimension == null || pos == null) return false;
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            if (Math.abs(y - tp.getY()) <= TOTEM_AURA_Y_RADIUS) {
                long dx = (long) x - tp.getX();
                long dz = (long) z - tp.getZ();
                if (dx * dx + dz * dz <= (long) TOTEM_AURA_RADIUS * TOTEM_AURA_RADIUS) {
                    return true;
                }
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed()) continue;
            if (!dimension.equals(torch.getDimension())) continue;
            BlockPos bp = torch.getPos();
            if (Math.abs(y - bp.getY()) > torch.getEffectiveYRadius()) continue;
            long dx = (long) x - bp.getX();
            long dz = (long) z - bp.getZ();
            long r = torch.getEffectiveRadius();
            if (dx * dx + dz * dz <= r * r) {
                return true;
            }
        }

        if (mobileSources != null) {
            for (MobileAuraSource source : mobileSources) {
                if (source == null || source.pos() == null || !dimension.equals(source.dimension())) continue;
                if (Math.abs(y - source.pos().getY()) > source.yRadius()) continue;
                long dx = (long) x - source.pos().getX();
                long dz = (long) z - source.pos().getZ();
                long r = source.radius();
                if (dx * dx + dz * dz <= r * r) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Checks horizontal circular Bright Aura coverage (also used for Rune Stone Fog of War).
     */
    public static boolean isInsideBrightAuraXZ(PlayerSettlement settlement, String dimension, int x, int z) {
        return isInsideBrightAuraXZ(settlement, dimension, x, z, List.of());
    }

    public static boolean isInsideBrightAuraXZ(
            PlayerSettlement settlement,
            String dimension,
            int x,
            int z,
            Collection<MobileAuraSource> mobileSources
    ) {
        if (settlement == null || dimension == null) return false;

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            long dx = (long) x - tp.getX();
            long dz = (long) z - tp.getZ();
            if (dx * dx + dz * dz <= (long) TOTEM_AURA_RADIUS * TOTEM_AURA_RADIUS) {
                return true;
            }
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed()) continue;
            if (!dimension.equals(torch.getDimension())) continue;
            BlockPos bp = torch.getPos();
            long dx = (long) x - bp.getX();
            long dz = (long) z - bp.getZ();
            long r = torch.getEffectiveRadius();
            if (dx * dx + dz * dz <= r * r) {
                return true;
            }
        }

        if (mobileSources != null) {
            for (MobileAuraSource source : mobileSources) {
                if (source == null || source.pos() == null || !dimension.equals(source.dimension())) continue;
                long dx = (long) x - source.pos().getX();
                long dz = (long) z - source.pos().getZ();
                long r = source.radius();
                if (dx * dx + dz * dz <= r * r) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Validates that a Work Area's 8 bounding corners and 3D center are covered by Bright Aura (XZ + Y radius).
     */
    public static boolean isWorkAreaCovered(PlayerSettlement settlement, String dimension, BlockPos minPos, BlockPos maxPos) {
        if (settlement == null || dimension == null || minPos == null || maxPos == null) return false;
        int minX = Math.min(minPos.getX(), maxPos.getX());
        int maxX = Math.max(minPos.getX(), maxPos.getX());
        int minY = Math.min(minPos.getY(), maxPos.getY());
        int maxY = Math.max(minPos.getY(), maxPos.getY());
        int minZ = Math.min(minPos.getZ(), maxPos.getZ());
        int maxZ = Math.max(minPos.getZ(), maxPos.getZ());
        int midX = (minX + maxX) / 2;
        int midY = (minY + maxY) / 2;
        int midZ = (minZ + maxZ) / 2;

        return isInsideBrightAura(settlement, dimension, new BlockPos(minX, minY, minZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(maxX, minY, minZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(minX, minY, maxZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(maxX, minY, maxZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(minX, maxY, minZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(maxX, maxY, minZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(minX, maxY, maxZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(maxX, maxY, maxZ))
                && isInsideBrightAura(settlement, dimension, new BlockPos(midX, midY, midZ));
    }

    /**
     * Finds the nearest active Bright Aura anchor (Totem, Bright Torch, or mobile carrier) in the same dimension.
     */
    public static BlockPos findNearestSafePoint(PlayerSettlement settlement, String dimension, BlockPos from) {
        return findNearestSafePoint(settlement, dimension, from, List.of());
    }

    public static BlockPos findNearestSafePoint(
            PlayerSettlement settlement,
            String dimension,
            BlockPos from,
            Collection<MobileAuraSource> mobileSources
    ) {
        if (settlement == null || dimension == null || from == null) return null;
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;

        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            BlockPos tp = settlement.getTotemPos();
            best = tp;
            bestDistSq = tp.distSqr(from);
        }

        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed() || !dimension.equals(torch.getDimension())) continue;
            double d = torch.getPos().distSqr(from);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = torch.getPos();
            }
        }

        if (mobileSources != null) {
            for (MobileAuraSource source : mobileSources) {
                if (source == null || source.pos() == null || !dimension.equals(source.dimension())) continue;
                double d = source.pos().distSqr(from);
                if (d < bestDistSq) {
                    bestDistSq = d;
                    best = source.pos();
                }
            }
        }
        return best;
    }

    /**
     * Collects bounding boxes of all active Bright Aura sources near {@code center}.
     */
    public static List<RoamingMinePlanner.Box> collectAuraBoxesNear(
            PlayerSettlement settlement,
            String dimension,
            BlockPos center,
            Collection<MobileAuraSource> mobileSources,
            int maxHorizDist
    ) {
        if (settlement == null || dimension == null || center == null) {
            return List.of();
        }
        List<RoamingMinePlanner.Box> boxes = new ArrayList<>();
        if (settlement.hasPlacedTotem() && dimension.equals(settlement.getTotemDimension())) {
            addAuraBoxIfNear(boxes, settlement.getTotemPos(), TOTEM_AURA_RADIUS, TOTEM_AURA_Y_RADIUS, center, maxHorizDist);
        }
        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            if (torch.isDestroyed() || !dimension.equals(torch.getDimension())) continue;
            addAuraBoxIfNear(boxes, torch.getPos(), torch.getEffectiveRadius(), torch.getEffectiveYRadius(), center, maxHorizDist);
        }
        if (mobileSources != null) {
            for (MobileAuraSource source : mobileSources) {
                if (source == null || source.pos() == null || !dimension.equals(source.dimension())) continue;
                addAuraBoxIfNear(boxes, source.pos(), source.radius(), source.yRadius(), center, maxHorizDist);
            }
        }
        return boxes;
    }

    private static void addAuraBoxIfNear(
            List<RoamingMinePlanner.Box> out,
            BlockPos sourcePos,
            int radius,
            int yRadius,
            BlockPos center,
            int maxHorizDist
    ) {
        if (sourcePos == null || radius <= 0 || yRadius <= 0) return;
        int reach = radius + Math.max(0, maxHorizDist);
        if (Math.abs(sourcePos.getX() - center.getX()) > reach
                || Math.abs(sourcePos.getZ() - center.getZ()) > reach) {
            return;
        }
        out.add(new RoamingMinePlanner.Box(
                sourcePos.getX() - radius,
                sourcePos.getY() - yRadius,
                sourcePos.getZ() - radius,
                sourcePos.getX() + radius,
                sourcePos.getY() + yRadius,
                sourcePos.getZ() + radius
        ));
    }

    /**
     * Collects active mobile Bright Aura sources carried by the owner player (offhand)
     * or by any alive owned Earthling carrying a lit Bright Torch in its inventory.
     */
    public static List<MobileAuraSource> collectMobileAuraSources(MinecraftServer server, UUID ownerUuid) {
        if (server == null || ownerUuid == null) return List.of();
        int nowTick = server.getTickCount();
        Map<UUID, CachedMobileAuras> perOwner = MOBILE_AURA_CACHE.computeIfAbsent(
                server, s -> Collections.synchronizedMap(new HashMap<>()));
        CachedMobileAuras cached = perOwner.get(ownerUuid);
        if (cached != null && nowTick >= cached.tickCount() && (nowTick - cached.tickCount()) < MOBILE_AURA_CACHE_TICKS) {
            return cached.sources();
        }

        int mobileRadius = EarthlingServerConfig.getMobileBrightTorchRadius();
        List<MobileAuraSource> sources = new ArrayList<>();

        ServerPlayer owner = server.getPlayerList().getPlayer(ownerUuid);
        if (owner != null && owner.isAlive()) {
            ItemStack offhand = owner.getOffhandItem();
            if (offhand.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(offhand) > 0) {
                sources.add(new MobileAuraSource(
                        owner.level().dimension().location().toString(),
                        owner.blockPosition(),
                        mobileRadius,
                        MOBILE_BRIGHT_TORCH_Y_RADIUS
                ));
            }
        }

        Set<UUID> candidateEntityIds = new LinkedHashSet<>(
                EarthlingSavedData.get(server).getActiveEntitiesForOwner(ownerUuid)
        );
        PlayerSettlement settlement = SettlementSavedData.get(server).getIfPresent(ownerUuid);
        if (settlement != null) {
            for (EarthlingRecord rec : settlement.getEarthlings()) {
                if (rec.getStatus() == EarthlingRecord.Status.ACTIVE && rec.getActiveEntityId() != null) {
                    candidateEntityIds.add(rec.getActiveEntityId());
                }
            }
        }

        if (!candidateEntityIds.isEmpty()) {
            for (ServerLevel level : server.getAllLevels()) {
                String dim = level.dimension().location().toString();
                for (UUID entityId : candidateEntityIds) {
                    Entity ent = level.getEntity(entityId);
                    if (ent instanceof EarthlingEntity carrier
                            && carrier.isAlive()
                            && ownerUuid.equals(carrier.getOwnerUuid())
                            && hasActiveMobileTorch(carrier.getEarthlingInventory())) {
                        sources.add(new MobileAuraSource(dim, carrier.blockPosition(), mobileRadius, MOBILE_BRIGHT_TORCH_Y_RADIUS));
                    }
                }
            }
        }

        List<MobileAuraSource> immutable = List.copyOf(sources);
        perOwner.put(ownerUuid, new CachedMobileAuras(nowTick, immutable));
        return immutable;
    }

    private static boolean hasActiveMobileTorch(EarthlingInventory inv) {
        if (inv == null) return false;
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack s = inv.getHandler().getStackInSlot(i);
            if (s.is(ModItems.BRIGHT_TORCH.get()) && BrightTorchItemHelper.getFuel(s) > 0) {
                return true;
            }
        }
        return false;
    }
}
