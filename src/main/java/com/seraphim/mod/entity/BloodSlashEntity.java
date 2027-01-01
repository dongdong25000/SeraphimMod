package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class BloodSlashEntity extends Entity {
    public static final DustParticleOptions CRIMSON_DUST =
            new DustParticleOptions(new Vector3f(0.72F, 0.03F, 0.07F), 1.5F);

    private static final String OWNER_TAG = "Owner";
    private static final String ENHANCED_TAG = "Enhanced";
    private static final EntityDataAccessor<Boolean> DATA_ENHANCED =
            SynchedEntityData.defineId(BloodSlashEntity.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private LivingEntity owner;
    @Nullable
    private UUID ownerUuid;
    @Nullable
    private Vec3 startPos;
    private final Set<Integer> hitEntityIds = new HashSet<>();
    private boolean enhanced;
    // 玩家剑气可命中炽天使；BOSS 剑气保持原有规则。存档记录，避免重新加载时丢失归属类型
    private boolean playerOwned;

    public BloodSlashEntity(EntityType<? extends BloodSlashEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public BloodSlashEntity(Level level, LivingEntity owner, Vec3 spawnPos, Vec3 direction, double speed) {
        this(level, owner, spawnPos, direction, speed,
                owner instanceof SeraphimEntity seraphim && seraphim.isPhase2());
    }

    // 玩家使用第二阶段强化剑气时显式传入 enhanced；BOSS 原有 5 参构造行为不变
    public BloodSlashEntity(Level level, LivingEntity owner, Vec3 spawnPos, Vec3 direction, double speed,
                            boolean enhanced) {
        this(ModEntities.BLOOD_SLASH.get(), level);
        this.owner = owner;
        this.ownerUuid = owner.getUUID();
        this.playerOwned = owner instanceof Player;
        this.startPos = spawnPos;
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(direction.normalize().scale(speed));
        double horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        if (horizontal > 1.0E-4D) {
            this.setYRot((float) (Mth.atan2(direction.z, direction.x) * (180.0D / Math.PI)) - 90.0F);
            this.setXRot((float) (-(Mth.atan2(direction.y, horizontal) * (180.0D / Math.PI))));
        }
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        this.enhanced = enhanced;
        this.entityData.set(DATA_ENHANCED, this.enhanced);
        this.refreshDimensions();
    }

    public boolean isEnhanced() {
        return this.enhanced;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        EntityDimensions base = super.getDimensions(pose);
        return this.enhanced ? base.scale((float) SeraphimStats.BLOOD_SLASH_PHASE2_SCALE) : base;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_ENHANCED.equals(key)) {
            this.enhanced = this.entityData.get(DATA_ENHANCED);
            this.refreshDimensions();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ENHANCED, false);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID(OWNER_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_TAG);
            this.owner = null;
            for (Player player : this.level().players()) {
                if (player.getUUID().equals(this.ownerUuid)) {
                    this.owner = player;
                    break;
                }
            }
        }
        if (tag.contains("StartX") && tag.contains("StartY") && tag.contains("StartZ")) {
            this.startPos = new Vec3(tag.getDouble("StartX"), tag.getDouble("StartY"), tag.getDouble("StartZ"));
        }
        if (tag.contains(ENHANCED_TAG)) {
            this.enhanced = tag.getBoolean(ENHANCED_TAG);
            this.entityData.set(DATA_ENHANCED, this.enhanced);
            this.refreshDimensions();
        }
        this.playerOwned = tag.getBoolean("PlayerOwned");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        if (this.startPos != null) {
            tag.putDouble("StartX", this.startPos.x);
            tag.putDouble("StartY", this.startPos.y);
            tag.putDouble("StartZ", this.startPos.z);
        }
        tag.putBoolean(ENHANCED_TAG, this.enhanced);
        tag.putBoolean("PlayerOwned", this.playerOwned);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.tickCount >= SeraphimStats.BLOOD_SLASH_LIFETIME_TICKS) {
            this.discard();
            return;
        }
        Vec3 movement = this.getDeltaMovement();
        Vec3 next = this.position().add(movement);
        // 第二阶段强化：先沿本刻飞行路径破坏符合条件的方块（范围固定有上限），再对更新后的世界做命中判定
        if (this.enhanced) {
            SeraphimBlockUtil.breakAlongSegment(serverLevel, this.position(), next, SeraphimStats.BLOOD_SLASH_PHASE2_BREAK_RADIUS);
        }
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            this.hitEntity(serverLevel, living, entityHit.getLocation());
        } else if (hitResult.getType() == HitResult.Type.BLOCK) {
            this.burst(serverLevel, hitResult.getLocation());
            this.discard();
            return;
        }
        if (this.startPos != null) {
            double maxDist = SeraphimStats.BLOOD_SLASH_MAX_DISTANCE;
            if (next.distanceToSqr(this.startPos) >= maxDist * maxDist) {
                this.discard();
                return;
            }
        }
        this.setPos(next.x, next.y, next.z);
        this.spawnTrail(serverLevel, movement);
    }

    // 命中规则：除自身外，所有存活生物；BOSS 施放的剑气仍不伤害任何炽天使，玩家剑气可命中炽天使
    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        boolean bossOwned = !this.playerOwned;
        if (living instanceof PlayerCoreDaggerEntity) {
            return false;
        }
        if (living == this.owner || (bossOwned && living instanceof SeraphimEntity)) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return !this.hitEntityIds.contains(living.getId());
    }

    // 剑气可穿透多个目标，但同一目标只结算一次伤害
    private void hitEntity(ServerLevel level, LivingEntity target, Vec3 hitPos) {
        if (!this.hitEntityIds.add(target.getId())) {
            return;
        }
        Entity causing = this.owner != null ? this.owner : this;
        DamageSource source = this.damageSources().indirectMagic(this, causing);
        target.hurt(source, (float) SeraphimStats.BLOOD_SLASH_DAMAGE);
        this.burst(level, hitPos);
    }

    private void spawnTrail(ServerLevel level, Vec3 movement) {
        Vec3 right = new Vec3(-movement.z, 0.0D, movement.x);
        if (right.lengthSqr() > 1.0E-6D) {
            right = right.normalize().scale(0.55D);
        }
        Vec3 center = this.position();
        for (double side : new double[]{-1.0D, 0.0D, 1.0D}) {
            Vec3 p = center.add(right.scale(side));
            level.sendParticles(CRIMSON_DUST, p.x, p.y, p.z, 2, 0.08D, 0.12D, 0.08D, 0.0D);
        }
    }

    private void burst(ServerLevel level, Vec3 pos) {
        ModSounds.playAt(level, pos, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
        level.sendParticles(CRIMSON_DUST, pos.x, pos.y, pos.z, 30, 0.45D, 0.45D, 0.45D, 0.08D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 10, 0.35D, 0.35D, 0.35D, 0.05D);
    }
}
