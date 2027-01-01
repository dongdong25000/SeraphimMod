package com.seraphim.mod.entity;

import com.seraphim.mod.temple.TempleSealType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// 神殿底座/机关上静止展示的圣印模型实体：不旋转、不浮动，仅携带对应圣印物品用于原版 3D 物品模型渲染
public class TempleSealDisplayEntity extends Entity {
    private static final EntityDataAccessor<Integer> DATA_SEAL_TYPE =
            SynchedEntityData.defineId(TempleSealDisplayEntity.class, EntityDataSerializers.INT);

    public TempleSealDisplayEntity(EntityType<? extends TempleSealDisplayEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    public TempleSealDisplayEntity(Level level, EntityType<? extends TempleSealDisplayEntity> type, TempleSealType sealType) {
        this(type, level);
        this.entityData.set(DATA_SEAL_TYPE, sealType.ordinal());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SEAL_TYPE, 0);
    }

    public TempleSealType getSealType() {
        return TempleSealType.byIndex(this.entityData.get(DATA_SEAL_TYPE));
    }

    public void setSealType(TempleSealType sealType) {
        this.entityData.set(DATA_SEAL_TYPE, sealType.ordinal());
    }

    public ItemStack getDisplayStack() {
        return new ItemStack(com.seraphim.mod.registry.ModItems.sealItem(this.getSealType()));
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0D * 128.0D;
    }

    @Override
    public void tick() {
        super.tick();
        this.setDeltaMovement(0.0D, 0.0D, 0.0D);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.entityData.set(DATA_SEAL_TYPE, tag.getInt("SealType"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("SealType", this.entityData.get(DATA_SEAL_TYPE));
    }
}
