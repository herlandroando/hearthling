package com.greenmine.hearthling.earthling.sim;

import com.greenmine.hearthling.earthling.task.MysticMagicLogic;
import com.greenmine.hearthling.earthling.task.TaskSettings;
import com.greenmine.hearthling.earthling.task.ToolSaverMode;
import com.greenmine.hearthling.entity.EarthlingAllianceHelper;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.settlement.BarnLivestockRules;
import com.greenmine.hearthling.settlement.StationCopperBoostLogic;
import com.greenmine.hearthling.settlement.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Handles autonomous livestock ranching: universal isFood breeding, baby growth feeding,
 * sheep shearing, cow milking, and optional adult-only excess culling (protecting pets & named mobs).
 */
public final class LivestockController {
    public enum LivestockActionType {
        SHEAR,
        SHEAR_MODDED,
        MILK,
        MILK_GOAT,
        STEW_MOOSHROOM,
        BRUSH_ARMADILLO,
        COLLECT_MOB_DROPS,
        BREED,
        FEED_BABY,
        HEAL_ANIMAL,
        CULL_EXCESS;

        public boolean isHarvestAction() {
            return switch (this) {
                case SHEAR, SHEAR_MODDED, MILK, MILK_GOAT, STEW_MOOSHROOM,
                     BRUSH_ARMADILLO, COLLECT_MOB_DROPS, CULL_EXCESS -> true;
                case BREED, FEED_BABY, HEAL_ANIMAL -> false;
            };
        }
    }

    public record LivestockTarget(
            Animal animal,
            LivestockActionType actionType,
            double distSq,
            BlockPos dropPos,
            UUID dropEntityId
    ) {
        public LivestockTarget(Animal animal, LivestockActionType actionType, double distSq) {
            this(animal, actionType, distSq, null, null);
        }

        public boolean isTargetValid(ServerLevel level) {
            if (actionType == LivestockActionType.COLLECT_MOB_DROPS) {
                if (level == null || dropEntityId == null) return false;
                Entity e = level.getEntity(dropEntityId);
                return e instanceof ItemEntity ie && ie.isAlive();
            }
            return animal != null && animal.isAlive();
        }

        public Vec3 targetPosition(ServerLevel level) {
            if (actionType == LivestockActionType.COLLECT_MOB_DROPS) {
                if (level != null && dropEntityId != null && level.getEntity(dropEntityId) instanceof ItemEntity ie && ie.isAlive()) {
                    return ie.position();
                }
                return dropPos != null ? Vec3.atCenterOf(dropPos) : Vec3.ZERO;
            }
            return animal != null ? animal.position() : Vec3.ZERO;
        }
    }

    private static final long MILK_COOLDOWN_TICKS = 1200L;
    private static final long ARMADILLO_BRUSH_COOLDOWN_TICKS = 1200L;
    private static final long BABY_FEED_COOLDOWN_TICKS = 200L;

    private final Map<UUID, Long> lastMilkedTick = new HashMap<>();
    private final Map<UUID, Long> lastBrushedTick = new HashMap<>();
    private final Map<UUID, Long> lastBabyFedTick = new HashMap<>();

    public static boolean isAnimalReadyForHarvest(Level level, Animal animal) {
        if (animal == null || !animal.isAlive() || animal.isBaby()) return false;
        if (animal instanceof Sheep sheep) return sheep.readyForShearing();
        if (animal instanceof MushroomCow) return true;
        if (animal instanceof Cow) return true;
        if (animal instanceof Goat) return true;
        if (animal instanceof Armadillo armadillo) return !armadillo.isScared();
        if (animal instanceof Chicken) return true;
        if (animal instanceof IShearable shearable && level != null) {
            return shearable.isShearable(null, new ItemStack(Items.SHEARS), level, animal.blockPosition());
        }
        return false;
    }

    private static BarnLivestockRules.BarnMobRule ruleFor(WorkArea activeArea, EntityType<?> type) {
        if (activeArea == null || type == null) return BarnLivestockRules.BarnMobRule.DEFAULT;
        ResourceLocation rl = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return rl == null ? BarnLivestockRules.BarnMobRule.DEFAULT : activeArea.getBarnMobRule(rl.toString());
    }

    public static boolean isEligibleForCulling(boolean isBaby, boolean hasCustomName, boolean isTame) {
        return !isBaby && !hasCustomName && !isTame;
    }

    public static int computeExcessAdultCount(int adultCount, int maxPerSpecies) {
        return Math.max(0, adultCount - Math.max(1, maxPerSpecies));
    }

    public static boolean canBreedSpecies(int totalSpeciesCount, int maxPerSpecies, int readyAdultCount) {
        return totalSpeciesCount < maxPerSpecies && readyAdultCount >= 2;
    }

    public LivestockTarget findNextTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos origin,
            int radius
    ) {
        if (level == null || earthling == null || settings == null || origin == null) return null;

        WorkArea activeArea = earthling.resolveCurrentWorkArea(level);
        AABB box = BarnLivestockRules.computeScanAabb(activeArea, origin, radius);
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, box, Animal::isAlive);

        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        long now = level.getGameTime();
        boolean masterHarvest = activeArea == null || activeArea.isHarvestMobsEnabled();

        // 1. Mob Product Harvesting (gated by Master Harvest Mobs + per-species Harvest toggle)
        if (masterHarvest) {
            if (!animals.isEmpty()) {
                boolean hasShears = inv.hasMatching(
                        s -> s.getItem() instanceof ShearsItem && !ToolSaverMode.isProtected(s, settings.getToolSaverMode()),
                        chestLevel, chestPos);
                boolean hasBucket = inv.hasMatching(s -> s.is(Items.BUCKET), chestLevel, chestPos);
                boolean hasBowl = inv.hasMatching(s -> s.is(Items.BOWL), chestLevel, chestPos);
                boolean hasBrush = inv.hasMatching(
                        s -> s.getItem() instanceof BrushItem && !ToolSaverMode.isProtected(s, settings.getToolSaverMode()),
                        chestLevel, chestPos);

                // 1a. Shear unsheared adult sheep
                if (hasShears) {
                    LivestockTarget bestShear = null;
                    for (Animal a : animals) {
                        if (a instanceof Sheep sheep && !sheep.isBaby() && sheep.readyForShearing()
                                && BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, a.getType()))) {
                            double d = earthling.distanceToSqr(sheep);
                            if (bestShear == null || d < bestShear.distSq()) {
                                bestShear = new LivestockTarget(sheep, LivestockActionType.SHEAR, d);
                            }
                        }
                    }
                    if (bestShear != null) return bestShear;
                }

                // 1b. Mooshroom Mushroom Stew (Bowl) or Milk (Bucket) — never shear-convert into Cow
                if (hasBowl || hasBucket) {
                    LivestockTarget bestMooshroom = null;
                    for (Animal a : animals) {
                        if (a instanceof MushroomCow mooshroom && !mooshroom.isBaby()
                                && BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, a.getType()))) {
                            long prev = lastMilkedTick.getOrDefault(mooshroom.getUUID(), Long.MIN_VALUE / 4);
                            if (now - prev >= MILK_COOLDOWN_TICKS) {
                                LivestockActionType act = hasBowl ? LivestockActionType.STEW_MOOSHROOM : LivestockActionType.MILK;
                                double d = earthling.distanceToSqr(mooshroom);
                                if (bestMooshroom == null || d < bestMooshroom.distSq()) {
                                    bestMooshroom = new LivestockTarget(mooshroom, act, d);
                                }
                            }
                        }
                    }
                    if (bestMooshroom != null) return bestMooshroom;
                }

                // 1c. Milk adult Cows & Goats
                if (hasBucket) {
                    LivestockTarget bestMilk = null;
                    for (Animal a : animals) {
                        if (a.isBaby()) continue;
                        if (!(a instanceof Cow) && !(a instanceof Goat)) continue;
                        if (a instanceof MushroomCow) continue;
                        if (!BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, a.getType()))) continue;
                        long prev = lastMilkedTick.getOrDefault(a.getUUID(), Long.MIN_VALUE / 4);
                        if (now - prev >= MILK_COOLDOWN_TICKS) {
                            double d = earthling.distanceToSqr(a);
                            LivestockActionType act = (a instanceof Goat) ? LivestockActionType.MILK_GOAT : LivestockActionType.MILK;
                            if (bestMilk == null || d < bestMilk.distSq()) {
                                bestMilk = new LivestockTarget(a, act, d);
                            }
                        }
                    }
                    if (bestMilk != null) return bestMilk;
                }

                // 1d. Brush adult Armadillos for Scutes
                if (hasBrush) {
                    LivestockTarget bestBrush = null;
                    for (Animal a : animals) {
                        if (a instanceof Armadillo armadillo && !armadillo.isBaby() && !armadillo.isScared()
                                && BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, a.getType()))) {
                            long prev = lastBrushedTick.getOrDefault(armadillo.getUUID(), Long.MIN_VALUE / 4);
                            if (now - prev >= ARMADILLO_BRUSH_COOLDOWN_TICKS) {
                                double d = earthling.distanceToSqr(armadillo);
                                if (bestBrush == null || d < bestBrush.distSq()) {
                                    bestBrush = new LivestockTarget(armadillo, LivestockActionType.BRUSH_ARMADILLO, d);
                                }
                            }
                        }
                    }
                    if (bestBrush != null) return bestBrush;
                }

                // 1e. Modded IShearable animals (excluding vanilla Sheep & MushroomCow)
                if (hasShears) {
                    LivestockTarget bestModShear = null;
                    ItemStack dummyShears = new ItemStack(Items.SHEARS);
                    for (Animal a : animals) {
                        if (a instanceof Sheep || a instanceof MushroomCow || a.isBaby()) continue;
                        if (!(a instanceof IShearable shearable)) continue;
                        if (!BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, a.getType()))) continue;
                        if (!shearable.isShearable(null, dummyShears, level, a.blockPosition())) continue;
                        double d = earthling.distanceToSqr(a);
                        if (bestModShear == null || d < bestModShear.distSq()) {
                            bestModShear = new LivestockTarget(a, LivestockActionType.SHEAR_MODDED, d);
                        }
                    }
                    if (bestModShear != null) return bestModShear;
                }
            }

            // 1f. Chicken Egg / Feather pickup inside the Barn Pen
            if (BarnLivestockRules.canHarvestSpecies(masterHarvest, ruleFor(activeArea, EntityType.CHICKEN))) {
                List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, box,
                        ie -> ie.isAlive() && !ie.getItem().isEmpty()
                                && (ie.getItem().is(Items.EGG) || ie.getItem().is(Items.FEATHER)));
                ItemEntity bestDrop = null;
                double bestDropDist = Double.MAX_VALUE;
                for (ItemEntity ie : drops) {
                    double d = earthling.distanceToSqr(ie);
                    if (d < bestDropDist) {
                        bestDropDist = d;
                        bestDrop = ie;
                    }
                }
                if (bestDrop != null) {
                    return new LivestockTarget(null, LivestockActionType.COLLECT_MOB_DROPS,
                            bestDropDist, bestDrop.blockPosition(), bestDrop.getUUID());
                }
            }
        }

        if (animals.isEmpty()) return null;

        // Group by species for breeding & cap checks
        Map<EntityType<?>, List<Animal>> byType = new HashMap<>();
        for (Animal a : animals) {
            byType.computeIfAbsent(a.getType(), k -> new ArrayList<>()).add(a);
        }

        int baseCap = activeArea != null ? activeArea.getLivestockMaxPerSpecies() : settings.getLivestockMaxPerSpecies();

        // 2b. Heal injured animals in Barn Area when Barn Trough auto-heal is enabled
        if (activeArea != null && activeArea.isAutoHealAnimals()) {
            LivestockTarget bestHeal = null;
            for (Animal a : animals) {
                if (a.getHealth() + 0.5F < a.getMaxHealth()) {
                    double d = earthling.distanceToSqr(a);
                    if (bestHeal == null || d < bestHeal.distSq()) {
                        bestHeal = new LivestockTarget(a, LivestockActionType.HEAL_ANIMAL, d);
                    }
                }
            }
            if (bestHeal != null) return bestHeal;
        }

        // 2c. Opportunistically harvest ready beehives inside Barn Area without angering bees
        if (activeArea != null && activeArea.isHarvestBeehives()) {
            tryHarvestReadyBeehive(level, earthling, activeArea);
        }

        // 3. Breed adults when under species cap & per-species Breed toggle is ON
        Map<EntityType<?>, Boolean> hasFoodForType = new HashMap<>();
        LivestockTarget bestBreed = null;
        for (Map.Entry<EntityType<?>, List<Animal>> entry : byType.entrySet()) {
            BarnLivestockRules.BarnMobRule rule = ruleFor(activeArea, entry.getKey());
            if (!BarnLivestockRules.canBreedSpeciesRule(rule)) continue;
            int cap = rule.effectiveCap(baseCap);
            List<Animal> group = entry.getValue();
            if (group.size() >= cap) continue;
            List<Animal> readyAdults = new ArrayList<>();
            for (Animal a : group) {
                if (!a.isBaby() && a.getAge() == 0 && a.canFallInLove() && !a.isInLove()) {
                    readyAdults.add(a);
                }
            }
            if (canBreedSpecies(group.size(), cap, readyAdults.size())) {
                Animal sample = readyAdults.get(0);
                boolean hasFood = hasFoodForType.computeIfAbsent(entry.getKey(),
                        ignored -> inv.hasMatching(sample::isFood, chestLevel, chestPos));
                if (hasFood) {
                    for (Animal candidate : readyAdults) {
                        double d = earthling.distanceToSqr(candidate);
                        if (bestBreed == null || d < bestBreed.distSq()) {
                            bestBreed = new LivestockTarget(candidate, LivestockActionType.BREED, d);
                        }
                    }
                }
            }
        }
        if (bestBreed != null) return bestBreed;

        // 4. Feed babies to accelerate growth (reusing per-species food availability)
        LivestockTarget bestBaby = null;
        for (Animal a : animals) {
            if (!a.isBaby()) continue;
            long prev = lastBabyFedTick.getOrDefault(a.getUUID(), Long.MIN_VALUE / 4);
            if (now - prev < BABY_FEED_COOLDOWN_TICKS) continue;
            boolean hasFood = hasFoodForType.computeIfAbsent(a.getType(),
                    ignored -> inv.hasMatching(a::isFood, chestLevel, chestPos));
            if (!hasFood) continue;
            double d = earthling.distanceToSqr(a);
            if (bestBaby == null || d < bestBaby.distSq()) {
                bestBaby = new LivestockTarget(a, LivestockActionType.FEED_BABY, d);
            }
        }
        if (bestBaby != null) return bestBaby;

        // 5. Optional adult-only culling (requires Master Harvest Mobs + Global Auto-Cull + per-species Cull)
        boolean globalCull = settings.isLivestockCullExcess() || (activeArea != null && activeArea.isAutoCullExcess());
        if (masterHarvest && globalCull) {
            LivestockTarget bestCull = null;
            for (Map.Entry<EntityType<?>, List<Animal>> entry : byType.entrySet()) {
                BarnLivestockRules.BarnMobRule rule = ruleFor(activeArea, entry.getKey());
                if (!BarnLivestockRules.canCullSpecies(masterHarvest, globalCull, rule)) continue;
                int cullAbove = activeArea != null ? rule.effectiveCap(baseCap) : settings.getLivestockCullAbove();
                List<Animal> cullableAdults = new ArrayList<>();
                int adultCount = 0;
                for (Animal a : entry.getValue()) {
                    if (!a.isBaby()) {
                        adultCount++;
                        boolean isProtectedPet = isProtectedAnimal(a);
                        if (isEligibleForCulling(false, a.hasCustomName(), isProtectedPet)) {
                            cullableAdults.add(a);
                        }
                    }
                }
                if (computeExcessAdultCount(adultCount, cullAbove) > 0 && !cullableAdults.isEmpty()) {
                    for (Animal candidate : cullableAdults) {
                        double d = earthling.distanceToSqr(candidate);
                        if (bestCull == null || d < bestCull.distSq()) {
                            bestCull = new LivestockTarget(candidate, LivestockActionType.CULL_EXCESS, d);
                        }
                    }
                }
            }
            return bestCull;
        }

        return null;
    }

    public boolean executeTarget(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            LivestockTarget target
    ) {
        if (target == null || !target.isTargetValid(level)) return false;
        EarthlingInventory inv = earthling.getEarthlingInventory();
        ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
        BlockPos chestPos = earthling.getLinkedChestPos();
        long now = level.getGameTime();

        if (target.actionType() == LivestockActionType.COLLECT_MOB_DROPS) {
            if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
            BlockPos center = target.dropPos() != null ? target.dropPos() : earthling.blockPosition();
            AABB pickupBox = new AABB(center).inflate(2.5);
            List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, pickupBox,
                    ie -> ie.isAlive() && !ie.getItem().isEmpty()
                            && (ie.getItem().is(Items.EGG) || ie.getItem().is(Items.FEATHER)));
            if (items.isEmpty()) return false;
            List<ItemStack> drops = new ArrayList<>();
            for (ItemEntity ie : items) {
                drops.add(ie.getItem().copy());
                ie.discard();
            }
            if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, center) && !drops.isEmpty()
                    && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BARN_BONUS_HARVEST_CHANCE, level.random.nextDouble())) {
                ItemStack first = drops.get(0);
                if (!first.isEmpty() && first.getMaxStackSize() > 1) {
                    drops.add(first.copyWithCount(1));
                }
            }
            earthling.swing(InteractionHand.MAIN_HAND);
            earthling.routeDropsToChestOrGround(level, center, drops);
            return true;
        }

        Animal animal = target.animal();
        if (animal == null || !animal.isAlive()) return false;

        switch (target.actionType()) {
            case HEAL_ANIMAL -> {
                if (animal.getHealth() + 0.5F >= animal.getMaxHealth()) return false;
                ItemStack food = inv.extractOne(animal::isFood, chestLevel, chestPos);
                float healAmt = food.isEmpty() ? 2.0F : 4.0F;
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, animal.blockPosition())) {
                    healAmt += StationCopperBoostLogic.BARN_BONUS_HEAL;
                    pulseCopperBabyGrowthNearby(level, animal.blockPosition());
                }
                animal.heal(healAmt);
                earthling.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, animal.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.6F, 1.2F);
                level.sendParticles(ParticleTypes.HEART,
                        animal.getX(), animal.getY() + animal.getBbHeight() + 0.2, animal.getZ(),
                        4, 0.3, 0.2, 0.3, 0.02);
                return true;
            }
            case SHEAR -> {
                if (!(animal instanceof Sheep sheep) || !sheep.readyForShearing()) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                int shearsSlot = inv.ensureToolMatching(
                        s -> s.getItem() instanceof ShearsItem,
                        settings.getToolSaverMode(), chestLevel, chestPos);
                if (shearsSlot < 0) return false;

                inv.setActiveToolSlot(shearsSlot);
                earthling.syncHeldTool();
                earthling.swing(InteractionHand.MAIN_HAND);
                sheep.shear(SoundSource.NEUTRAL);
                inv.damageToolInSlot(shearsSlot, 1, earthling, settings.getToolSaverMode());
                earthling.syncHeldTool();

                boolean copperHarvest = StationCopperBoostService.tryConsumeBoostCharge(level, earthling, sheep.blockPosition());
                collectNearbyEntityDrops(level, earthling, settings, sheep.blockPosition(), false, copperHarvest);
                return true;
            }
            case SHEAR_MODDED -> {
                if (animal instanceof Sheep || animal instanceof MushroomCow || animal.isBaby()) return false;
                if (!(animal instanceof IShearable shearable)) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                int shearsSlot = inv.ensureToolMatching(
                        s -> s.getItem() instanceof ShearsItem,
                        settings.getToolSaverMode(), chestLevel, chestPos);
                if (shearsSlot < 0) return false;

                ItemStack shears = inv.getHandler().getStackInSlot(shearsSlot);
                if (!shearable.isShearable(null, shears, level, animal.blockPosition())) return false;

                inv.setActiveToolSlot(shearsSlot);
                earthling.syncHeldTool();
                earthling.swing(InteractionHand.MAIN_HAND);
                List<ItemStack> drops = shearable.onSheared(null, shears, level, animal.blockPosition());
                inv.damageToolInSlot(shearsSlot, 1, earthling, settings.getToolSaverMode());
                earthling.syncHeldTool();

                level.playSound(null, animal.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.NEUTRAL, 0.9f, 1.0f);
                boolean copperHarvest = StationCopperBoostService.tryConsumeBoostCharge(level, earthling, animal.blockPosition());
                if (drops != null && !drops.isEmpty()) {
                    List<ItemStack> out = new ArrayList<>(drops);
                    if (copperHarvest && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BARN_BONUS_HARVEST_CHANCE, level.random.nextDouble())) {
                        ItemStack first = out.get(0);
                        if (!first.isEmpty() && first.getMaxStackSize() > 1) {
                            out.add(first.copyWithCount(1));
                        }
                    }
                    earthling.routeDropsToChestOrGround(level, animal.blockPosition(), out);
                } else {
                    collectNearbyEntityDrops(level, earthling, settings, animal.blockPosition(), false, copperHarvest);
                }
                return true;
            }
            case MILK -> {
                if (!(animal instanceof Cow cow) || cow.isBaby()) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                ItemStack bucket = inv.extractOne(s -> s.is(Items.BUCKET), chestLevel, chestPos);
                if (bucket.isEmpty()) return false;

                lastMilkedTick.put(cow.getUUID(), now);
                earthling.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, cow.blockPosition(),
                        cow instanceof MushroomCow ? SoundEvents.MOOSHROOM_MILK : SoundEvents.COW_MILK,
                        SoundSource.NEUTRAL, 0.9f, 1.0f);
                earthling.routeDropsToChestOrGround(level, cow.blockPosition(), List.of(new ItemStack(Items.MILK_BUCKET)));
                return true;
            }
            case MILK_GOAT -> {
                if (!(animal instanceof Goat goat) || goat.isBaby()) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                ItemStack bucket = inv.extractOne(s -> s.is(Items.BUCKET), chestLevel, chestPos);
                if (bucket.isEmpty()) return false;

                lastMilkedTick.put(goat.getUUID(), now);
                earthling.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, goat.blockPosition(), SoundEvents.GOAT_MILK, SoundSource.NEUTRAL, 0.9f, 1.0f);
                earthling.routeDropsToChestOrGround(level, goat.blockPosition(), List.of(new ItemStack(Items.MILK_BUCKET)));
                return true;
            }
            case STEW_MOOSHROOM -> {
                if (!(animal instanceof MushroomCow mooshroom) || mooshroom.isBaby()) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                ItemStack bowl = inv.extractOne(s -> s.is(Items.BOWL), chestLevel, chestPos);
                if (bowl.isEmpty()) return false;

                lastMilkedTick.put(mooshroom.getUUID(), now);
                earthling.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, mooshroom.blockPosition(), SoundEvents.MOOSHROOM_MILK, SoundSource.NEUTRAL, 0.9f, 1.0f);
                earthling.routeDropsToChestOrGround(level, mooshroom.blockPosition(), List.of(new ItemStack(Items.MUSHROOM_STEW)));
                return true;
            }
            case BRUSH_ARMADILLO -> {
                if (!(animal instanceof Armadillo armadillo) || armadillo.isBaby() || armadillo.isScared()) return false;
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;
                int brushSlot = inv.ensureToolMatching(
                        s -> s.getItem() instanceof BrushItem,
                        settings.getToolSaverMode(), chestLevel, chestPos);
                if (brushSlot < 0) return false;

                inv.setActiveToolSlot(brushSlot);
                earthling.syncHeldTool();
                earthling.swing(InteractionHand.MAIN_HAND);
                if (!armadillo.brushOffScute()) return false;

                lastBrushedTick.put(armadillo.getUUID(), now);
                inv.damageToolInSlot(brushSlot, 16, earthling, settings.getToolSaverMode());
                earthling.syncHeldTool();
                collectNearbyEntityDrops(level, earthling, settings, armadillo.blockPosition());
                return true;
            }
            case BREED -> {
                if (animal.isBaby() || animal.getAge() != 0 || !animal.canFallInLove() || animal.isInLove()) {
                    return false;
                }
                ItemStack food = inv.extractOne(animal::isFood, chestLevel, chestPos);
                if (food.isEmpty()) return false;

                earthling.swing(InteractionHand.MAIN_HAND);
                animal.setInLove(null);
                if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, animal.blockPosition())) {
                    pulseCopperBabyGrowthNearby(level, animal.blockPosition());
                }
                level.playSound(null, animal.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.7f, 1.1f);
                level.sendParticles(ParticleTypes.HEART, animal.getX(), animal.getY() + animal.getBbHeight(), animal.getZ(),
                        6, 0.25, 0.25, 0.25, 0.02);
                return true;
            }
            case FEED_BABY -> {
                if (!animal.isBaby()) return false;
                ItemStack food = inv.extractOne(animal::isFood, chestLevel, chestPos);
                if (food.isEmpty()) return false;

                lastBabyFedTick.put(animal.getUUID(), now);
                earthling.swing(InteractionHand.MAIN_HAND);
                animal.ageUp(AgeableMob.getSpeedUpSecondsWhenFeeding(-animal.getAge()), true);
                level.playSound(null, animal.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.NEUTRAL, 0.7f, 1.3f);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, animal.getX(), animal.getY() + animal.getBbHeight(), animal.getZ(),
                        6, 0.25, 0.25, 0.25, 0.03);
                return true;
            }
            case CULL_EXCESS -> {
                if (!isEligibleForCulling(animal.isBaby(), animal.hasCustomName(), isProtectedAnimal(animal))) {
                    return false;
                }
                if (!earthling.ensureStorageReadyForHarvest(settings)) return false;

                BlockPos dropOrigin = animal.blockPosition();
                earthling.swing(InteractionHand.MAIN_HAND);
                animal.hurt(level.damageSources().mobAttack(earthling), animal.getMaxHealth() + 40.0f);
                WorkArea barnArea = earthling.resolveCurrentWorkArea(level);
                boolean bountyActive = earthling.hasMysticHarvestFlockBuff()
                        || (barnArea != null && barnArea.isMysticBloomActive(now));
                collectNearbyEntityDrops(level, earthling, settings, dropOrigin, bountyActive);
                return true;
            }
        }
        return false;
    }

    private static boolean isProtectedAnimal(Animal a) {
        if (a instanceof TamableAnimal t && t.isTame()) return true;
        if (a instanceof AbstractHorse h && h.isTamed()) return true;
        if (a instanceof Axolotl ax && ax.fromBucket()) return true;
        return EarthlingAllianceHelper.hasAnyOwner(a);
    }

    private static void collectNearbyEntityDrops(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos center
    ) {
        collectNearbyEntityDrops(level, earthling, settings, center, false);
    }

    private static void collectNearbyEntityDrops(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos center,
            boolean bountyCullLoot
    ) {
        collectNearbyEntityDrops(level, earthling, settings, center, bountyCullLoot, false);
    }

    private static void collectNearbyEntityDrops(
            ServerLevel level,
            EarthlingEntity earthling,
            TaskSettings settings,
            BlockPos center,
            boolean bountyCullLoot,
            boolean copperHarvestBonus
    ) {
        AABB pickupBox = new AABB(center).inflate(2.5);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, pickupBox, ItemEntity::isAlive);
        if (items.isEmpty()) return;

        List<ItemStack> drops = new ArrayList<>();
        for (ItemEntity ie : items) {
            ItemStack s = ie.getItem();
            if (!s.isEmpty()) {
                drops.add(s.copy());
                if (bountyCullLoot && s.getMaxStackSize() > 1) {
                    int bonus = MysticMagicLogic.rollBonusDropCount(0.85D, 2, level.random.nextDouble());
                    if (bonus > 0) {
                        drops.add(s.copyWithCount(bonus));
                    }
                }
            }
            ie.discard();
        }
        if (copperHarvestBonus && !drops.isEmpty()
                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BARN_BONUS_HARVEST_CHANCE, level.random.nextDouble())) {
            ItemStack first = drops.get(0);
            if (!first.isEmpty() && first.getMaxStackSize() > 1) {
                drops.add(first.copyWithCount(1));
            }
        }
        earthling.routeDropsToChestOrGround(level, center, drops);
    }

    private static void pulseCopperBabyGrowthNearby(ServerLevel level, BlockPos center) {
        AABB box = new AABB(center).inflate(4.0D, 2.0D, 4.0D);
        List<Animal> babies = level.getEntitiesOfClass(Animal.class, box, a -> a.isAlive() && a.isBaby());
        int boosted = 0;
        for (Animal baby : babies) {
            if (boosted >= 4) break;
            baby.ageUp(StationCopperBoostLogic.BARN_BABY_AGE_UP_TICKS, true);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    baby.getX(), baby.getY() + baby.getBbHeight() + 0.2, baby.getZ(),
                    3, 0.2, 0.15, 0.2, 0.02);
            boosted++;
        }
    }

    public static boolean isBeehiveReadyForHarvest(int honeyLevel) {
        return honeyLevel >= 5;
    }

    private static void tryHarvestReadyBeehive(ServerLevel level, EarthlingEntity earthling, WorkArea area) {
        if (level == null || earthling == null || area == null || !area.isAreaConfigured()) return;
        BlockPos min = area.getMinPos();
        BlockPos max = area.getMaxPos();
        final boolean[] harvested = {false};
        com.greenmine.hearthling.settlement.ChunkBlockEntityScanner.forEachInBox(
                level, min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(),
                (pos, be) -> {
                    if (harvested[0]) return;
                    if (!(be instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity)) return;
                    net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
                    if (!state.hasProperty(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL)) return;
                    if (!isBeehiveReadyForHarvest(state.getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL))) return;

                    EarthlingInventory inv = earthling.getEarthlingInventory();
                    ServerLevel chestLevel = earthling.resolveLinkedChestLevel(level.getServer());
                    BlockPos chestPos = earthling.getLinkedChestPos();
                    ItemStack bottle = inv.extractOne(s -> s.is(Items.GLASS_BOTTLE), chestLevel, chestPos);
                    List<ItemStack> loot = new ArrayList<>();
                    if (!bottle.isEmpty()) {
                        loot.add(new ItemStack(Items.HONEY_BOTTLE, 1));
                    } else {
                        int combs = 3;
                        if (StationCopperBoostService.tryConsumeBoostCharge(level, earthling, pos)
                                && StationCopperBoostLogic.rollChance(StationCopperBoostLogic.BARN_BONUS_HARVEST_CHANCE, level.random.nextDouble())) {
                            combs += 1;
                        }
                        loot.add(new ItemStack(Items.HONEYCOMB, combs));
                    }
                    level.setBlock(pos, state.setValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL, 0), 3);
                    level.playSound(null, pos, SoundEvents.BEEHIVE_SHEAR, SoundSource.BLOCKS, 0.7F, 1.0F);
                    earthling.routeDropsToChestOrGround(level, pos.above(), loot);
                    harvested[0] = true;
                }
        );
    }
}
