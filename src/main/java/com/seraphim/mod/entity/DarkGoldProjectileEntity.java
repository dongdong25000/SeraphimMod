package com.seraphim.mod.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

// 暗金天羽系列弹射物基类：服务端负责直线/弱追踪飞行、碰撞、伤害与生命周期；客户端只读取同步方向做几何渲染
public abstract class DarkGoldProjectileEntity extends Entity {
    private static final String OWNER_TAG = "Owner";
    private static final String TARGET_TAG = "Target";
    private static final String DIR_X_TAG = "FlightDirX";
    private static final String DIR_Y_TAG = "FlightDirY";
    private static final String DIR_Z_TAG = "FlightDirZ";

    private static final EntityDataAccessor<Float> DATA_DIR_YAW =
            SynchedEntityData.defineId(DarkGoldProjectileEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_DIR_PITCH =
            SynchedEntityData.defineId(DarkGoldProjectileEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    protected SeraphimPhase3Entity owner;
    @Nullable
    private UUID ownerUuid;
    @Nullable
    protected LivingEntity target;
    @Nullable
    private UUID targetUuid;
    protected Vec3 flightDirection = new Vec3(0.0D, 0.0D, 1.0D);
    private int retargetCooldown;
    private final Set<Integer> hitEntityIds = new HashSet<>();
    private float prevDirYaw;
    private float prevDirPitch;

    protected DarkGoldProjectileEntity(EntityType<? extends DarkGoldProjectileEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    protected DarkGoldProjectileEntity(EntityType<? extends DarkGoldProjectileEntity> entityType, Level level,
                                       @Nullable SeraphimPhase3Entity owner, @Nullable UUID ownerUuid,
                                       Vec3 spawnPos, Vec3 direction,
                                       @Nullable LivingEntity target, @Nullable UUID targetUuid) {
        this(entityType, level);
        this.owner = owner;
        this.ownerUuid = owner != null ? owner.getUUID() : ownerUuid;
        this.target = target;
        this.targetUuid = target != null ? target.getUUID() : targetUuid;
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setInitialDirection(direction);
        this.retargetCooldown = 3 + this.random.nextInt(Math.max(1, this.getRetargetIntervalTicks()));
    }

    protected abstract double getFlightSpeed();

    protected abstract double getDamage();

    protected abstract int getMaxLifetimeTicks();

    protected abstract double getMaxTurnDegreesPerTick();

    protected abstract double getMaxTrackingAngleDegrees();

    protected abstract double getMaxTrackRange();

    protected abstract int getRetargetIntervalTicks();

    @Nullable
    public LivingEntity getTrackedTarget() {
        return this.target;
    }

    @Nullable
    public UUID getTrackedTargetUuid() {
        return this.targetUuid;
    }

    @Nullable
    public SeraphimPhase3Entity getOwnerPhase3() {
        return this.owner;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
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

    // 客户端渲染用：在当前同步方向与上一客户端 tick 方向之间做插值，避免 20tps 转向阶梯感
    public Vec3 getRenderDirection(float partialTick) {
        float yaw = this.prevDirYaw + Mth.wrapDegrees(this.getDirYaw() - this.prevDirYaw) * partialTick;
        float pitch = this.prevDirPitch + (this.getDirPitch() - this.prevDirPitch) * partialTick;
        return Vec3.directionFromRotation(pitch, yaw);
    }

    protected void setInitialDirection(Vec3 direction) {
        Vec3 unit = direction.lengthSqr() > 1.0E-8D
                ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        this.flightDirection = unit;
        this.syncDirection();
        this.setDeltaMovement(unit.scale(this.getFlightSpeed()));
    }

    protected void setFlightDirection(Vec3 direction) {
        if (direction.lengthSqr() <= 1.0E-8D) {
            return;
        }
        this.flightDirection = direction.normalize();
        this.syncDirection();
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
        if (this.tickCount >= this.getMaxLifetimeTicks()) {
            this.discard();
            return;
        }
        if (this.resolveOwner(serverLevel) == null) {
            this.discard();
            return;
        }
        this.tickTargeting(serverLevel);
        this.steerTowardTarget();
        Vec3 movement = this.flightDirection.scale(this.getFlightSpeed());
        this.setDeltaMovement(movement);
        Vec3 nextPos = this.position().add(movement);

        if (this.trySpecialTick(serverLevel, nextPos)) {
            return;
        }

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

    // 子类可覆盖：暗金羽毛在此检测与原有匕首雨下落匕首的接触并转化
    protected boolean trySpecialTick(ServerLevel level, Vec3 nextPos) {
        return false;
    }

    @Nullable
    private SeraphimPhase3Entity resolveOwner(ServerLevel level) {
        if (this.owner != null && !this.owner.isRemoved() && this.owner.isAlive()
                && !this.owner.isPhase3DeathActive()) {
            return this.owner;
        }
        if (this.ownerUuid != null
                && level.getEntity(this.ownerUuid) instanceof SeraphimPhase3Entity phase3
                && !phase3.isRemoved() && phase3.isAlive() && !phase3.isPhase3DeathActive()) {
            this.owner = phase3;
            return phase3;
        }
        this.owner = null;
        return null;
    }

    // ===== 弱追踪：仅追踪“拥有原版发光效果且被第三阶段炽天使判定为敌对”的有效目标 =====

    private void tickTargeting(ServerLevel level) {
        if (this.target != null && !DarkGoldTargeting.isTrackableTarget(this.owner, this.target)) {
            this.target = null;
            this.targetUuid = null;
        }
        if (this.target == null && this.targetUuid != null) {
            Entity saved = level.getEntity(this.targetUuid);
            if (saved instanceof LivingEntity living
                    && DarkGoldTargeting.isTrackableTarget(this.owner, living)) {
                this.target = living;
            } else {
                this.targetUuid = null;
            }
        }
        if (this.target == null && --this.retargetCooldown <= 0) {
            this.retargetCooldown = this.getRetargetIntervalTicks();
            this.findTrackingTarget(level);
        }
    }

    private void findTrackingTarget(ServerLevel level) {
        double range = this.getMaxTrackRange();
        AABB searchArea = this.getBoundingBox().inflate(range);
        LivingEntity best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, searchArea,
                living -> DarkGoldTargeting.isTrackableTarget(this.owner, living))) {
            double distSqr = this.distanceToSqr(candidate);
            if (distSqr < bestDistSqr) {
                best = candidate;
                bestDistSqr = distSqr;
            }
        }
        if (best != null) {
            this.target = best;
            this.targetUuid = best.getUUID();
        }
    }

    private void steerTowardTarget() {
        LivingEntity currentTarget = this.target;
        if (currentTarget == null || !currentTarget.isAlive() || !currentTarget.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)) {
            return;
        }
        Vec3 aimPoint = currentTarget.position().add(0.0D, currentTarget.getBbHeight() * 0.5D, 0.0D);
        Vec3 toTarget = aimPoint.subtract(this.position());
        double distSqr = toTarget.lengthSqr();
        double maxRange = this.getMaxTrackRange();
        if (distSqr > maxRange * maxRange || distSqr < 0.04D) {
            return;
        }
        Vec3 desired = toTarget.normalize();
        double dot = Mth.clamp(this.flightDirection.dot(desired), -1.0D, 1.0D);
        double angle = Math.acos(dot);
        if (angle > Math.toRadians(this.getMaxTrackingAngleDegrees())) {
            // 目标偏角过大时不强行急转，保持原方向
            return;
        }
        double maxTurn = Math.toRadians(this.getMaxTurnDegreesPerTick());
        if (angle <= 1.0E-5D || maxTurn <= 0.0D) {
            return;
        }
        double blend = Math.min(1.0D, maxTurn / angle);
        Vec3 newDir = this.flightDirection.scale(1.0D - blend).add(desired.scale(blend));
        if (newDir.lengthSqr() > 1.0E-8D) {
            this.setFlightDirection(newDir);
        }
    }

    // ===== 命中与伤害：仅伤害被第三阶段炽天使判定为敌对且可攻击的目标，单发只结算一次 =====

    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (!DarkGoldTargeting.isHostileTarget(this.owner, living)) {
            return false;
        }
        return !this.hitEntityIds.contains(living.getId());
    }

    private void hitEntity(ServerLevel level, LivingEntity living, Vec3 impactPos) {
        if (this.hitEntityIds.add(living.getId())) {
            Entity causing = this.owner != null ? this.owner : this;
            DamageSource source = this.damageSources().indirectMagic(this, causing);
            living.hurt(source, (float) this.getDamage());
        }
        this.onImpact(level, impactPos);
        this.discard();
    }

    protected void onImpact(ServerLevel level, Vec3 pos) {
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
        if (this.targetUuid != null) {
            tag.putUUID(TARGET_TAG, this.targetUuid);
        }
        tag.putDouble(DIR_X_TAG, this.flightDirection.x);
        tag.putDouble(DIR_Y_TAG, this.flightDirection.y);
        tag.putDouble(DIR_Z_TAG, this.flightDirection.z);
        tag.putInt("RetargetCooldown", this.retargetCooldown);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.owner = null;
        this.ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
        this.target = null;
        this.targetUuid = tag.hasUUID(TARGET_TAG) ? tag.getUUID(TARGET_TAG) : null;
        Vec3 savedDir = new Vec3(tag.getDouble(DIR_X_TAG), tag.getDouble(DIR_Y_TAG), tag.getDouble(DIR_Z_TAG));
        if (savedDir.lengthSqr() > 1.0E-8D) {
            this.flightDirection = savedDir.normalize();
            this.syncDirection();
        }
        this.retargetCooldown = tag.getInt("RetargetCooldown");
        this.hitEntityIds.clear();
    }
}
