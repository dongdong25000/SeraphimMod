package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

// 三首协同审判命中后的头颅专属反馈实体：类型决定金环 / 白十字 / 红环，位置固定在命中触发的头颅处
public class HeadFeedbackEntity extends Entity {
    public static final int TYPE_GOLD = 0;
    public static final int TYPE_WHITE = 1;
    public static final int TYPE_CRIMSON = 2;

    private static final EntityDataAccessor<Integer> DATA_TYPE =
            SynchedEntityData.defineId(HeadFeedbackEntity.class, EntityDataSerializers.INT);

    public HeadFeedbackEntity(EntityType<? extends HeadFeedbackEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    public static HeadFeedbackEntity spawn(ServerLevel level, SeraphimEntity owner, int beamType) {
        HeadFeedbackEntity feedback = new HeadFeedbackEntity(ModEntities.HEAD_FEEDBACK.get(), level);
        feedback.setBeamType(beamType);
        int head = switch (beamType) {
            case TYPE_GOLD -> SeraphimHeadPositions.HEAD_LEFT;
            case TYPE_CRIMSON -> SeraphimHeadPositions.HEAD_RIGHT;
            default -> SeraphimHeadPositions.HEAD_CENTER;
        };
        feedback.setPos(SeraphimHeadPositions.get(owner, head));
        level.addFreshEntity(feedback);
        return feedback;
    }

    public int getBeamType() {
        return this.entityData.get(DATA_TYPE);
    }

    private void setBeamType(int type) {
        this.entityData.set(DATA_TYPE, type);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_TYPE, TYPE_GOLD);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (this.level() instanceof ServerLevel && this.tickCount >= SeraphimStats.TRI_HEAD_FEEDBACK_LIFETIME_TICKS) {
            this.discard();
        }
    }
}
