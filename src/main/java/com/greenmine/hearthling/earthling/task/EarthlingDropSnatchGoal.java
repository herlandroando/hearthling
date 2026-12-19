package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Snatches nearby loose ore/item drops (including elevated shelf or ceiling drops using Golem Lift)
 * and routes them to the Earthling's Linked Chest, or to the nearby owner's inventory if no chest is linked.
 */
public final class EarthlingDropSnatchGoal extends Goal {
    private static final double SCAN_RADIUS_XZ = 9.0;
    private static final double SNATCH_REACH_SQ = 3.0 * 3.0;

    private final EarthlingEntity earthling;
    private ItemEntity targetDrop;
    private int repathTicks = 0;
    private HarvestFilterMatcher cachedFilterMatcher = null;
    private List<String> cachedFilterRules = List.of();

    public EarthlingDropSnatchGoal(EarthlingEntity earthling) {
        this.earthling = earthling;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!EarthlingServerConfig.ENABLE_AUTO_DROP_SNATCH.get()) return false;
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (earthling.getLiftController().isControllingMovement()) return false;
        if ((earthling.tickCount + Math.max(0, earthling.getId())) % 5 != 0) return false;

        targetDrop = findNearestSnatchableDrop(sl, earthling, getOrCompileFilter(earthling));
        return targetDrop != null;
    }

    @Override
    public boolean canContinueToUse() {
        if (!EarthlingServerConfig.ENABLE_AUTO_DROP_SNATCH.get()) return false;
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (targetDrop == null || !targetDrop.isAlive() || targetDrop.getItem().isEmpty()) return false;
        return canRouteDrops(sl, earthling, targetDrop.getItem(), getOrCompileFilter(earthling));
    }

    @Override
    public void stop() {
        targetDrop = null;
        if (earthling.level() instanceof ServerLevel sl && earthling.getLiftMode().isGrapple()) {
            earthling.getLiftController().releaseGrapple(sl);
        }
    }

    @Override
    public void tick() {
        if (!(earthling.level() instanceof ServerLevel sl) || targetDrop == null) return;

        earthling.getLookControl().setLookAt(targetDrop, 20.0F, earthling.getMaxHeadXRot());
        double distSq = earthling.distanceToSqr(targetDrop);

        if (distSq <= SNATCH_REACH_SQ) {
            snatchItem(sl, earthling, targetDrop);
            targetDrop = findNearestSnatchableDrop(sl, earthling, getOrCompileFilter(earthling));
            if (targetDrop == null && earthling.getLiftMode().isGrapple()) {
                earthling.getLiftController().releaseGrapple(sl);
            }
            return;
        }

        if (earthling.getLiftController().isControllingMovement()) {
            return;
        }

        double dy = targetDrop.getY() - earthling.getY();
        if (dy >= 1.0) {
            if (earthling.getLiftController().tryLiftToward(sl, targetDrop.position(), false)) {
                return;
            }
        }

        if (--repathTicks <= 0) {
            repathTicks = 8;
            boolean moved = earthling.getNavigation().moveTo(targetDrop, 1.12);
            if (!moved || earthling.getNavigation().isStuck()) {
                earthling.getLiftController().tryLiftToward(sl, targetDrop.position(), false);
            }
        }
    }

    /**
     * Quick opportunistic sweep called after mining blocks so ceiling/loose drops are snatched immediately.
     */
    public static void tryImmediateSnatchNearby(ServerLevel level, EarthlingEntity earthling, double radius) {
        if (!EarthlingServerConfig.ENABLE_AUTO_DROP_SNATCH.get()) return;
        AABB box = earthling.getBoundingBox().inflate(radius, radius, radius);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, box,
                item -> item.isAlive() && !item.getItem().isEmpty() && !item.hasPickUpDelay());
        for (ItemEntity item : drops) {
            if (canRouteDrops(level, earthling, item.getItem())) {
                snatchItem(level, earthling, item);
            }
        }
    }

    private HarvestFilterMatcher getOrCompileFilter(EarthlingEntity e) {
        if (!e.getTaskSettings().isHarvestFilterEnabled()) {
            return null;
        }
        List<String> rules = e.getTaskSettings().getHarvestFilterRules();
        if (cachedFilterMatcher == null || !rules.equals(cachedFilterRules)) {
            cachedFilterRules = List.copyOf(rules);
            cachedFilterMatcher = HarvestFilterMatcher.compile(rules);
        }
        return cachedFilterMatcher;
    }

    private static ItemEntity findNearestSnatchableDrop(ServerLevel level, EarthlingEntity earthling, HarvestFilterMatcher filter) {
        AABB box = earthling.getBoundingBox().inflate(SCAN_RADIUS_XZ, 7.5, SCAN_RADIUS_XZ);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box,
                item -> item.isAlive()
                        && !item.getItem().isEmpty()
                        && !item.hasPickUpDelay()
                        && item.getY() >= earthling.getY() - 3.0
                        && item.getY() <= earthling.getY() + 8.5
                        && canRouteDrops(level, earthling, item.getItem(), filter));
        return items.stream()
                .min(Comparator.comparingDouble(earthling::distanceToSqr))
                .orElse(null);
    }

    private static boolean canRouteDrops(ServerLevel level, EarthlingEntity earthling, ItemStack stack) {
        HarvestFilterMatcher filter = earthling.getTaskSettings().isHarvestFilterEnabled()
                ? HarvestFilterMatcher.compile(earthling.getTaskSettings().getHarvestFilterRules())
                : null;
        return canRouteDrops(level, earthling, stack, filter);
    }

    private static boolean canRouteDrops(ServerLevel level, EarthlingEntity earthling, ItemStack stack, HarvestFilterMatcher filter) {
        if (filter != null && !filter.matchesDropItem(stack)) {
            return false;
        }
        BlockPos chestPos = earthling.getLinkedChestPos();
        ServerLevel chestLevel = chestPos != null ? earthling.resolveLinkedChestLevel(level.getServer()) : level;
        if (chestLevel == null) {
            chestLevel = level;
            chestPos = null;
        }
        BlockPos dest = EarthlingInventory.findAvailableDropChest(
                chestLevel,
                chestPos,
                earthling.resolveCurrentWorkArea(level),
                earthling.getExtraCandidateChests(chestLevel),
                List.of(stack)
        );
        if (dest != null) {
            return true;
        }
        ServerPlayer owner = getNearbyOwner(level, earthling);
        return owner != null && canOwnerAcceptAny(owner, stack);
    }

    private static boolean snatchItem(ServerLevel level, EarthlingEntity earthling, ItemEntity item) {
        ItemStack stack = item.getItem().copy();
        if (stack.isEmpty()) return false;

        boolean stored = false;
        boolean storedToChest = false;
        BlockPos chestPos = earthling.getLinkedChestPos();
        ServerLevel chestLevel = chestPos != null ? earthling.resolveLinkedChestLevel(level.getServer()) : level;
        if (chestLevel == null) {
            chestLevel = level;
            chestPos = null;
        }
        BlockPos dest = EarthlingInventory.findAvailableDropChest(
                chestLevel,
                chestPos,
                earthling.resolveCurrentWorkArea(level),
                earthling.getExtraCandidateChests(chestLevel),
                List.of(stack)
        );
        if (dest != null && EarthlingInventory.insertDropsIntoChest(chestLevel, dest, List.of(stack))) {
            item.discard();
            stored = true;
            storedToChest = true;
        }

        if (!stored) {
            ServerPlayer owner = getNearbyOwner(level, earthling);
            if (owner != null) {
                ItemStack remaining = stack.copy();
                if (owner.getInventory().add(remaining) && remaining.isEmpty()) {
                    item.discard();
                    stored = true;
                } else if (remaining.getCount() < stack.getCount()) {
                    item.setItem(remaining);
                    stored = true;
                }
            }
        }

        if (stored) {
            earthling.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.55F, 1.55F);
            if (!earthling.trySpeak(EarthlingVoiceController.VoiceCategory.DROP_SNATCH) && storedToChest) {
                earthling.trySpeak(
                        EarthlingVoiceController.VoiceCategory.BAG_GLOWING,
                        EarthlingVoiceController.ROUTINE_CHEST_ROUTE_COOLDOWN_TICKS
                );
            }
            level.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    item.getX(), item.getY() + 0.2, item.getZ(),
                    5, 0.15, 0.15, 0.15, 0.02
            );
        }
        return stored;
    }

    private static ServerPlayer getNearbyOwner(ServerLevel level, EarthlingEntity earthling) {
        if (earthling.getOwnerUuid() == null) return null;
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
        if (owner == null || owner.level() != level || owner.distanceToSqr(earthling) > 32.0 * 32.0) {
            return null;
        }
        return owner;
    }

    private static boolean canOwnerAcceptAny(ServerPlayer owner, ItemStack stack) {
        for (int i = 0; i < owner.getInventory().items.size(); i++) {
            ItemStack slot = owner.getInventory().items.get(i);
            if (slot.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(slot, stack) && slot.getCount() < slot.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }
}
