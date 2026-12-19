package com.greenmine.hearthling.item;

import com.greenmine.hearthling.earthling.sim.CaptureFilter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Reusable Mob Capture Orb usable by both players and Earthlings to capture, transport, and release living mobs.
 */
public final class MobCaptureOrbItem extends Item {
    public static final String TAG_ENTITY_NBT = "CapturedEntity";
    public static final String TAG_ENTITY_TYPE = "CapturedType";
    public static final String TAG_ENTITY_NAME = "CapturedName";
    public static final String TAG_ENTITY_HEALTH = "CapturedHealth";
    public static final String TAG_ENTITY_MAX_HEALTH = "CapturedMaxHealth";

    /**
     * Outcome of capturing a mob into an orb held in a player's hand.
     */
    public record CaptureHandOutcome(ItemStack newHandStack, ItemStack extraInventoryOrb) {}

    public MobCaptureOrbItem(Properties properties) {
        super(properties);
    }

    private static CompoundTag readCustomTag(ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        return cd != null ? cd.copyTag() : null;
    }

    public static boolean hasCapturedMob(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof MobCaptureOrbItem)) return false;
        CompoundTag tag = readCustomTag(stack);
        return tag != null && tag.contains(TAG_ENTITY_NBT) && tag.contains(TAG_ENTITY_TYPE);
    }

    public static String getCapturedTypeId(ItemStack stack) {
        CompoundTag tag = readCustomTag(stack);
        return tag != null ? tag.getString(TAG_ENTITY_TYPE) : "";
    }

    /**
     * Writes captured mob NBT metadata onto a single empty Mob Capture Orb and locks its max stack size to 1.
     */
    public static boolean writeCapturedData(
            ItemStack orb,
            CompoundTag entityTag,
            String typeId,
            String displayName,
            float health,
            float maxHealth
    ) {
        if (orb.isEmpty() || orb.getCount() != 1 || !(orb.getItem() instanceof MobCaptureOrbItem)) return false;
        if (hasCapturedMob(orb) || entityTag == null || typeId == null || typeId.isBlank()) return false;

        CustomData.update(DataComponents.CUSTOM_DATA, orb, tag -> {
            tag.put(TAG_ENTITY_NBT, entityTag.copy());
            tag.putString(TAG_ENTITY_TYPE, typeId);
            tag.putString(TAG_ENTITY_NAME, displayName == null ? "" : displayName);
            tag.putFloat(TAG_ENTITY_HEALTH, health);
            tag.putFloat(TAG_ENTITY_MAX_HEALTH, maxHealth);
        });
        orb.set(DataComponents.MAX_STACK_SIZE, 1);
        return true;
    }

    /**
     * Computes how a player's hand stack and inventory change after capturing a mob into a single filled orb.
     */
    public static CaptureHandOutcome resolveCaptureHandTransition(
            ItemStack handStack,
            ItemStack filledOrb,
            boolean infiniteMaterials
    ) {
        if (infiniteMaterials) {
            return new CaptureHandOutcome(handStack, filledOrb);
        }
        if (handStack.getCount() <= 1) {
            return new CaptureHandOutcome(filledOrb, ItemStack.EMPTY);
        }
        ItemStack remaining = handStack.copy();
        remaining.shrink(1);
        return new CaptureHandOutcome(remaining, filledOrb);
    }

    public static boolean captureIntoOrb(ItemStack orb, LivingEntity target) {
        if (orb.isEmpty() || orb.getCount() != 1 || !(orb.getItem() instanceof MobCaptureOrbItem)) return false;
        if (hasCapturedMob(orb) || !CaptureFilter.canPlayerCapture(target)) return false;

        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (key == null) return false;

        CompoundTag entityTag = new CompoundTag();
        target.saveWithoutId(entityTag);
        entityTag.remove("UUID");
        entityTag.remove("Pos");
        entityTag.remove("Motion");
        entityTag.remove("Rotation");
        entityTag.remove("PortalCooldown");
        entityTag.remove("Leash");
        entityTag.remove("Passengers");

        String displayName = target.getDisplayName().getString();
        float health = target.getHealth();
        float maxHealth = target.getMaxHealth();
        if (!writeCapturedData(orb, entityTag, key.toString(), displayName, health, maxHealth)) {
            return false;
        }

        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    14, 0.25, 0.25, 0.25, 0.04);
            sl.playSound(null, target.blockPosition(), SoundEvents.ENDER_EYE_DEATH, SoundSource.NEUTRAL, 0.8f, 1.35f);
        }
        target.discard();
        return true;
    }

    public static Entity releaseFromOrb(ServerLevel level, ItemStack orb, BlockPos releasePos) {
        if (level == null || orb.isEmpty() || !hasCapturedMob(orb)) return null;
        CompoundTag tag = readCustomTag(orb);
        if (tag == null) return null;

        ResourceLocation typeKey = ResourceLocation.tryParse(tag.getString(TAG_ENTITY_TYPE));
        if (typeKey == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(typeKey)) return null;
        EntityType<?> entityType = BuiltInRegistries.ENTITY_TYPE.get(typeKey);
        if (entityType == null) return null;

        Entity entity = entityType.create(level);
        if (entity == null) return null;

        CompoundTag entityTag = tag.getCompound(TAG_ENTITY_NBT).copy();
        entityTag.remove("UUID");
        entityTag.remove("Pos");
        entityTag.remove("Motion");
        entityTag.remove("Rotation");
        entity.load(entityTag);

        BlockPos safePos = releasePos;
        if (level.getBlockState(safePos).blocksMotion() && !level.getBlockState(safePos.above()).blocksMotion()) {
            safePos = safePos.above();
        }
        double sx = safePos.getX() + 0.5;
        double sy = safePos.getY() + 0.05;
        double sz = safePos.getZ() + 0.5;
        entity.moveTo(sx, sy, sz, level.random.nextFloat() * 360.0f, 0.0f);
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        if (!level.addFreshEntity(entity)) {
            return null;
        }

        clearCapturedData(orb);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, sx, sy + 0.5, sz, 12, 0.3, 0.3, 0.3, 0.04);
        level.playSound(null, releasePos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 0.85f, 1.25f);
        return entity;
    }

    public static void clearCapturedData(ItemStack orb) {
        CompoundTag tag = readCustomTag(orb);
        if (tag != null) {
            tag.remove(TAG_ENTITY_NBT);
            tag.remove(TAG_ENTITY_TYPE);
            tag.remove(TAG_ENTITY_NAME);
            tag.remove(TAG_ENTITY_HEALTH);
            tag.remove(TAG_ENTITY_MAX_HEALTH);
            if (tag.isEmpty()) {
                orb.remove(DataComponents.CUSTOM_DATA);
            } else {
                orb.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            }
        }
        Integer defaultMaxStack = orb.getItem().components().get(DataComponents.MAX_STACK_SIZE);
        if (defaultMaxStack != null) {
            orb.set(DataComponents.MAX_STACK_SIZE, defaultMaxStack);
        } else {
            orb.remove(DataComponents.MAX_STACK_SIZE);
        }
    }

    private static void giveOrDropOrb(Player player, ItemStack orb) {
        if (orb.isEmpty()) return;
        if (!player.getInventory().add(orb)) {
            player.drop(orb, false);
        }
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ItemStack handStack = player.getItemInHand(hand);
        if (hasCapturedMob(handStack)) {
            player.displayClientMessage(Component.translatable("msg.hearthling.orb_already_full"), true);
            return InteractionResult.FAIL;
        }
        if (!CaptureFilter.canPlayerCapture(target)) {
            player.displayClientMessage(Component.translatable("msg.hearthling.orb_cannot_capture"), true);
            return InteractionResult.FAIL;
        }
        String name = target.getDisplayName().getString();
        ItemStack capturedOrb = handStack.copyWithCount(1);
        if (captureIntoOrb(capturedOrb, target)) {
            CaptureHandOutcome outcome = resolveCaptureHandTransition(
                    handStack, capturedOrb, player.getAbilities().instabuild);
            if (outcome.newHandStack() != handStack) {
                player.setItemInHand(hand, outcome.newHandStack());
            }
            if (!outcome.extraInventoryOrb().isEmpty()) {
                giveOrDropOrb(player, outcome.extraInventoryOrb());
            }
            player.displayClientMessage(Component.translatable("msg.hearthling.orb_captured", name), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.FAIL;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        if (player == null) return InteractionResult.PASS;
        ItemStack stack = ctx.getItemInHand();
        if (!hasCapturedMob(stack)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        BlockPos releasePos = ctx.getClickedPos().relative(ctx.getClickedFace());
        Entity released;
        if (player.getAbilities().instabuild) {
            ItemStack singleCopy = stack.copyWithCount(1);
            released = releaseFromOrb((ServerLevel) level, singleCopy, releasePos);
        } else if (stack.getCount() > 1) {
            ItemStack singleOrb = stack.copyWithCount(1);
            released = releaseFromOrb((ServerLevel) level, singleOrb, releasePos);
            if (released != null) {
                stack.shrink(1);
                giveOrDropOrb(player, singleOrb);
            }
        } else {
            released = releaseFromOrb((ServerLevel) level, stack, releasePos);
        }
        if (released != null) {
            player.displayClientMessage(Component.translatable("msg.hearthling.orb_released", released.getDisplayName().getString()), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.FAIL;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return hasCapturedMob(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = readCustomTag(stack);
        if (hasCapturedMob(stack) && tag != null) {
            String name = tag.getString(TAG_ENTITY_NAME);
            String type = tag.getString(TAG_ENTITY_TYPE);
            int hp = Math.round(tag.getFloat(TAG_ENTITY_HEALTH));
            int maxHp = Math.round(tag.getFloat(TAG_ENTITY_MAX_HEALTH));
            tooltip.add(Component.translatable("tooltip.hearthling.orb.captured", name, hp, maxHp)
                    .withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal(type).withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("tooltip.hearthling.orb.hint_release")
                    .withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.hearthling.orb.empty")
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
