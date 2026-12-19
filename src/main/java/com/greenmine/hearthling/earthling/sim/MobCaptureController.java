package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.task.EarthlingWorkState;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.item.MobCaptureOrbItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Captures living mobs into Mob Capture Orbs and either transports them to the Pen Release Point
 * (reusing the Orb) or stores filled Orbs inside the Linked Chest.
 */
public final class MobCaptureController {
    private MobCaptureController() {}

    public static BlockPos resolvePenPos(EarthlingEntity earthling, TaskSettings settings, BlockPos origin) {
        if (settings != null && settings.hasSecondaryPoint()) {
            return new BlockPos(settings.getSecondaryX(), settings.getSecondaryY(), settings.getSecondaryZ());
        }
        return origin != null ? origin : earthling.blockPosition();
    }

    public static boolean isCarryingCapturedMob(EarthlingEntity earthling) {
        return earthling != null && MobCaptureOrbItem.hasCapturedMob(earthling.getCarriedCaptureOrb());
    }

    public static LivingEntity findCaptureTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;
        BlockPos penPos = resolvePenPos(earthling, settings, origin);
        boolean allowHostileServer = EarthlingServerConfig.ENABLE_MOB_CAPTURE_HOSTILES.get();

        AABB box = new AABB(origin).inflate(radius, 5.0, radius);
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> CaptureFilter.canEarthlingCapture(e, settings, penPos, allowHostileServer)
        );

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double d = earthling.distanceToSqr(candidate);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = candidate;
            }
        }
        return best;
    }

    public static boolean hasEmptyOrbAvailable(ServerLevel level, EarthlingEntity earthling) {
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        return inv.hasMatching(
                s -> s.getItem() instanceof MobCaptureOrbItem && !MobCaptureOrbItem.hasCapturedMob(s),
                chestLevel,
                chestPos
        );
    }

    public static boolean captureTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            LivingEntity target
    ) {
        if (target == null || !target.isAlive()) return false;
        BlockPos penPos = resolvePenPos(earthling, settings, earthling.getWorkOrigin());
        if (!CaptureFilter.canEarthlingCapture(target, settings, penPos, EarthlingServerConfig.ENABLE_MOB_CAPTURE_HOSTILES.get())) {
            return false;
        }

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        ItemStack orb = inv.extractOne(
                s -> s.getItem() instanceof MobCaptureOrbItem && !MobCaptureOrbItem.hasCapturedMob(s),
                chestLevel,
                chestPos
        );
        if (orb.isEmpty()) {
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_ORB);
            earthling.notifyOwnerThrottled("msg.hearthling.alert.no_orb", EarthlingWorkState.PAUSED_NO_ORB);
            return false;
        }

        earthling.swing(InteractionHand.MAIN_HAND);
        if (!MobCaptureOrbItem.captureIntoOrb(orb, target)) {
            returnOrbToInventoryOrChest(level, earthling, settings, orb);
            return false;
        }

        if (settings.isCaptureReleaseAtPen()) {
            earthling.setCarriedCaptureOrb(orb);
            earthling.setSimActivity(SimActivity.TRANSPORTING_MOB);
        } else {
            storeFilledOrb(level, earthling, settings, orb);
        }
        return true;
    }

    public static boolean deliverCarriedMob(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos penPos
    ) {
        ItemStack carried = earthling.getCarriedCaptureOrb();
        if (!MobCaptureOrbItem.hasCapturedMob(carried)) {
            earthling.setCarriedCaptureOrb(ItemStack.EMPTY);
            return false;
        }

        if (settings.isCaptureReleaseAtPen()) {
            earthling.swing(InteractionHand.MAIN_HAND);
            MobCaptureOrbItem.releaseFromOrb(level, carried, penPos);
            earthling.setCarriedCaptureOrb(ItemStack.EMPTY);
            returnOrbToInventoryOrChest(level, earthling, settings, carried);
            return true;
        }

        if (storeFilledOrb(level, earthling, settings, carried)) {
            earthling.setCarriedCaptureOrb(ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    private static boolean storeFilledOrb(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            ItemStack filledOrb
    ) {
        if (!earthling.ensureStorageReadyForHarvest(settings)) {
            earthling.setCarriedCaptureOrb(filledOrb);
            return false;
        }
        earthling.routeDropsToChestOrGround(level, earthling.blockPosition(), List.of(filledOrb));
        return true;
    }

    private static void returnOrbToInventoryOrChest(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            ItemStack orb
    ) {
        ItemStack rem = earthling.getEarthlingInventory().insertItem(orb);
        if (!rem.isEmpty()) {
            ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
            BlockPos chestPos = earthling.getLinkedChestPos();
            if (chestLevel != null && chestPos != null) {
                EarthlingInventory.insertDropsIntoChest(chestLevel, chestPos, List.of(rem));
            } else if (settings.isDropIfNoChest()) {
                Block.popResource(level, earthling.blockPosition(), rem);
            }
        }
    }
}
