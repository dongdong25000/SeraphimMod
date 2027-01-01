package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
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

// 第二阶段第三次血色斩击投掷出的鲜血匕首：命中生物/方块后在实际命中位置实体化，超时未命中则直接消失
public class ThrownBloodDaggerEntity extends Entity {
    private static final String OWNER_TAG = "Owner";

    @Nullable
    private LivingEntity owner;
    @Nullable
    private UUID ownerUuid;

    public ThrownBloodDaggerEntity(EntityType<? extends ThrownBloodDaggerEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public ThrownBloodDaggerEntity(Level level, LivingEntity owner, Vec3 spawnPos, Vec3 direction, double speed) {
        this(ModEntities.THROWN_BLOOD_DAGGER.get(), level);
        this.owner = owner;
        this.ownerUuid = owner.getUUID();
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(direction.normalize().scale(speed));
    }

    @Nullable
    public LivingEntity getOwnerEntity() {
        return this.owner;
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID(OWNER_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_TAG);
            this.owner = null;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        // 最大飞行时间耗尽：直接消失，不生成实体化匕首，不进入强化状态
        if (this.tickCount >= SeraphimStats.THROWN_DAGGER_MAX_LIFETIME_TICKS) {
            this.discard();
            return;
        }
        LivingEntity resolvedOwner = this.resolveOwner(serverLevel);
        if (this.ownerUuid != null && (resolvedOwner == null || !resolvedOwner.isAlive() || resolvedOwner.isRemoved())) {
            this.discard();
            return;
        }
        Vec3 movement = this.getDeltaMovement();
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            Vec3 spawnPos = safeEntityHitPos(entityHit.getLocation(), movement, living);
            this.materialize(serverLevel, spawnPos, living);
            this.discard();
            return;
        }
        if (hitResult.getType() == HitResult.Type.BLOCK) {
            this.materialize(serverLevel, hitResult.getLocation(), null);
            this.discard();
            return;
        }
        Vec3 next = this.position().add(movement);
        if (next.y < serverLevel.getMinBuildHeight() - 16) {
            this.discard();
            return;
        }
        this.setPos(next.x, next.y, next.z);
        serverLevel.sendParticles(BloodSlashEntity.CRIMSON_DUST, this.getX(), this.getY(), this.getZ(),
                2, 0.05D, 0.05D, 0.05D, 0.0D);
    }

    @Nullable
    private LivingEntity resolveOwner(ServerLevel level) {
        if (this.owner != null && !this.owner.isRemoved()) {
            return this.owner;
        }
        if (this.ownerUuid != null && level.getEntity(this.ownerUuid) instanceof LivingEntity living) {
            this.owner = living;
            return living;
        }
        this.owner = null;
        return null;
    }

    // 命中规则：除自身、目标炽天使、其他炽天使与核心匕首外的存活生物；创造/旁观玩家除外
    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (living == this.owner || living instanceof SeraphimEntity || living instanceof CoreDaggerEntity) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return true;
    }

    // 命中生物时把生成点沿来路回退，保证实体化匕首不会落在目标身体内部
    private static Vec3 safeEntityHitPos(Vec3 hitLocation, Vec3 movement, LivingEntity target) {
        Vec3 back = movement.lengthSqr() > 1.0E-6D ? movement.normalize().scale(0.25D) : Vec3.ZERO;
        Vec3 pos = hitLocation;
        for (int i = 0; i < 8 && target.getBoundingBox().inflate(0.05D).contains(pos); i++) {
            pos = pos.subtract(back);
        }
        return pos;
    }

    private void materialize(ServerLevel level, Vec3 pos, @Nullable LivingEntity hitTarget) {
        if (!(this.owner instanceof SeraphimEntity seraphim)
                || !seraphim.isPhase2() || !seraphim.isAlive() || seraphim.isRemoved()
                || seraphim.isBloodSanctuaryActive()) {
            return;
        }
        CoreDaggerEntity dagger = ModEntities.CORE_DAGGER.get().create(level);
        if (dagger == null) {
            return;
        }
        dagger.bindOwner(seraphim);
        dagger.moveTo(pos.x, pos.y, pos.z, this.getYRot(), 0.0F);
        dagger.setHealth(dagger.getMaxHealth());
        if (hitTarget != null) {
            dagger.bindAttachedTarget(hitTarget, pos);
        }
        if (level.addFreshEntity(dagger)) {
            seraphim.onCoreDaggerMaterialized(dagger);
            ModSounds.playAt(level, pos, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
            level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z,
                    24, 0.3D, 0.3D, 0.3D, 0.05D);
        } else {
            dagger.discard();
        }
    }
}
