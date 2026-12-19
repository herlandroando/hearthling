package com.greenmine.hearthling.entity;

import com.greenmine.hearthling.block.MineShaftRopeBlock;
import com.greenmine.hearthling.earthling.mobility.MineRopeRailMath;
import com.greenmine.hearthling.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Rideable overhead pulley trolley that moves a player smoothly and rapidly along
 * a Rope-mode Mine Shaft Gate's diagonal haul-rope (~20-27 blocks/sec) with zero fall damage.
 */
public final class MineRopeRideEntity extends Entity {
    private static final EntityDataAccessor<BlockPos> GATE_POS =
            SynchedEntityData.defineId(MineRopeRideEntity.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> DESCENT_DIR =
            SynchedEntityData.defineId(MineRopeRideEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> STEP_S =
            SynchedEntityData.defineId(MineRopeRideEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> MAX_S =
            SynchedEntityData.defineId(MineRopeRideEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> TRAVEL_DIR =
            SynchedEntityData.defineId(MineRopeRideEntity.class, EntityDataSerializers.INT);

    private int emptyRiderTicks = 0;
    private int reverseCooldownTicks = 0;

    public MineRopeRideEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.blocksBuilding = false;
        this.setNoGravity(true);
    }

    public MineRopeRideEntity(Level level, BlockPos gatePos, Direction descentDir, double startS, double maxS, int travelDir) {
        this(ModEntities.MINE_ROPE_RIDE.get(), level);
        setGatePos(gatePos);
        setDescentDir(descentDir);
        setMaxS((float) Math.max(1.0, maxS));
        setStepS((float) Mth.clamp(startS, 0.0, Math.max(1.0, maxS)));
        setTravelDir(travelDir >= 0 ? 1 : -1);
        Vec3 initialPos = MineRopeRailMath.computeRideFeetPosition(getGatePos(), getDescentDir(), getStepS());
        this.setPos(initialPos.x, initialPos.y, initialPos.z);
        this.xo = initialPos.x;
        this.yo = initialPos.y;
        this.zo = initialPos.z;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(GATE_POS, BlockPos.ZERO);
        builder.define(DESCENT_DIR, Direction.NORTH.get2DDataValue());
        builder.define(STEP_S, 0.0F);
        builder.define(MAX_S, 1.0F);
        builder.define(TRAVEL_DIR, 1);
    }

    public BlockPos getGatePos() {
        return this.entityData.get(GATE_POS);
    }

    public void setGatePos(BlockPos pos) {
        this.entityData.set(GATE_POS, pos != null ? pos.immutable() : BlockPos.ZERO);
    }

    public Direction getDescentDir() {
        return Direction.from2DDataValue(this.entityData.get(DESCENT_DIR));
    }

    public void setDescentDir(Direction dir) {
        Direction safe = (dir != null && dir.getAxis().isHorizontal()) ? dir : Direction.NORTH;
        this.entityData.set(DESCENT_DIR, safe.get2DDataValue());
    }

    public float getStepS() {
        return this.entityData.get(STEP_S);
    }

    public void setStepS(float s) {
        this.entityData.set(STEP_S, s);
    }

    public float getMaxS() {
        return this.entityData.get(MAX_S);
    }

    public void setMaxS(float maxS) {
        this.entityData.set(MAX_S, Math.max(1.0F, maxS));
    }

    public int getTravelDir() {
        return this.entityData.get(TRAVEL_DIR) >= 0 ? 1 : -1;
    }

    public void setTravelDir(int dir) {
        this.entityData.set(TRAVEL_DIR, dir >= 0 ? 1 : -1);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    public Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float partialTick) {
        return Vec3.ZERO;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        this.fallDistance = 0.0F;

        Entity passenger = this.getFirstPassenger();
        if (passenger == null) {
            if (!level().isClientSide) {
                emptyRiderTicks++;
                if (emptyRiderTicks > 3) {
                    this.discard();
                }
            }
            return;
        }
        emptyRiderTicks = 0;
        passenger.fallDistance = 0.0F;

        if (level().isClientSide) {
            return;
        }

        ServerLevel sl = (ServerLevel) level();
        BlockPos gatePos = getGatePos();
        Direction descentDir = getDescentDir();
        double s = getStepS();
        double maxS = getMaxS();
        int travelDir = getTravelDir();

        // Allow rider W (turbo boost) and S (reverse direction smoothly with cooldown)
        if (reverseCooldownTicks > 0) reverseCooldownTicks--;
        double speed = MineRopeRailMath.BASE_SPEED_S_PER_TICK;
        if (passenger instanceof LivingEntity le) {
            if (le.zza > 0.1F) {
                speed *= MineRopeRailMath.TURBO_MULTIPLIER;
            } else if (le.zza < -0.1F && reverseCooldownTicks == 0) {
                travelDir = -travelDir;
                setTravelDir(travelDir);
                reverseCooldownTicks = 10;
            }
        }

        double nextS = Mth.clamp(s + travelDir * speed, 0.0, maxS);
        int checkStep = Mth.clamp((int) Math.round(nextS), 0, (int) Math.ceil(maxS));
        BlockPos ropeCheckPos = MineRopeRailMath.getRopePosForStep(gatePos, descentDir, checkStep);
        if (sl.isLoaded(ropeCheckPos) && !(sl.getBlockState(ropeCheckPos).getBlock() instanceof MineShaftRopeBlock)) {
            dismountSafely(sl, passenger, gatePos, descentDir, s);
            this.discard();
            return;
        }

        setStepS((float) nextS);
        Vec3 targetPos = MineRopeRailMath.computeRideFeetPosition(gatePos, descentDir, nextS);
        this.setPos(targetPos.x, targetPos.y, targetPos.z);
        this.setDeltaMovement(Vec3.ZERO);

        if (this.tickCount % 4 == 0) {
            sl.playSound(null, BlockPos.containing(targetPos.x, targetPos.y + 1.8, targetPos.z),
                    SoundEvents.CHAIN_STEP, SoundSource.PLAYERS, 0.35F, travelDir > 0 ? 1.35F : 1.10F);
            sl.sendParticles(ParticleTypes.END_ROD,
                    targetPos.x, targetPos.y + 1.9, targetPos.z,
                    1, 0.05, 0.05, 0.05, 0.01);
        }

        boolean reachedTop = travelDir < 0 && nextS <= 0.15;
        boolean reachedBottom = travelDir > 0 && nextS >= maxS - 0.10;
        if (reachedTop || reachedBottom) {
            double finalS = reachedTop ? 0.0 : maxS;
            dismountSafely(sl, passenger, gatePos, descentDir, finalS);
            this.discard();
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        double currentS = getStepS();
        BlockPos gatePos = getGatePos();
        Direction descentDir = getDescentDir();
        super.removePassenger(passenger);
        if (!level().isClientSide && level() instanceof ServerLevel sl) {
            placePassengerSafelyOnFloor(sl, passenger, gatePos, descentDir, currentS);
        }
    }

    private void dismountSafely(ServerLevel sl, Entity passenger, BlockPos gatePos, Direction descentDir, double s) {
        setStepS((float) s);
        passenger.stopRiding();
        placePassengerSafelyOnFloor(sl, passenger, gatePos, descentDir, s);
        sl.playSound(null, passenger.blockPosition(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.PLAYERS, 0.65F, 1.25F);
    }

    private static void placePassengerSafelyOnFloor(ServerLevel sl, Entity passenger, BlockPos gatePos, Direction descentDir, double s) {
        if (passenger == null) return;
        passenger.fallDistance = 0.0F;
        passenger.setDeltaMovement(Vec3.ZERO);

        int step = Math.max(0, (int) Math.round(s));
        BlockPos safePos = findStandableStepPos(sl, gatePos, descentDir, step);
        if (safePos == null) {
            Vec3 fallback = MineRopeRailMath.computeRideFeetPosition(gatePos, descentDir, s);
            safePos = BlockPos.containing(fallback);
        }
        double tx = safePos.getX() + 0.5;
        double ty = safePos.equals(gatePos) ? (safePos.getY() + 0.28) : safePos.getY();
        double tz = safePos.getZ() + 0.5;
        if (passenger instanceof ServerPlayer sp) {
            sp.connection.teleport(tx, ty, tz, sp.getYRot(), sp.getXRot());
        } else {
            passenger.setPos(tx, ty, tz);
        }
        passenger.fallDistance = 0.0F;
    }

    private static BlockPos findStandableStepPos(ServerLevel sl, BlockPos gatePos, Direction descentDir, int step) {
        int[] offsets = {0, -1, 1, -2, 2};
        for (int off : offsets) {
            int candidateStep = Math.max(0, step + off);
            BlockPos feet = candidateStep == 0
                    ? gatePos.above(0)
                    : gatePos.relative(descentDir, candidateStep).below(candidateStep).above(1);
            if (!sl.isLoaded(feet)) continue;
            BlockState below = sl.getBlockState(feet.below());
            BlockState atFeet = sl.getBlockState(feet);
            BlockState atHead = sl.getBlockState(feet.above());
            if ((below.blocksMotion() || candidateStep == 0)
                    && !atFeet.blocksMotion()
                    && !atHead.blocksMotion()) {
                return feet;
            }
        }
        return null;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("GateX")) {
            setGatePos(new BlockPos(tag.getInt("GateX"), tag.getInt("GateY"), tag.getInt("GateZ")));
        }
        if (tag.contains("Dir")) {
            setDescentDir(Direction.from2DDataValue(tag.getInt("Dir")));
        }
        setStepS(tag.getFloat("StepS"));
        setMaxS(tag.getFloat("MaxS"));
        setTravelDir(tag.getInt("TravelDir"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        BlockPos gp = getGatePos();
        tag.putInt("GateX", gp.getX());
        tag.putInt("GateY", gp.getY());
        tag.putInt("GateZ", gp.getZ());
        tag.putInt("Dir", getDescentDir().get2DDataValue());
        tag.putFloat("StepS", getStepS());
        tag.putFloat("MaxS", getMaxS());
        tag.putInt("TravelDir", getTravelDir());
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(0.4F, 0.4F);
    }
}
