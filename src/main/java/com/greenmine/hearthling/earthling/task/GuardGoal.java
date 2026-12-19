package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.block.BrightTorchBlock;
import com.greenmine.hearthling.block.entity.BrightTorchBlockEntity;
import com.greenmine.hearthling.earthling.sim.StationCopperBoostService;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.entity.EarthlingVoiceController;
import com.greenmine.hearthling.item.BrightTorchItemHelper;
import com.greenmine.hearthling.item.RuneStoneItem;
import com.greenmine.hearthling.network.S2CEarthlingAlertPacket;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.BrightTorchRecord;
import com.greenmine.hearthling.settlement.GuardDutyMode;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.EnumSet;
import java.util.List;

/**
 * Guard Earthling AI (Hybrid Guard Mode):
 * - Supports legacy GUARD Work Areas, Guard Duty on ANY assigned Work Area,
 *   Escort Earthling, and Follow Player modes.
 * - Triggers Red Glow + Speech-Balloon Popup + Horn/HUD notification + rallies nearby Guards.
 * - Fights with Bow+Arrows (ranged) or Sword/Axe (melee) or fallback Earth Slam.
 * - Patrols guarded areas / escorted targets and refuels/relights Bright Torches using Coal or Charcoal.
 */
public final class GuardGoal extends Goal {
    private final EarthlingEntity earthling;
    private LivingEntity currentTarget;
    private int attackCooldown = 0;
    private int patrolWaitTicks = 0;
    private int repairCooldown = 0;
    private long torchFuelCheckNextTick = Long.MIN_VALUE;
    private boolean cachedHasTorchFuel = false;
    private long lastSignalTick = -1000L;
    private int lostSightTicks = 0;

    public GuardGoal(EarthlingEntity earthling) {
        this.earthling = earthling;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (earthling.isScared()) return false;

        ServerPlayer owner = resolveOwnerPlayer(sl);
        LivingEntity urgent = earthling.consumeUrgentGuardTarget();
        if (HostileTargetHelper.isValidUrgentTarget(earthling, owner, urgent)) {
            this.currentTarget = urgent;
            return true;
        }

        GuardDutyMode mode = earthling.resolveGuardDutyMode(sl);
        List<WorkArea> guardedAreas = resolveGuardedAreas(sl, mode);

        if (mode == GuardDutyMode.NONE && guardedAreas.isEmpty()) {
            return false;
        }

        this.currentTarget = findBestHostile(sl, owner, mode, guardedAreas);
        if (this.currentTarget != null) {
            return true;
        }

        if (mode == GuardDutyMode.ESCORT_EARTHLING) {
            return earthling.resolveEscortTargetEntity(sl) != null
                    || hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }
        if (mode == GuardDutyMode.FOLLOW_PLAYER) {
            return hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }
        if (mode == GuardDutyMode.GUARD_AREAS) {
            return !guardedAreas.isEmpty() || hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }

        WorkArea active = earthling.resolveCurrentWorkArea(sl);
        return active != null && active.getType() == WorkAreaType.GUARD;
    }

    @Override
    public boolean canContinueToUse() {
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (earthling.isScared()) return false;
        ServerPlayer owner = resolveOwnerPlayer(sl);
        if (currentTarget != null
                && HostileTargetHelper.isValidUrgentTarget(earthling, owner, currentTarget)
                && currentTarget.distanceToSqr(earthling) < 36.0 * 36.0) {
            return true;
        }
        GuardDutyMode mode = earthling.resolveGuardDutyMode(sl);
        List<WorkArea> guardedAreas = resolveGuardedAreas(sl, mode);
        if (mode == GuardDutyMode.ESCORT_EARTHLING) {
            return earthling.resolveEscortTargetEntity(sl) != null || hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }
        if (mode == GuardDutyMode.FOLLOW_PLAYER) {
            return hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }
        if (mode == GuardDutyMode.GUARD_AREAS) {
            return !guardedAreas.isEmpty() || hasNearbyTorchNeedingFuel(sl, mode, guardedAreas);
        }
        WorkArea active = earthling.resolveCurrentWorkArea(sl);
        return active != null && active.getType() == WorkAreaType.GUARD;
    }

    @Override
    public void stop() {
        currentTarget = null;
        lostSightTicks = 0;
        earthling.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(earthling.level() instanceof ServerLevel sl)) return;
        if (attackCooldown > 0) attackCooldown--;
        if (repairCooldown > 0) repairCooldown--;

        ServerPlayer owner = resolveOwnerPlayer(sl);
        GuardDutyMode mode = earthling.resolveGuardDutyMode(sl);
        List<WorkArea> guardedAreas = resolveGuardedAreas(sl, mode);

        LivingEntity urgent = earthling.consumeUrgentGuardTarget();
        if (HostileTargetHelper.isValidUrgentTarget(earthling, owner, urgent)) {
            boolean shouldAdoptUrgent = currentTarget == null
                    || !HostileTargetHelper.isValidUrgentTarget(earthling, owner, currentTarget)
                    || (HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, urgent)
                        && !HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, currentTarget));
            if (shouldAdoptUrgent) {
                currentTarget = urgent;
                lostSightTicks = 0;
            }
        }

        if (currentTarget != null) {
            boolean canSee = earthling.hasLineOfSight(currentTarget);
            lostSightTicks = canSee ? 0 : lostSightTicks + 1;
            boolean urgentThreat = HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, currentTarget);
            if (!GuardCombatLogic.shouldRetainTarget(canSee, urgentThreat, lostSightTicks)) {
                currentTarget = null;
                lostSightTicks = 0;
            }
        }

        if (currentTarget == null
                || !HostileTargetHelper.isValidUrgentTarget(earthling, owner, currentTarget)
                || currentTarget.distanceToSqr(earthling) > 36.0 * 36.0) {
            currentTarget = findBestHostile(sl, owner, mode, guardedAreas);
            lostSightTicks = 0;
        }

        if (currentTarget != null && currentTarget.isAlive()) {
            engageTarget(sl, owner, currentTarget);
            return;
        }

        if (tryRepairDamagedTorch(sl, mode, guardedAreas)) {
            return;
        }

        if (mode == GuardDutyMode.ESCORT_EARTHLING) {
            tickEscortFollow(sl);
        } else if (mode != GuardDutyMode.FOLLOW_PLAYER) {
            patrolGuardArea(sl, guardedAreas);
        }
    }

    private List<WorkArea> resolveGuardedAreas(ServerLevel sl, GuardDutyMode mode) {
        if (mode == GuardDutyMode.GUARD_AREAS) {
            return earthling.getAssignedWorkAreasAll(sl);
        }
        if (mode == GuardDutyMode.NONE) {
            return earthling.getAssignedWorkAreasOfType(sl, WorkAreaType.GUARD);
        }
        return List.of();
    }

    private void tickEscortFollow(ServerLevel sl) {
        EarthlingEntity target = earthling.resolveEscortTargetEntity(sl);
        if (target == null) return;
        double distSq = earthling.distanceToSqr(target);
        if (distSq > 400.0) {
            earthling.getNavigation().moveTo(target, 1.28D);
        } else if (distSq > 16.0) {
            if (earthling.getNavigation().isDone() || patrolWaitTicks <= 0) {
                earthling.getNavigation().moveTo(target, 1.12D);
                patrolWaitTicks = 15;
            } else {
                patrolWaitTicks--;
            }
        }
    }

    private void engageTarget(ServerLevel sl, ServerPlayer owner, LivingEntity target) {
        earthling.setGuardAlertTicks(60);
        earthling.getLookControl().setLookAt(target, 30.0F, 30.0F);

        long gameTime = sl.getGameTime();
        boolean canAlert = GuardCombatLogic.canDetectTarget(
                earthling.hasLineOfSight(target),
                HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, target),
                earthling.distanceToSqr(target)
        );
        if (canAlert && GuardCombatLogic.shouldTriggerAlertSignal(gameTime, lastSignalTick, GuardCombatLogic.ALERT_SIGNAL_COOLDOWN_TICKS)) {
            lastSignalTick = gameTime;
            triggerEnemySignal(sl, target);
            earthling.trySpeak(EarthlingVoiceController.VoiceCategory.COMBAT_ENGAGE);
        }

        if (target instanceof Mob mob && mob.getTarget() != earthling) {
            mob.setTarget(earthling);
        }

        double distSq = earthling.distanceToSqr(target);
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ToolSaverMode saverMode = earthling.getTaskSettings().getToolSaverMode();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(sl.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        int bowSlot = inv.ensureToolMatching(s -> s.getItem() instanceof BowItem, saverMode, chestLevel, chestPos);
        int arrowSlot = inv.ensureArrowsAvailable(chestLevel, chestPos);
        boolean hasBowAndArrows = bowSlot >= 0 && arrowSlot >= 0;

        int meleeSlot = findBestMeleeWeaponSlot(inv, saverMode);
        if (meleeSlot < 0 && chestLevel != null && chestPos != null) {
            meleeSlot = inv.ensureToolMatching(s -> estimateMeleeDamage(s) > GuardCombatLogic.UNARMED_SLAM_DAMAGE,
                    saverMode, chestLevel, chestPos);
        }
        float meleeDmg = meleeSlot >= 0 ? estimateMeleeDamage(inv.getHandler().getStackInSlot(meleeSlot)) : GuardCombatLogic.UNARMED_SLAM_DAMAGE;
        if (earthling.hasMysticValorWardBuff()) {
            meleeDmg += 3.0F;
        }

        GuardCombatLogic.WeaponChoice choice = GuardCombatLogic.selectBestWeapon(hasBowAndArrows, meleeDmg, distSq);

        if (choice == GuardCombatLogic.WeaponChoice.RANGED_BOW && earthling.hasLineOfSight(target)) {
            inv.setActiveToolSlot(bowSlot);
            earthling.syncHeldTool();
            earthling.getNavigation().stop();
            if (attackCooldown <= 0) {
                boolean copperBoosted = StationCopperBoostService.tryConsumeBoostCharge(sl, earthling, target.blockPosition());
                fireArrow(sl, target, inv, bowSlot, arrowSlot, saverMode, copperBoosted);
                int baseCd = earthling.hasMysticFortuneHasteBuff() ? 22 : 28;
                attackCooldown = copperBoosted ? StationCopperBoostLogic.computeBoostedGuardCooldown(baseCd) : baseCd;
            }
            return;
        }

        if (meleeSlot >= 0) {
            inv.setActiveToolSlot(meleeSlot);
            earthling.syncHeldTool();
        }
        earthling.getNavigation().moveTo(target, 1.25D);
        if (distSq <= GuardCombatLogic.MELEE_REACH_SQ && attackCooldown <= 0) {
            boolean copperBoosted = StationCopperBoostService.tryConsumeBoostCharge(sl, earthling, target.blockPosition());
            float effectiveMeleeDmg = copperBoosted
                    ? meleeDmg + StationCopperBoostLogic.GUARD_BONUS_MELEE_DAMAGE
                    : meleeDmg;
            earthling.swing(InteractionHand.MAIN_HAND);
            boolean hurt = target.hurt(earthling.damageSources().mobAttack(earthling), effectiveMeleeDmg);
            if (hurt) {
                sl.sendParticles(
                        earthling.getMainHandItem().getItem() instanceof net.minecraft.world.item.SwordItem
                                ? ParticleTypes.SWEEP_ATTACK
                                : ParticleTypes.CRIT,
                        target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                        earthling.getMainHandItem().getItem() instanceof net.minecraft.world.item.SwordItem ? 1 : 4,
                        0.18D, 0.18D, 0.18D, 0.04D);
            }
            if (copperBoosted) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                        6, 0.25D, 0.25D, 0.25D, 0.05D);
            }
            if (!target.isAlive() && (earthling.hasMysticFortuneHasteBuff() || earthling.hasMysticValorWardBuff())) {
                dropGuardBonusLoot(sl, target);
            }
            if (meleeSlot >= 0) {
                inv.damageToolInSlot(meleeSlot, 1, earthling, saverMode);
                earthling.syncHeldTool();
            }
            int baseCd = earthling.hasMysticFortuneHasteBuff() ? 14 : 18;
            attackCooldown = copperBoosted ? StationCopperBoostLogic.computeBoostedGuardCooldown(baseCd) : baseCd;
        }
    }

    private void fireArrow(ServerLevel sl, LivingEntity target, EarthlingInventory inv, int bowSlot, int arrowSlot,
                           ToolSaverMode saverMode, boolean copperBoosted) {
        ItemStack bow = inv.getHandler().getStackInSlot(bowSlot);
        ItemStack arrowStack = inv.getHandler().getStackInSlot(arrowSlot);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(earthling, arrowStack, 1.0F, bow);
        if (earthling.hasMysticValorWardBuff()) {
            arrow.setBaseDamage(arrow.getBaseDamage() + 2.5D);
        }
        if (copperBoosted) {
            arrow.setBaseDamage(arrow.getBaseDamage() + StationCopperBoostLogic.GUARD_BONUS_ARROW_DAMAGE);
        }
        double dx = target.getX() - earthling.getX();
        double dy = target.getY(0.3333333333333333D) - arrow.getY();
        double dz = target.getZ() - earthling.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + horiz * 0.2D, dz, 1.6F, 4.0F);
        earthling.swing(InteractionHand.MAIN_HAND);
        sl.sendParticles(copperBoosted ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CRIT,
                earthling.getX(), earthling.getY() + 0.95D, earthling.getZ(),
                copperBoosted ? 5 : 3, 0.16D, 0.12D, 0.16D, 0.04D);
        sl.playSound(null, earthling.blockPosition(), SoundEvents.SKELETON_SHOOT, SoundSource.NEUTRAL, 0.8f, 1.1f);
        sl.addFreshEntity(arrow);
        arrowStack.shrink(1);
        inv.getHandler().setStackInSlot(arrowSlot, arrowStack.isEmpty() ? ItemStack.EMPTY : arrowStack);
        inv.damageToolInSlot(bowSlot, 1, earthling, saverMode);
        earthling.syncHeldTool();
    }

    private void triggerEnemySignal(ServerLevel sl, LivingEntity target) {
        String enemyName = target.getName().getString();
        String guardName = earthling.hasCustomName() ? earthling.getCustomName().getString() : "Guard";
        earthling.setGuardAlertTicks(120);
        earthling.showSpeechBubble("Enemy spotted! " + enemyName + "!", EarthlingEntity.SpeechStyle.ALERT_RED, 90);
        sl.playSound(null, earthling.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 0.85f, 1.35f);

        if (earthling.getOwnerUuid() != null) {
            ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            if (owner != null) {
                BlockPos pos = target.blockPosition();
                PacketDistributor.sendToPlayer(
                        owner,
                        new S2CEarthlingAlertPacket(
                                Component.translatable("alert.hearthling.guard_enemy_spotted",
                                        guardName, enemyName, pos.getX(), pos.getY(), pos.getZ()),
                                true
                        )
                );
            }

            AABB rallyBox = earthling.getBoundingBox().inflate(32.0D, 12.0D, 32.0D);
            List<EarthlingEntity> allies = sl.getEntitiesOfClass(EarthlingEntity.class, rallyBox,
                    e -> e != earthling && e.isAlive() && earthling.getOwnerUuid().equals(e.getOwnerUuid()));
            for (EarthlingEntity ally : allies) {
                ally.notifyGuardRally(target);
            }
        }
    }

    private void patrolGuardArea(ServerLevel sl, List<WorkArea> guardAreas) {
        if (guardAreas.isEmpty()) return;
        if (patrolWaitTicks > 0) {
            patrolWaitTicks--;
            return;
        }
        WorkArea area = guardAreas.get(0);
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        BlockPos dest = area.getCenter();

        if (settlement != null) {
            for (BrightTorchRecord torch : settlement.getBrightTorches()) {
                if (!torch.isDestroyed() && area.getDimension().equals(torch.getDimension())
                        && torch.getPos().distSqr(area.getCenter()) <= 32 * 32) {
                    dest = torch.getPos().offset(
                            earthling.getRandom().nextInt(7) - 3,
                            0,
                            earthling.getRandom().nextInt(7) - 3
                    );
                    break;
                }
            }
        }

        if (settlement == null || BrightAuraService.isInsideBrightAura(settlement, area.getDimension(), dest)) {
            earthling.getNavigation().moveTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, 0.95D);
        }
        patrolWaitTicks = 80;
    }

    private ServerPlayer resolveOwnerPlayer(ServerLevel sl) {
        return earthling.getOwnerUuid() != null
                ? sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid())
                : null;
    }

    private LivingEntity findBestHostile(ServerLevel sl, ServerPlayer owner, GuardDutyMode mode, List<WorkArea> guardAreas) {
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        LivingEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        if (mode == GuardDutyMode.ESCORT_EARTHLING) {
            EarthlingEntity escort = earthling.resolveEscortTargetEntity(sl);
            BlockPos anchor = escort != null ? escort.blockPosition() : earthling.blockPosition();
            AABB box = new AABB(anchor).inflate(16.0D, 8.0D, 16.0D);
            best = pickBestFromBox(sl, settlement, owner, box, escort);
            if (best != null) return best;
        } else if (mode == GuardDutyMode.FOLLOW_PLAYER) {
            BlockPos anchor = (owner != null && owner.level() == sl) ? owner.blockPosition() : earthling.blockPosition();
            AABB box = new AABB(anchor).inflate(16.0D, 8.0D, 16.0D);
            best = pickBestFromBox(sl, settlement, owner, box, owner);
            if (best != null) return best;
        }

        for (WorkArea area : guardAreas) {
            AABB box = new AABB(
                    area.getMinPos().getX() - 8, area.getMinPos().getY() - 6, area.getMinPos().getZ() - 8,
                    area.getMaxPos().getX() + 9, area.getMaxPos().getY() + 8, area.getMaxPos().getZ() + 9
            );
            LivingEntity candidate = pickBestFromBox(sl, settlement, owner, box, null);
            if (candidate != null) {
                double score = scoreCandidate(settlement, owner, candidate, null);
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private LivingEntity pickBestFromBox(
            ServerLevel sl,
            PlayerSettlement settlement,
            ServerPlayer owner,
            AABB box,
            LivingEntity protectedTarget
    ) {
        LivingEntity best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<LivingEntity> hostiles = sl.getEntitiesOfClass(
                LivingEntity.class,
                box,
                e -> HostileTargetHelper.isGuardTarget(earthling, owner, e)
                        && GuardCombatLogic.canDetectTarget(
                                earthling.hasLineOfSight(e),
                                HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, e),
                                earthling.distanceToSqr(e)
                        )
        );
        for (LivingEntity candidate : hostiles) {
            double score = scoreCandidate(settlement, owner, candidate, protectedTarget);
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private double scoreCandidate(
            PlayerSettlement settlement,
            ServerPlayer owner,
            LivingEntity candidate,
            LivingEntity protectedTarget
    ) {
        boolean nearTorch = false;
        if (settlement != null) {
            for (BrightTorchRecord t : settlement.getBrightTorches()) {
                if (!t.isDestroyed() && t.getPos().distSqr(candidate.blockPosition()) <= 36.0) {
                    nearTorch = true;
                    break;
                }
            }
        }
        boolean attackingAlly = HostileTargetHelper.isActivelyThreateningAllies(earthling, owner, candidate);
        double score = GuardCombatLogic.scoreTargetPriority(nearTorch, attackingAlly, earthling.distanceToSqr(candidate));
        if (protectedTarget != null && HostileTargetHelper.isActivelyTargetingEntity(candidate, protectedTarget)) {
            score += 150.0D;
        }
        return score;
    }

    private boolean hasNearbyTorchNeedingFuel(ServerLevel sl, GuardDutyMode mode, List<WorkArea> guardAreas) {
        if (findTorchNeedingFuel(sl, mode, guardAreas) == null) return false;
        return hasTorchRepairMaterialCached(sl);
    }

    private boolean hasTorchRepairMaterialCached(ServerLevel sl) {
        long now = sl.getGameTime();
        if (now < torchFuelCheckNextTick) {
            return cachedHasTorchFuel;
        }
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(sl.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        boolean has = inv.hasMatching(GuardGoal::isTorchRepairMaterial, chestLevel, chestPos);
        cachedHasTorchFuel = has;
        torchFuelCheckNextTick = now + (has ? 10L : 20L);
        return has;
    }

    private BrightTorchRecord findTorchNeedingFuel(ServerLevel sl, GuardDutyMode mode, List<WorkArea> guardAreas) {
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        if (settlement == null) return null;
        String dim = sl.dimension().location().toString();

        BlockPos anchor = earthling.blockPosition();
        if (mode == GuardDutyMode.ESCORT_EARTHLING) {
            EarthlingEntity escort = earthling.resolveEscortTargetEntity(sl);
            if (escort != null) anchor = escort.blockPosition();
        } else if (mode == GuardDutyMode.FOLLOW_PLAYER && earthling.getOwnerUuid() != null) {
            ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
            if (owner != null && owner.level() == sl) anchor = owner.blockPosition();
        }

        BrightTorchRecord damaged = null;
        double bestDistSq = Double.MAX_VALUE;
        for (BrightTorchRecord torch : settlement.getBrightTorches()) {
            // Refuel torches below 75% HP (including extinguished 0-HP torches)
            if (torch.getHp() >= torch.getMaxHp() * 0.75f) continue;
            if (!dim.equals(torch.getDimension())) continue;

            boolean inScope = torch.getPos().distSqr(anchor) <= 24.0 * 24.0
                    || torch.getPos().distSqr(earthling.blockPosition()) <= 28.0 * 28.0;
            if (!inScope && !guardAreas.isEmpty()) {
                for (WorkArea ga : guardAreas) {
                    if (torch.getPos().distSqr(ga.getCenter()) <= 36.0 * 36.0) {
                        inScope = true;
                        break;
                    }
                }
            }
            if (!inScope) continue;

            double d = earthling.distanceToSqr(torch.getPos().getX() + 0.5, torch.getPos().getY() + 0.5, torch.getPos().getZ() + 0.5);
            // Prioritize extinguished torches slightly so outposts come back online quickly
            double priorityScore = torch.isDestroyed() ? d * 0.25 : d;
            if (priorityScore < bestDistSq) {
                bestDistSq = priorityScore;
                damaged = torch;
            }
        }
        return damaged;
    }

    private boolean tryRepairDamagedTorch(ServerLevel sl, GuardDutyMode mode, List<WorkArea> guardAreas) {
        if (repairCooldown > 0) return false;
        BrightTorchRecord damaged = findTorchNeedingFuel(sl, mode, guardAreas);
        if (damaged == null) return false;

        if (!hasTorchRepairMaterialCached(sl)) {
            return false;
        }
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(sl.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        BlockPos tp = damaged.getPos();
        double distSq = earthling.distanceToSqr(tp.getX() + 0.5, tp.getY() + 0.5, tp.getZ() + 0.5);
        earthling.getLookControl().setLookAt(tp.getX() + 0.5, tp.getY() + 0.5, tp.getZ() + 0.5);
        if (distSq > 3.2 * 3.2) {
            earthling.getNavigation().moveTo(tp.getX() + 0.5, tp.getY(), tp.getZ() + 0.5, 1.15D);
            return true;
        }

        ItemStack consumed = inv.extractOne(GuardGoal::isTorchRepairMaterial, chestLevel, chestPos);
        torchFuelCheckNextTick = Long.MIN_VALUE;
        if (!consumed.isEmpty()) {
            boolean wasExtinguished = damaged.isDestroyed();
            damaged.heal(20.0f);
            BlockState st = sl.getBlockState(tp);
            if (st.getBlock() instanceof BrightTorchBlock && !st.getValue(BrightTorchBlock.LIT)) {
                sl.setBlock(tp, st.setValue(BrightTorchBlock.LIT, true), Block.UPDATE_ALL);
            }
            if (sl.getBlockEntity(tp) instanceof BrightTorchBlockEntity be) {
                be.setLastKnownFuel(Math.round(damaged.getHp()));
            }
            SettlementSavedData.get(sl.getServer()).setDirty();
            if (earthling.getOwnerUuid() != null) {
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(earthling.getOwnerUuid());
                if (owner != null) {
                    RuneStoneItem.syncSettlementSnapshot(owner);
                }
            }
            earthling.swing(InteractionHand.MAIN_HAND);
            sl.sendParticles(ParticleTypes.FLAME, tp.getX() + 0.5, tp.getY() + 0.9, tp.getZ() + 0.5,
                    10, 0.25, 0.25, 0.25, 0.02);
            sl.playSound(null, tp, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.55f, 1.3f);
            earthling.showSpeechBubble(wasExtinguished ? "Relit Bright Torch!" : "Refueled Bright Torch!",
                    EarthlingEntity.SpeechStyle.NORMAL, 60);
            repairCooldown = 40;
            return true;
        }
        return false;
    }

    public static boolean isTorchRepairMaterial(ItemStack stack) {
        return BrightTorchItemHelper.isCoalFuel(stack);
    }

    private static int findBestMeleeWeaponSlot(EarthlingInventory inv, ToolSaverMode saverMode) {
        int bestSlot = -1;
        float bestDmg = GuardCombatLogic.UNARMED_SLAM_DAMAGE;
        for (int i = 0; i < EarthlingInventory.SLOT_COUNT; i++) {
            ItemStack s = inv.getHandler().getStackInSlot(i);
            if (s.isEmpty() || ToolSaverMode.isProtected(s, saverMode)) continue;
            float dmg = estimateMeleeDamage(s);
            if (dmg > bestDmg) {
                bestDmg = dmg;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private static float estimateMeleeDamage(ItemStack stack) {
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double bonus = 0.0;
        for (ItemAttributeModifiers.Entry entry : modifiers.modifiers()) {
            if (entry.attribute().is(Attributes.ATTACK_DAMAGE) && entry.slot().test(EquipmentSlot.MAINHAND)) {
                if (entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                    bonus += entry.modifier().amount();
                }
            }
        }
        if (bonus > 0.0) {
            return (float) (1.0 + bonus);
        }
        if (stack.is(Items.TRIDENT)) {
            return 9.0F;
        }
        return GuardCombatLogic.UNARMED_SLAM_DAMAGE;
    }

    private void dropGuardBonusLoot(ServerLevel sl, LivingEntity target) {
        if (target == null) return;
        int bonusRoll = MysticMagicLogic.rollBonusDropCount(0.55D, 1, sl.random.nextDouble());
        if (bonusRoll <= 0) return;
        var table = sl.getServer().reloadableRegistries().getLootTable(target.getLootTable());
        net.minecraft.world.level.storage.loot.LootParams params = new net.minecraft.world.level.storage.loot.LootParams.Builder(sl)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.THIS_ENTITY, target)
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, target.position())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.DAMAGE_SOURCE, earthling.damageSources().mobAttack(earthling))
                .withOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ATTACKING_ENTITY, earthling)
                .withLuck(1.0F)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.ENTITY);
        for (ItemStack drop : table.getRandomItems(params)) {
            if (!drop.isEmpty()) {
                net.minecraft.world.entity.item.ItemEntity ie = new net.minecraft.world.entity.item.ItemEntity(
                        sl, target.getX(), target.getY() + 0.3, target.getZ(), drop.copy());
                sl.addFreshEntity(ie);
            }
        }
    }
}
