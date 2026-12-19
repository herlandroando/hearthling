package com.greenmine.hearthling.item;

import com.greenmine.hearthling.earthling.sim.StoragePlanner;
import com.greenmine.hearthling.entity.EarthlingEntity;
import com.greenmine.hearthling.entity.EarthlingInventory;
import com.greenmine.hearthling.network.S2CMapSlicePacket;
import com.greenmine.hearthling.network.S2COpenChestLinkScreenPacket;
import com.greenmine.hearthling.network.S2CSettlementSnapshotPacket;
import com.greenmine.hearthling.settlement.EarthlingRecord;
import com.greenmine.hearthling.settlement.MapSliceSampler;
import com.greenmine.hearthling.settlement.PlayerSettlement;
import com.greenmine.hearthling.settlement.SettlementSavedData;
import com.greenmine.hearthling.settlement.TotemRitualService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * Remote settlement command item: opens the Rune Stone Fog-of-War Map & Roster UI
 * to inspect all named Earthlings and click-and-drag Work Areas inside Bright Aura.
 */
public final class RuneStoneItem extends Item {
    public RuneStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        Level level = ctx.getLevel();
        BlockPos clickedPos = ctx.getClickedPos();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        BlockEntity be = sl.getBlockEntity(clickedPos);
        if (!EarthlingInventory.isEligibleStorageContainer(sl, clickedPos, be)) {
            return InteractionResult.PASS;
        }

        BlockPos canonicalPos = StoragePlanner.canonicalChestPos(sl, clickedPos);
        String dimId = sl.dimension().location().toString();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());
        settlement.setPickedChest(dimId, canonicalPos);
        refreshLiveStats(sl, settlement);
        data.setDirty();

        String containerName = (be instanceof Nameable nameable && nameable.hasCustomName())
                ? nameable.getCustomName().getString()
                : sl.getBlockState(canonicalPos).getBlock().getName().getString();

        sl.playSound(null, canonicalPos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.3f);
        sl.sendParticles(ParticleTypes.END_ROD,
                canonicalPos.getX() + 0.5, canonicalPos.getY() + 1.1, canonicalPos.getZ() + 0.5,
                10, 0.25, 0.2, 0.25, 0.01);

        PacketDistributor.sendToPlayer(
                sp,
                new S2COpenChestLinkScreenPacket(canonicalPos, dimId, containerName, settlement.toNbt())
        );
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        openRuneStoneFor(sp);
        return InteractionResultHolder.consume(stack);
    }

    public static void openRuneStoneFor(ServerPlayer sp) {
        if (sp == null) return;
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getOrCreate(sp.getUUID());

        refreshLiveStats(sl, settlement);

        String dim = sl.dimension().location().toString();
        BlockPos mapCenter = (settlement.hasPlacedTotem() && dim.equals(settlement.getTotemDimension()))
                ? settlement.getTotemPos()
                : sp.blockPosition();

        PacketDistributor.sendToPlayer(
                sp,
                new S2CSettlementSnapshotPacket(dim, mapCenter, settlement.toNbt(), true, "")
        );

        int[] pixels = MapSliceSampler.sampleSlice(sl, settlement,
                mapCenter.getX(), mapCenter.getY(), mapCenter.getZ(), 2, true);
        PacketDistributor.sendToPlayer(
                sp,
                new S2CMapSlicePacket(mapCenter.getX(), mapCenter.getY(), mapCenter.getZ(), 2, true, pixels)
        );

        sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5f, 1.3f);
    }

    public static void syncSettlementSnapshot(ServerPlayer sp) {
        if (sp == null) return;
        ServerLevel sl = sp.serverLevel();
        SettlementSavedData data = SettlementSavedData.get(sl.getServer());
        PlayerSettlement settlement = data.getIfPresent(sp.getUUID());
        if (settlement == null) return;

        refreshLiveStats(sl, settlement);
        String dim = sl.dimension().location().toString();
        BlockPos center = (settlement.hasPlacedTotem() && dim.equals(settlement.getTotemDimension()))
                ? settlement.getTotemPos()
                : sp.blockPosition();
        PacketDistributor.sendToPlayer(
                sp,
                new S2CSettlementSnapshotPacket(dim, center, settlement.toNbt(), false, "")
        );
    }

    public static void refreshLiveStats(ServerLevel sl, PlayerSettlement settlement) {
        for (EarthlingRecord rec : settlement.getEarthlings()) {
            if (rec.getStatus() == EarthlingRecord.Status.ACTIVE && rec.getActiveEntityId() != null) {
                EarthlingEntity e = TotemRitualService.findActiveEntity(sl.getServer(), rec.getActiveEntityId());
                if (e != null) {
                    rec.setLastDimension(e.level().dimension().location().toString());
                    rec.setLastPos(e.blockPosition());
                    rec.setLastHp(e.getHealth());
                    rec.setLastMood(e.getMood());
                    rec.setLastScared(e.isScared());
                    rec.setLastGuardAlert(e.isGuardAlertActive());
                    rec.setLastWorkState(e.getWorkState());
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.hearthling.rune_stone.desc").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.hearthling.rune_stone.hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.hearthling.rune_stone.hint_chest").withStyle(ChatFormatting.GRAY));
    }
}
