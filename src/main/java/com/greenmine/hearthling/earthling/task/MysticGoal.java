package com.greenmine.hearthling.earthling.task;

import com.greenmine.hearthling.config.EarthlingServerConfig;
import com.greenmine.hearthling.earthling.EarthlingActionAnim;
import com.greenmine.hearthling.earthling.sim.StationCopperBoostService;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.item.MysticStaffHelper;
import com.greenmine.hearthling.item.MysticStaffItem;
import com.greenmine.hearthling.settlement.BrightAuraService;
import com.greenmine.hearthling.settlement.MysticSpellFocus;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.SupportDutyMode;
import com.greenmine.hearthling.settlement.WorkArea;
import com.greenmine.hearthling.settlement.WorkAreaType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Pacifist Mystic support AI goal:
 * - Requires a {@link MysticStaffItem} in inventory (held visually in main hand).
 * - Refills Arcane Charge onto the Staff using Copper/Bronze (and opt-in Specialty Catalysts).
 * - Delivers AoE Blessing Pulses or Single-Target Focused Beams with distinct magic particle/sound FX.
 * - Kites safely away from nearby hostiles without attacking.
 */
public final class MysticGoal extends Goal {
    private static final double KITE_THREAT_RADIUS = 5.5D;
    private static final double CAST_REACH = 12.5D;
    private static final double SINGLE_CAST_REACH = 10.5D;

    private final EarthlingEntity earthling;
    private int scanCooldown = 0;
    private int reagentCheckCooldown = 0;
    private int castCooldown = 0;
    private int patrolWaitTicks = 0;
    private long lastMissingStaffBubbleTick = -200L;
    private long lastMissingCopperBubbleTick = -200L;
    private MysticSpellFocus lastCatalystEmpoweredFocus = null;

    public MysticGoal(EarthlingEntity earthling) {
        this.earthling = earthling;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (earthling.isScared()) return false;
        if (!isMysticDutyOrShrineActive(sl)) return false;

        SupportDutyMode mode = earthling.resolveSupportDutyMode(sl);
        if (mode == SupportDutyMode.FOLLOW_PLAYER) {
            if (findImmediateThreat(sl) != null) return true;
            int staffSlot = findStaffSlot(sl, false);
            if (staffSlot < 0) return true;
            if (needsRefillCheck(staffSlot) && reagentCheckCooldown <= 0) return true;
            return scanCooldown <= 0 && hasPendingCastAction(sl, mode);
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (!(earthling.level() instanceof ServerLevel sl)) return false;
        if (earthling.isScared()) return false;
        if (!isMysticDutyOrShrineActive(sl)) return false;

        SupportDutyMode mode = earthling.resolveSupportDutyMode(sl);
        if (mode == SupportDutyMode.FOLLOW_PLAYER) {
            if (findImmediateThreat(sl) != null) return true;
            int staffSlot = findStaffSlot(sl, false);
            if (staffSlot < 0) return false;
            return castCooldown > 0 && hasPendingCastAction(sl, mode);
        }
        return true;
    }

    @Override
    public void stop() {
        earthling.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (!(earthling.level() instanceof ServerLevel sl)) return;
        if (scanCooldown > 0) scanCooldown--;
        if (reagentCheckCooldown > 0) reagentCheckCooldown--;
        if (castCooldown > 0) castCooldown--;

        SupportDutyMode mode = earthling.resolveSupportDutyMode(sl);
        List<WorkArea> coveredAreas = resolveCoveredAreas(sl, mode);

        // 1. Pacifist safety kite if a hostile approaches closely
        LivingEntity threat = findImmediateThreat(sl);
        if (threat != null) {
            kiteAwayFromThreat(sl, threat, coveredAreas);
            return;
        }

        // 2. Require Mystic Staff in inventory (and equip visually in main hand)
        int staffSlot = findStaffSlot(sl, true);
        if (staffSlot < 0) {
            earthling.setArcaneCharge(0);
            earthling.setWorkState(EarthlingWorkState.PAUSED_NO_TOOL);
            long now = sl.getGameTime();
            if (now - lastMissingStaffBubbleTick >= 140L && !earthling.hasActiveSpeechBubble()) {
                lastMissingStaffBubbleTick = now;
                earthling.showSpeechBubble("Need Mystic Staff!", EarthlingEntity.SpeechStyle.NORMAL, 70);
            }
            patrolOrFollow(sl, mode, coveredAreas);
            return;
        }

        EarthlingInventory inv = earthling.getEarthlingInventory();
        if (inv.getActiveToolSlot() != staffSlot) {
            inv.setActiveToolSlot(staffSlot);
            earthling.syncHeldTool();
        }
        ItemStack staff = inv.getHandler().getStackInSlot(staffSlot);
        earthling.setArcaneCharge(MysticStaffHelper.getCharge(staff));

        // 3. Refill Staff Charge from inventory or linked/storage chests
        if (MysticStaffHelper.getCharge(staff) < MysticMagicLogic.REFILL_TRIGGER_THRESHOLD && reagentCheckCooldown <= 0) {
            reagentCheckCooldown = 40;
            boolean refilled = tryRefillStaff(sl, inv, staffSlot, staff, coveredAreas);
            if (refilled) {
                staff = inv.getHandler().getStackInSlot(staffSlot);
                earthling.setArcaneCharge(MysticStaffHelper.getCharge(staff));
            } else if (MysticStaffHelper.getTotalPool(staff) < MysticMagicLogic.SINGLE_CAST_COST) {
                long now = sl.getGameTime();
                if (now - lastMissingCopperBubbleTick >= 180L && !earthling.hasActiveSpeechBubble()) {
                    lastMissingCopperBubbleTick = now;
                    earthling.showSpeechBubble("Need Copper for Staff!", EarthlingEntity.SpeechStyle.NORMAL, 65);
                }
            }
        }

        // 4. Cast buffs & healing onto allies / Farm & Barn zones
        if (castCooldown <= 0 && scanCooldown <= 0) {
            scanCooldown = earthling.hasActiveStationCopperBoost() ? 7 : 10;
            if (tryExecuteMagicCast(sl, mode, coveredAreas, inv, staffSlot, staff)) {
                castCooldown = earthling.hasActiveStationCopperBoost() ? 18 : 25;
                earthling.setWorkState(EarthlingWorkState.WORKING);
                return;
            }
        }

        if (earthling.getWorkState() == EarthlingWorkState.PAUSED_NO_TOOL) {
            earthling.setWorkState(EarthlingWorkState.IDLE);
        }
        patrolOrFollow(sl, mode, coveredAreas);
    }

    private boolean isMysticDutyOrShrineActive(ServerLevel sl) {
        SupportDutyMode mode = earthling.resolveSupportDutyMode(sl);
        if (mode != SupportDutyMode.NONE) return true;
        WorkArea active = earthling.resolveCurrentWorkArea(sl);
        return active != null && active.getType() == WorkAreaType.SHRINE;
    }

    private List<WorkArea> resolveCoveredAreas(ServerLevel sl, SupportDutyMode mode) {
        if (mode == SupportDutyMode.COVER_AREAS) {
            return earthling.getAssignedWorkAreasAll(sl);
        }
        if (mode == SupportDutyMode.NONE) {
            return earthling.getAssignedWorkAreasOfType(sl, WorkAreaType.SHRINE);
        }
        return List.of();
    }

    private int findStaffSlot(ServerLevel sl, boolean allowChestPull) {
        EarthlingInventory inv = earthling.getEarthlingInventory();
        int local = inv.findSlot(s -> s.getItem() instanceof MysticStaffItem);
        if (local >= 0 || !allowChestPull) return local;
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(sl.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        return inv.ensureToolMatching(s -> s.getItem() instanceof MysticStaffItem, ToolSaverMode.OFF, chestLevel, chestPos);
    }

    private boolean needsRefillCheck(int staffSlot) {
        ItemStack staff = earthling.getEarthlingInventory().getHandler().getStackInSlot(staffSlot);
        return !staff.isEmpty() && MysticStaffHelper.getCharge(staff) < MysticMagicLogic.REFILL_TRIGGER_THRESHOLD;
    }

    private boolean resolveAllowCatalysts(List<WorkArea> coveredAreas) {
        if (earthling.getTaskSettings().isAllowMysticCatalysts()) return true;
        for (WorkArea area : coveredAreas) {
            if (area.getType() == WorkAreaType.SHRINE && area.isAllowSpecialtyCatalysts()) {
                return true;
            }
        }
        return false;
    }

    private MysticSpellFocus resolveConfiguredFocus(List<WorkArea> coveredAreas) {
        for (WorkArea area : coveredAreas) {
            if (area.getType() == WorkAreaType.SHRINE) {
                return area.getMysticSpellFocus();
            }
        }
        return earthling.getTaskSettings().getMysticSpellFocus();
    }

    private boolean tryRefillStaff(
            ServerLevel sl,
            EarthlingInventory inv,
            int staffSlot,
            ItemStack staff,
            List<WorkArea> coveredAreas
    ) {
        boolean allowCatalysts = resolveAllowCatalysts(coveredAreas);
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(sl.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();

        // Pass 1: Prefer Copper/Bronze ingots, raw copper, nuggets (or opt-in catalysts) before Copper Blocks
        ItemStack consumed = inv.extractOne(stack -> {
            MysticMagicLogic.ReagentKind kind = MysticMagicLogic.classifyReagent(stack);
            if (!MysticMagicLogic.isAllowedReagent(kind, allowCatalysts)) return false;
            if (kind == MysticMagicLogic.ReagentKind.COPPER_BLOCK) return false;
            return MysticStaffHelper.canAcceptAmountWithoutMajorWaste(staff, kind.getChargeValue());
        }, chestLevel, chestPos);

        // Pass 2: Fallback to Copper/Bronze blocks if reserve has ample room
        if (consumed.isEmpty()) {
            consumed = inv.extractOne(stack -> {
                MysticMagicLogic.ReagentKind kind = MysticMagicLogic.classifyReagent(stack);
                return kind == MysticMagicLogic.ReagentKind.COPPER_BLOCK
                        && MysticStaffHelper.canAcceptAmountWithoutMajorWaste(staff, kind.getChargeValue());
            }, chestLevel, chestPos);
        }

        if (consumed.isEmpty()) return false;

        MysticMagicLogic.ReagentKind kind = MysticMagicLogic.classifyReagent(consumed);
        int added = MysticStaffHelper.addCharge(staff, kind.getChargeValue());
        if (added <= 0) return false;

        inv.getHandler().setStackInSlot(staffSlot, staff);
        if (kind.isSpecialtyCatalyst() && kind.getEmpoweredFocus() != null) {
            lastCatalystEmpoweredFocus = kind.getEmpoweredFocus();
        }
        sl.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 0.7f, 1.25f);
        sl.sendParticles(ParticleTypes.WAX_ON, earthling.getX(), earthling.getY() + 1.0, earthling.getZ(),
                8, 0.35, 0.35, 0.35, 0.04);
        return true;
    }

    private boolean hasPendingCastAction(ServerLevel sl, SupportDutyMode mode) {
        int staffSlot = findStaffSlot(sl, false);
        if (staffSlot < 0) return false;
        ItemStack staff = earthling.getEarthlingInventory().getHandler().getStackInSlot(staffSlot);
        if (MysticStaffHelper.getTotalPool(staff) < MysticMagicLogic.SINGLE_CAST_COST) return false;

        List<WorkArea> coveredAreas = resolveCoveredAreas(sl, mode);
        List<LivingEntity> allies = collectEligibleAllies(sl, mode, coveredAreas);
        List<WorkArea> farmBarnZones = collectNearbyFarmBarnZones(sl, coveredAreas);
        if (allies.isEmpty() && farmBarnZones.isEmpty()) return false;

        MysticSpellFocus focus = resolveEffectiveFocus(sl, resolveConfiguredFocus(coveredAreas), allies, farmBarnZones);
        List<LivingEntity> needing = filterAlliesNeedingBuff(sl, allies, focus,
                EarthlingServerConfig.getMysticAoeDurationTicks());
        boolean zoneNeedsBloom = focus == MysticSpellFocus.HARVEST_FLOCK
                && farmBarnZones.stream().anyMatch(z -> !z.isMysticBloomActive(sl.getGameTime()));
        return !needing.isEmpty() || zoneNeedsBloom;
    }

    private boolean tryExecuteMagicCast(
            ServerLevel sl,
            SupportDutyMode mode,
            List<WorkArea> coveredAreas,
            EarthlingInventory inv,
            int staffSlot,
            ItemStack staff
    ) {
        List<LivingEntity> allies = collectEligibleAllies(sl, mode, coveredAreas);
        List<WorkArea> farmBarnZones = collectNearbyFarmBarnZones(sl, coveredAreas);
        if (allies.isEmpty() && farmBarnZones.isEmpty()) return false;

        MysticSpellFocus configured = resolveConfiguredFocus(coveredAreas);
        MysticSpellFocus focus = resolveEffectiveFocus(sl, configured, allies, farmBarnZones);

        int aoeBase = EarthlingServerConfig.getMysticAoeDurationTicks();
        int singleBase = EarthlingServerConfig.getMysticSingleDurationTicks();
        boolean empowered = lastCatalystEmpoweredFocus == focus;

        List<LivingEntity> needing = filterAlliesNeedingBuff(sl, allies, focus, aoeBase);
        boolean zoneNeedsBloom = focus == MysticSpellFocus.HARVEST_FLOCK
                && farmBarnZones.stream().anyMatch(z -> !z.isMysticBloomActive(sl.getGameTime()));

        if (needing.isEmpty() && !zoneNeedsBloom) {
            return false;
        }

        boolean singleTarget = MysticMagicLogic.shouldUseSingleTarget(
                mode == SupportDutyMode.ESCORT_EARTHLING, needing.size(), zoneNeedsBloom);
        WorkArea shrineArea = earthling.resolveCurrentWorkArea(sl);
        boolean copperBoosted = StationCopperBoostService.isStationBoostReady(sl, earthling, shrineArea);
        int baseCost = MysticMagicLogic.getCastCost(singleTarget);
        int cost = copperBoosted ? StationCopperBoostLogic.computeReducedMysticCost(baseCost) : baseCost;
        if (MysticStaffHelper.getTotalPool(staff) < cost) {
            // Try Single-Target fallback if AoE is slightly too expensive
            int singleCost = copperBoosted
                    ? StationCopperBoostLogic.computeReducedMysticCost(MysticMagicLogic.SINGLE_CAST_COST)
                    : MysticMagicLogic.SINGLE_CAST_COST;
            if (!singleTarget && needing.size() >= 1 && MysticStaffHelper.getTotalPool(staff) >= singleCost) {
                singleTarget = true;
                cost = singleCost;
            } else {
                return false;
            }
        }

        // Move closer if the primary target is out of cast reach
        LivingEntity primaryTarget = !needing.isEmpty() ? needing.get(0) : null;
        double maxReach = singleTarget ? SINGLE_CAST_REACH : CAST_REACH;
        if (primaryTarget != null && primaryTarget != earthling && earthling.distanceToSqr(primaryTarget) > maxReach * maxReach) {
            earthling.getNavigation().moveTo(primaryTarget, 1.15D);
            return false;
        }

        if (!MysticStaffHelper.consumeCharge(staff, cost)) {
            return false;
        }
        if (copperBoosted) {
            StationCopperBoostService.tryConsumeBoostCharge(sl, earthling, earthling.blockPosition());
        }
        if (empowered) {
            lastCatalystEmpoweredFocus = null;
        }
        inv.getHandler().setStackInSlot(staffSlot, staff);
        earthling.setArcaneCharge(MysticStaffHelper.getCharge(staff));

        int baseDurationTicks = MysticMagicLogic.computeEffectiveDuration(singleTarget, empowered, aoeBase, singleBase);
        int durationTicks = copperBoosted
                ? StationCopperBoostLogic.computeBoostedMysticDuration(baseDurationTicks)
                : baseDurationTicks;
        earthling.triggerActionAnim(EarthlingActionAnim.CAST, staff);

        if (singleTarget && primaryTarget != null) {
            earthling.getLookControl().setLookAt(primaryTarget, 30.0F, 30.0F);
            applyBuffToAlly(sl, primaryTarget, focus, durationTicks, empowered, true);
            spawnSingleTargetBeamFx(sl, primaryTarget, focus);
        } else {
            int radius = EarthlingServerConfig.getMysticAuraRadius();
            double rSq = (double) radius * radius;
            List<LivingEntity> affected = new ArrayList<>();
            for (LivingEntity ally : allies) {
                if (ally == earthling || earthling.distanceToSqr(ally) <= rSq) {
                    applyBuffToAlly(sl, ally, focus, durationTicks, empowered, false);
                    affected.add(ally);
                }
            }
            if (focus == MysticSpellFocus.HARVEST_FLOCK) {
                long until = sl.getGameTime() + durationTicks;
                for (WorkArea zone : farmBarnZones) {
                    zone.setMysticBloomUntilTick(until);
                    BlockPos c = zone.getCenter();
                    sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            c.getX() + 0.5, c.getY() + 1.0, c.getZ() + 0.5,
                            12, 1.8, 0.5, 1.8, 0.03);
                }
            }
            spawnAoePulseFx(sl, radius, affected, focus);
        }

        if (!earthling.hasActiveSpeechBubble() && sl.getRandom().nextFloat() < 0.35F) {
            earthling.showSpeechBubble(getCastBubbleText(focus), EarthlingEntity.SpeechStyle.NORMAL, 55);
        }
        return true;
    }

    private static String getCastBubbleText(MysticSpellFocus focus) {
        return switch (focus) {
            case VITALITY_HEAL -> "Healing light!";
            case HARVEST_FLOCK -> "Bloom & bounty!";
            case FORTUNE_HASTE -> "Luck & swiftness!";
            case VALOR_WARD -> "Valor & ward!";
            case AUTO -> "Arcane blessing!";
        };
    }

    private MysticSpellFocus resolveEffectiveFocus(
            ServerLevel sl,
            MysticSpellFocus configured,
            List<LivingEntity> allies,
            List<WorkArea> farmBarnZones
    ) {
        if (configured != null && configured != MysticSpellFocus.AUTO) {
            return configured;
        }
        boolean anyNeedsHealOrMood = false;
        boolean hasFarmOrBarn = !farmBarnZones.isEmpty();
        boolean hasWorkerOrPlayer = false;
        for (LivingEntity ally : allies) {
            if (ally.getHealth() < ally.getMaxHealth() * 0.65F) {
                anyNeedsHealOrMood = true;
                break;
            }
            if (ally instanceof EarthlingEntity e) {
                if (e.getMood() < 50.0F || e.isScared()) {
                    anyNeedsHealOrMood = true;
                    break;
                }
                WorkAreaType role = e.getActiveWorkRole();
                if (role == WorkAreaType.FARM || role == WorkAreaType.BARN || role == WorkAreaType.FORESTRY) {
                    hasFarmOrBarn = true;
                } else if (role != null) {
                    hasWorkerOrPlayer = true;
                }
            } else if (ally instanceof Player) {
                hasWorkerOrPlayer = true;
            }
        }
        AABB threatBox = earthling.getBoundingBox().inflate(18.0D, 8.0D, 18.0D);
        LivingEntity owner = earthling.getOwner();
        boolean hostilesNearby = !sl.getEntitiesOfClass(LivingEntity.class, threatBox,
                e -> HostileTargetHelper.isGuardTarget(earthling, owner, e)).isEmpty();
        return MysticMagicLogic.chooseAutoFocus(anyNeedsHealOrMood, hostilesNearby, hasFarmOrBarn, hasWorkerOrPlayer);
    }

    private List<LivingEntity> collectEligibleAllies(ServerLevel sl, SupportDutyMode mode, List<WorkArea> coveredAreas) {
        UUID ownerId = earthling.getOwnerUuid();
        double scanRadius = Math.max(16.0D, EarthlingServerConfig.getMysticAuraRadius() + 4.0D);
        AABB box = earthling.getBoundingBox().inflate(scanRadius, 8.0D, scanRadius);
        for (WorkArea area : coveredAreas) {
            AABB areaBox = new AABB(area.getMinPos()).minmax(new AABB(area.getMaxPos())).inflate(6.0D);
            box = box.minmax(areaBox);
        }

        List<LivingEntity> allies = new ArrayList<>();
        if (mode == SupportDutyMode.ESCORT_EARTHLING) {
            EarthlingEntity escort = earthling.resolveSupportEscortTargetEntity(sl);
            if (escort != null) {
                allies.add(escort);
            }
        }
        for (ServerPlayer player : sl.getPlayers(p -> p.isAlive() && !p.isSpectator())) {
            if (ownerId != null && (ownerId.equals(player.getUUID())
                    || (player.getTeam() != null && earthling.getTeam() != null && player.isAlliedTo(earthling)))) {
                if (box.contains(player.position()) || earthling.distanceToSqr(player) <= scanRadius * scanRadius) {
                    allies.add(player);
                }
            }
        }
        List<EarthlingEntity> nearbyEarthlings = sl.getEntitiesOfClass(EarthlingEntity.class, box,
                e -> e.isAlive() && ownerId != null && ownerId.equals(e.getOwnerUuid()));
        for (EarthlingEntity e : nearbyEarthlings) {
            if (!allies.contains(e)) {
                allies.add(e);
            }
        }
        return allies;
    }

    private List<WorkArea> collectNearbyFarmBarnZones(ServerLevel sl, List<WorkArea> coveredAreas) {
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        if (settlement == null) return List.of();
        String dimId = sl.dimension().location().toString();
        double maxDistSq = Math.pow(EarthlingServerConfig.getMysticAuraRadius() + 6.0D, 2.0D);

        List<WorkArea> result = new ArrayList<>();
        for (WorkArea area : coveredAreas) {
            if (area != null && dimId.equals(area.getDimension())
                    && (area.getType() == WorkAreaType.FARM || area.getType() == WorkAreaType.BARN)) {
                result.add(area);
            }
        }
        for (WorkArea area : settlement.getWorkAreas()) {
            if (area == null || !dimId.equals(area.getDimension())) continue;
            if (area.getType() != WorkAreaType.FARM && area.getType() != WorkAreaType.BARN) continue;
            if (!result.contains(area) && area.getCenter().distSqr(earthling.blockPosition()) <= maxDistSq) {
                result.add(area);
            }
        }
        return result;
    }

    private List<LivingEntity> filterAlliesNeedingBuff(
            ServerLevel sl,
            List<LivingEntity> allies,
            MysticSpellFocus focus,
            int fullDuration
    ) {
        List<LivingEntity> needing = new ArrayList<>();
        for (LivingEntity ally : allies) {
            if (ally instanceof EarthlingEntity e) {
                int rem = e.getMysticBuffRemaining(focus);
                boolean needsHeal = focus == MysticSpellFocus.VITALITY_HEAL
                        && (e.getHealth() < e.getMaxHealth() * 0.85F || e.getMood() < 75.0F || e.isScared());
                if (needsHeal || MysticMagicLogic.needsBuffRefresh(rem, fullDuration)) {
                    needing.add(e);
                }
            } else if (ally instanceof Player p) {
                int rem = getPlayerMatchingEffectTicks(p, focus);
                boolean needsHeal = focus == MysticSpellFocus.VITALITY_HEAL && p.getHealth() < p.getMaxHealth() * 0.85F;
                if (needsHeal || MysticMagicLogic.needsBuffRefresh(rem, fullDuration)) {
                    needing.add(p);
                }
            }
        }
        return needing;
    }

    private static int getPlayerMatchingEffectTicks(Player player, MysticSpellFocus focus) {
        MobEffectInstance inst = switch (focus) {
            case VITALITY_HEAL -> player.getEffect(MobEffects.REGENERATION);
            case HARVEST_FLOCK -> player.getEffect(MobEffects.LUCK);
            case FORTUNE_HASTE -> player.getEffect(MobEffects.DIG_SPEED);
            case VALOR_WARD -> player.getEffect(MobEffects.DAMAGE_BOOST);
            case AUTO -> null;
        };
        return inst != null ? inst.getDuration() : 0;
    }

    private void applyBuffToAlly(
            ServerLevel sl,
            LivingEntity target,
            MysticSpellFocus focus,
            int durationTicks,
            boolean empowered,
            boolean singleTarget
    ) {
        int amp = empowered ? 1 : 0;
        if (target instanceof EarthlingEntity e) {
            e.applyMysticBuff(focus, durationTicks);
            switch (focus) {
                case VITALITY_HEAL -> {
                    float heal = singleTarget ? 8.0F : 4.0F;
                    e.restoreMoodAndHeal(singleTarget ? 18.0F : 10.0F, heal, false, false);
                    e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, durationTicks, amp, true, true));
                }
                case HARVEST_FLOCK -> {
                    e.restoreMoodAndHeal(6.0F, 2.0F, false, false);
                    e.addEffect(new MobEffectInstance(MobEffects.LUCK, durationTicks, amp, true, true));
                }
                case FORTUNE_HASTE -> {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, durationTicks, amp, true, true));
                    e.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, durationTicks, amp, true, true));
                    e.addEffect(new MobEffectInstance(MobEffects.LUCK, durationTicks, amp, true, true));
                }
                case VALOR_WARD -> {
                    e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, durationTicks, amp, true, true));
                    e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, durationTicks, 0, true, true));
                }
                case AUTO -> {}
            }
        } else if (target instanceof Player p) {
            switch (focus) {
                case VITALITY_HEAL -> {
                    p.heal(singleTarget ? 8.0F : 4.0F);
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, durationTicks, empowered ? 1 : 0, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, durationTicks, 0, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 40, 0, true, false));
                }
                case HARVEST_FLOCK -> {
                    p.heal(2.0F);
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, durationTicks, 0, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.LUCK, durationTicks, amp, true, true));
                }
                case FORTUNE_HASTE -> {
                    p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, durationTicks, 1, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.LUCK, durationTicks, amp, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, durationTicks, 0, true, true));
                }
                case VALOR_WARD -> {
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, durationTicks, amp, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, durationTicks, 0, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, durationTicks, 0, true, true));
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, durationTicks, 0, true, true));
                }
                case AUTO -> {}
            }
        }
    }

    /**
     * AoE Blessing Pulse FX: expanding concentric rings of amethyst, end-rod, and copper-gold sparkles
     * plus target aura bursts and musical chime.
     */
    private void spawnAoePulseFx(ServerLevel sl, int radius, List<LivingEntity> affected, MysticSpellFocus focus) {
        double cx = earthling.getX();
        double cy = earthling.getY() + 0.45;
        double cz = earthling.getZ();

        sl.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0f, 1.15f);
        sl.playSound(null, earthling.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.NEUTRAL, 0.65f, 1.3f);

        // Expanding concentric ring wave
        double[] rings = {2.5D, 5.5D, Math.min(10.0D, radius * 0.72D), Math.max(4.0D, radius - 1.0D)};
        for (int rIdx = 0; rIdx < rings.length; rIdx++) {
            double r = rings[rIdx];
            int points = 14 + rIdx * 6;
            for (int i = 0; i < points; i++) {
                double angle = (Math.PI * 2.0D * i) / points;
                double px = cx + Math.cos(angle) * r;
                double pz = cz + Math.sin(angle) * r;
                double py = cy + 0.15D * rIdx;
                if (i % 2 == 0) {
                    sl.sendParticles(ParticleTypes.WITCH, px, py, pz, 1, 0.05, 0.05, 0.05, 0.01);
                } else {
                    sl.sendParticles(ParticleTypes.END_ROD, px, py, pz, 1, 0.03, 0.06, 0.03, 0.01);
                }
                if (i % 4 == 0) {
                    sl.sendParticles(ParticleTypes.WAX_ON, px, py + 0.2, pz, 1, 0.05, 0.05, 0.05, 0.02);
                }
            }
        }

        sl.sendParticles(ParticleTypes.ENCHANT, cx, cy + 1.0, cz, 24, 0.8, 0.6, 0.8, 0.45);
        for (LivingEntity target : affected) {
            spawnTargetBurstFx(sl, target, focus, false);
        }
    }

    /**
     * Single-Target Focused Beam FX: glowing beam trail from Staff to target plus concentrated halo burst.
     */
    private void spawnSingleTargetBeamFx(ServerLevel sl, LivingEntity target, MysticSpellFocus focus) {
        Vec3 start = new Vec3(earthling.getX(), earthling.getY() + 1.15, earthling.getZ());
        Vec3 end = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ());
        Vec3 delta = end.subtract(start);
        int steps = Math.max(8, Math.min(28, (int) Math.ceil(delta.length() * 2.2)));

        sl.playSound(null, earthling.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.NEUTRAL, 0.9f, 1.35f);
        sl.playSound(null, target.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.NEUTRAL, 0.6f, 1.45f);

        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            Vec3 p = start.add(delta.scale(t));
            sl.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.005);
            if (i % 2 == 0) {
                sl.sendParticles(ParticleTypes.ENCHANT, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.08);
            }
            if (i % 3 == 0) {
                sl.sendParticles(ParticleTypes.WAX_ON, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.01);
            }
        }

        spawnTargetBurstFx(sl, target, focus, true);
    }

    private static void spawnTargetBurstFx(ServerLevel sl, LivingEntity target, MysticSpellFocus focus, boolean singleTarget) {
        int count = singleTarget ? 12 : 6;
        double tx = target.getX();
        double ty = target.getY() + target.getBbHeight() + 0.15;
        double tz = target.getZ();
        switch (focus) {
            case VITALITY_HEAL -> {
                sl.sendParticles(ParticleTypes.HEART, tx, ty, tz, singleTarget ? 6 : 3, 0.35, 0.25, 0.35, 0.03);
                sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, tx, ty - 0.3, tz, count, 0.4, 0.3, 0.4, 0.04);
            }
            case HARVEST_FLOCK -> sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, tx, ty - 0.2, tz, count, 0.4, 0.3, 0.4, 0.04);
            case FORTUNE_HASTE -> sl.sendParticles(ParticleTypes.WAX_ON, tx, ty - 0.2, tz, count, 0.4, 0.35, 0.4, 0.05);
            case VALOR_WARD, AUTO -> sl.sendParticles(ParticleTypes.ENCHANTED_HIT, tx, ty - 0.2, tz, count, 0.35, 0.3, 0.35, 0.05);
        }
    }

    private LivingEntity findImmediateThreat(ServerLevel sl) {
        AABB box = earthling.getBoundingBox().inflate(KITE_THREAT_RADIUS, 3.0D, KITE_THREAT_RADIUS);
        LivingEntity owner = earthling.getOwner();
        List<LivingEntity> threats = sl.getEntitiesOfClass(LivingEntity.class, box,
                e -> HostileTargetHelper.isGuardTarget(earthling, owner, e));
        LivingEntity closest = null;
        double bestSq = Double.MAX_VALUE;
        for (LivingEntity m : threats) {
            double d = earthling.distanceToSqr(m);
            if (d < bestSq) {
                bestSq = d;
                closest = m;
            }
        }
        return closest;
    }

    private void kiteAwayFromThreat(ServerLevel sl, LivingEntity threat, List<WorkArea> coveredAreas) {
        Vec3 away = earthling.position().subtract(threat.position());
        if (away.lengthSqr() < 0.01D) {
            away = new Vec3(1.0D, 0.0D, 0.0D);
        }
        away = away.normalize().scale(7.0D);
        BlockPos dest = BlockPos.containing(earthling.getX() + away.x, earthling.getY(), earthling.getZ() + away.z);

        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        String dimId = sl.dimension().location().toString();
        if (settlement != null && !BrightAuraService.isInsideBrightAura(settlement, dimId, dest)) {
            if (!coveredAreas.isEmpty()) {
                dest = coveredAreas.get(0).getCenter();
            } else {
                BlockPos safe = BrightAuraService.findNearestSafePoint(settlement, dimId, earthling.blockPosition(), List.of());
                if (safe != null) dest = safe;
            }
        }
        earthling.getNavigation().moveTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, 1.30D);
    }

    private void patrolOrFollow(ServerLevel sl, SupportDutyMode mode, List<WorkArea> coveredAreas) {
        if (mode == SupportDutyMode.ESCORT_EARTHLING) {
            EarthlingEntity target = earthling.resolveSupportEscortTargetEntity(sl);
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
            return;
        }
        if (mode == SupportDutyMode.FOLLOW_PLAYER || coveredAreas.isEmpty()) {
            return;
        }
        if (patrolWaitTicks > 0) {
            patrolWaitTicks--;
            return;
        }
        WorkArea home = coveredAreas.get(0);
        for (WorkArea area : coveredAreas) {
            if (area.getType() == WorkAreaType.SHRINE) {
                home = area;
                break;
            }
        }
        BlockPos dest = home.getCenter().offset(
                earthling.getRandom().nextInt(5) - 2,
                0,
                earthling.getRandom().nextInt(5) - 2
        );
        PlayerSettlement settlement = earthling.resolveOwnerSettlement(sl);
        if (settlement == null || BrightAuraService.isInsideBrightAura(settlement, home.getDimension(), dest)) {
            earthling.getNavigation().moveTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, 0.95D);
        }
        patrolWaitTicks = 80;
    }
}
