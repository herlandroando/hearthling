package com.greenmine.hearthling.settlement;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * Tracks a placed Bright Torch outpost that extends Bright Aura by 24 blocks XZ (±12 Y)
 * and burns fuel/HP slowly until extinguished or refueled with Coal/Charcoal.
 */
public final class BrightTorchRecord {
    public static final int DEFAULT_MAX_HP = 40;
    public static final int DEFAULT_RADIUS = 24;
    public static final int DEFAULT_Y_RADIUS = 12;

    private final UUID id;
    private final String dimension;
    private final BlockPos pos;
    private float hp;
    private final float maxHp;
    private final int radius;

    public BrightTorchRecord(UUID id, String dimension, BlockPos pos, float hp, float maxHp, int radius) {
        this.id = id != null ? id : UUID.randomUUID();
        this.dimension = dimension != null ? dimension : "minecraft:overworld";
        this.pos = pos != null ? pos.immutable() : BlockPos.ZERO;
        this.maxHp = Math.max(1.0f, maxHp);
        this.hp = Math.max(0.0f, Math.min(this.maxHp, hp));
        this.radius = Math.max(4, radius);
    }

    public static BrightTorchRecord createNew(String dimension, BlockPos pos) {
        return new BrightTorchRecord(UUID.randomUUID(), dimension, pos, DEFAULT_MAX_HP, DEFAULT_MAX_HP, DEFAULT_RADIUS);
    }

    public UUID getId() { return id; }
    public String getDimension() { return dimension; }
    public BlockPos getPos() { return pos; }
    public float getHp() { return hp; }
    public void setHp(float hp) {
        this.hp = Math.max(0.0f, Math.min(this.maxHp, hp));
    }
    public float getMaxHp() { return maxHp; }
    public int getRadius() { return radius; }

    /**
     * Effective horizontal Bright Aura radius shrinks as remaining HP drops below 50% and 25%.
     */
    public int getEffectiveRadius() {
        if (isDestroyed()) return 0;
        float ratio = hp / maxHp;
        if (ratio > 0.50f) return radius;
        if (ratio > 0.25f) return Math.max(8, (radius * 2) / 3);
        return Math.max(6, radius / 2);
    }

    public int getEffectiveYRadius() {
        return isDestroyed() ? 0 : DEFAULT_Y_RADIUS;
    }

    public boolean damage(float amount) {
        if (amount <= 0.0f) return false;
        this.hp = Math.max(0.0f, this.hp - amount);
        return this.hp <= 0.0f;
    }

    public void heal(float amount) {
        if (amount <= 0.0f) return;
        this.hp = Math.min(this.maxHp, this.hp + amount);
    }

    public boolean isDestroyed() {
        return this.hp <= 0.0f;
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Dim", dimension);
        tag.putInt("X", pos.getX());
        tag.putInt("Y", pos.getY());
        tag.putInt("Z", pos.getZ());
        tag.putFloat("Hp", hp);
        tag.putFloat("MaxHp", maxHp);
        tag.putInt("Radius", radius);
        return tag;
    }

    public static BrightTorchRecord fromNbt(CompoundTag tag) {
        UUID id = tag.hasUUID("Id") ? tag.getUUID("Id") : UUID.randomUUID();
        String dim = tag.contains("Dim") ? tag.getString("Dim") : "minecraft:overworld";
        BlockPos pos = new BlockPos(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"));
        float maxHp = tag.contains("MaxHp") ? tag.getFloat("MaxHp") : DEFAULT_MAX_HP;
        float hp = tag.contains("Hp") ? tag.getFloat("Hp") : maxHp;
        int radius = tag.contains("Radius") ? tag.getInt("Radius") : DEFAULT_RADIUS;
        return new BrightTorchRecord(id, dim, pos, hp, maxHp, radius);
    }
}
