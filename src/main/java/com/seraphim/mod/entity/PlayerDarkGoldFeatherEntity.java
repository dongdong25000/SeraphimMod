package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 玩家四件套技能「六翼·暗金天羽」专用羽毛：独立实现，直线飞行、不追踪；复用第三阶段羽毛的数值、粒子与渲染几何
public class PlayerDarkGoldFeatherEntity extends Entity {
    private static final String OWNER_TAG = "Owner";
    private static final String DIR_X_TAG = "FlightDirX";
    private static final String DIR_Y_TAG = "FlightDirY";
    private static final String DIR_Z_TAG = "FlightDirZ";

    private static final EntityDataAccessor<Float> DATA_DIR_YAW =
            SynchedEntityData.defineId(PlayerDarkGoldFeatherEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_PITCH =
            SynchedEntityData.defineId(PlayerDarkGoldFeatherEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    private Player owner;
    @Nullable
    private UUID ownerUuid;
    private Vec3 flightDirection = new Vec3(0.0D, 0.0D, 1.0D);
    private float prevDirYaw;
    private float prevDirPitch;

    public PlayerDarkGoldFeatherEntity(EntityType<? extends PlayerDarkGoldFeatherEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public PlayerDarkGoldFeatherEntity(Level level, @Nullable Player owner, Vec3 spawnPos, Vec3 direction) {
        this(ModEntities.PLAYER_DARK_GOLD_FEATHER.get(), level);
        this.owner = owner;
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setInitialDirection(direction);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DIR_YAW, 0.0F);
        builder.define(DATA_DIR_PITCH, 0.0F);
    }

    public float getDirYaw() {
        return this.entityData.get(DATA_DIR_YAW);
    }

    public float getDirPitch() {
        return this.entityData.get(DATA_DIR_PITCH);
    }

    // 客户端渲染用：在上一客户端 tick 与当前同步方向之间插值，避免 20tps 转向阶梯感
    public Vec3 getRenderDirection(float partialTick) {
        float yaw = this.prevDirYaw + Mth.wrapDegrees(this.getDirYaw() - this.prevDirYaw) * partialTick;
        float pitch = this.prevDirPitch + (this.getDirPitch() - this.prevDirPitch) * partialTick;
        return Vec3.directionFromRotation(pitch, yaw);
    }

    private void setInitialDirection(Vec3 direction) {
        Vec3 unit = direction.lengthSqr() > 1.0E-8D
                ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        this.flightDirection = unit;
        this.syncDirection();
        this.setDeltaMovement(unit.scale(SeraphimStats.DARK_GOLD_FEATHERS_SPEED));
    }

    private void syncDirection() {
        Vec3 dir = this.flightDirection;
        double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(dir.y, horizontal));
        this.entityData.set(DATA_DIR_YAW, yaw);
        this.entityData.set(DATA_DIR_PITCH, pitch);
    }

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            this.prevDirYaw = this.getDirYaw();
            this.prevDirPitch = this.getDirPitch();
            super.tick();
            return;
        }
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.tickCount >= SeraphimStats.DARK_GOLD_FEATHERS_LIFETIME_TICKS) {
            this.discard();
            return;
        }
        if (this.resolveOwner(serverLevel) == null) {
            this.discard();
            return;
        }
        Vec3 movement = this.flightDirection.scale(SeraphimStats.DARK_GOLD_FEATHERS_SPEED);
        this.setDeltaMovement(movement);
        Vec3 nextPos = this.position().add(movement);

        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            this.hitEntity(serverLevel, living, entityHit.getLocation());
            return;
        }
        if (hitResult.getType() != HitResult.Type.MISS) {
            this.onImpact(serverLevel, hitResult.getLocation());
            this.discard();
            return;
        }
        if (nextPos.y < serverLevel.getMinBuildHeight() - 16.0D) {
            this.discard();
            return;
        }
        this.setPos(nextPos.x, nextPos.y, nextPos.z);
    }

    @Nullable
    private Player resolveOwner(ServerLevel level) {
        if (this.owner != null && !this.owner.isRemoved() && this.owner.isAlive()) {
            return this.owner;
        }
        if (this.ownerUuid != null
                && level.getEntity(this.ownerUuid) instanceof Player player
                && !player.isRemoved() && player.isAlive()) {
            this.owner = player;
            return player;
        }
        this.owner = null;
        return null;
    }

    // 仅命中存活的活体目标；不命中施法者本人；沿用玩家自身的 canAttack 规则
    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (this.owner != null && living == this.owner) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        return this.owner == null || this.owner.canAttack(living);
    }

    private void hitEntity(ServerLevel level, LivingEntity living, Vec3 impactPos) {
        Entity causing = this.owner != null ? this.owner : this;
        living.hurt(this.damageSources().indirectMagic(this, causing),
                (float) SeraphimStats.DARK_GOLD_FEATHERS_DAMAGE);
        this.onImpact(level, impactPos);
        this.discard();
    }

    private void onImpact(ServerLevel level, Vec3 pos) {
        level.sendParticles(Phase3BreakdownWeaponEntity.DARK_DUST, pos.x, pos.y, pos.z,
                4, 0.16D, 0.16D, 0.16D, 0.02D);
        level.sendParticles(Phase3BreakdownWeaponEntity.GOLD_DUST, pos.x, pos.y, pos.z,
                3, 0.14D, 0.14D, 0.14D, 0.02D);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z,
                1, 0.05D, 0.05D, 0.05D, 0.0D);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        tag.putDouble(DIR_X_TAG, this.flightDirection.x);
        tag.putDouble(DIR_Y_TAG, this.flightDirection.y);
        tag.putDouble(DIR_Z_TAG, this.flightDirection.z);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.owner = null;
        this.ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
        Vec3 savedDir = new Vec3(tag.getDouble(DIR_X_TAG), tag.getDouble(DIR_Y_TAG), tag.getDouble(DIR_Z_TAG));
        if (savedDir.lengthSqr() > 1.0E-8D) {
            this.flightDirection = savedDir.normalize();
            this.syncDirection();
        }
    }
}
