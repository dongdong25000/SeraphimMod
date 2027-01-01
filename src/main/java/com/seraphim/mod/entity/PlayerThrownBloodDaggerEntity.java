package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 玩家投掷的鲜血匕首：飞行阶段与 BOSS 第二阶段投掷匕首一致；命中/落地后实体化为玩家核心匕首
public class PlayerThrownBloodDaggerEntity extends Entity {
    private static final String OWNER_TAG = "Owner";
    private static final String STORED_TAG = "StoredDagger";

    @Nullable
    private UUID ownerUuid;
    private ItemStack storedDagger = new ItemStack(ModItems.BLOOD_DAGGER.get());
    private boolean frozenWaiting;

    public PlayerThrownBloodDaggerEntity(EntityType<? extends PlayerThrownBloodDaggerEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public PlayerThrownBloodDaggerEntity(ServerLevel level, ServerPlayer owner, Vec3 spawnPos, Vec3 direction,
                                         ItemStack storedDagger) {
        this(ModEntities.PLAYER_THROWN_BLOOD_DAGGER.get(), level);
        this.ownerUuid = owner.getUUID();
        this.storedDagger = storedDagger.copy();
        this.storedDagger.setCount(1);
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(direction.normalize().scale(SeraphimStats.THROWN_DAGGER_SPEED));
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public boolean isOwnedBy(UUID uuid) {
        return this.ownerUuid != null && this.ownerUuid.equals(uuid);
    }

    public ItemStack getStoredDagger() {
        return this.storedDagger.copy();
    }

    // 立即在当前投掷物位置实体化为核心匕首；由召回请求调用
    public boolean materializeNow(ServerLevel level) {
        boolean success = this.materialize(level, this.position(), null);
        if (success) {
            this.discard();
        }
        return success;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        ItemStack stored = this.storedDagger.isEmpty()
                ? new ItemStack(ModItems.BLOOD_DAGGER.get()) : this.storedDagger;
        tag.put(STORED_TAG, stored.save(this.level().registryAccess()));
        tag.putBoolean("FrozenWaiting", this.frozenWaiting);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
        this.storedDagger = tag.contains(STORED_TAG)
                ? ItemStack.parseOptional(this.level().registryAccess(), tag.getCompound(STORED_TAG))
                : new ItemStack(ModItems.BLOOD_DAGGER.get());
        if (this.storedDagger.isEmpty()) {
            this.storedDagger = new ItemStack(ModItems.BLOOD_DAGGER.get());
        }
        this.frozenWaiting = tag.getBoolean("FrozenWaiting");
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ServerPlayer owner = this.resolveOwner(serverLevel);
        if (owner == null) {
            // 投掷者离线：冻结在世界中，上线后自动实体化为核心匕首等待召回
            this.frozenWaiting = true;
            this.setDeltaMovement(Vec3.ZERO);
            this.tickCount = 0;
            return;
        }
        if (!PlayerCoreDaggerManager.isActive(owner, this.getUUID())) {
            this.discard();
            return;
        }
        if (this.frozenWaiting) {
            this.frozenWaiting = false;
            this.materialize(serverLevel, this.position(), null);
            this.discard();
            return;
        }
        if (this.tickCount >= SeraphimStats.THROWN_DAGGER_MAX_LIFETIME_TICKS) {
            this.materialize(serverLevel, this.position(), null);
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
        if (next.y < serverLevel.getMinBuildHeight() - 16.0D) {
            this.materialize(serverLevel, this.position(), null);
            this.discard();
            return;
        }
        this.setPos(next.x, next.y, next.z);
        serverLevel.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                this.getX(), this.getY(), this.getZ(), 2, 0.05D, 0.05D, 0.05D, 0.0D);
    }

    @Nullable
    private ServerPlayer resolveOwner(ServerLevel level) {
        if (this.ownerUuid == null) {
            return null;
        }
        return level.getServer().getPlayerList().getPlayer(this.ownerUuid);
    }

    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (living instanceof PlayerCoreDaggerEntity || living instanceof CoreDaggerEntity) {
            return false;
        }
        if (this.ownerUuid != null && this.ownerUuid.equals(living.getUUID())) {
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

    private static Vec3 safeEntityHitPos(Vec3 hitLocation, Vec3 movement, LivingEntity target) {
        Vec3 back = movement.lengthSqr() > 1.0E-6D ? movement.normalize().scale(0.25D) : Vec3.ZERO;
        Vec3 pos = hitLocation;
        for (int i = 0; i < 8 && target.getBoundingBox().inflate(0.05D).contains(pos); i++) {
            pos = pos.subtract(back);
        }
        return pos;
    }

    private boolean materialize(ServerLevel level, Vec3 pos, @Nullable LivingEntity hitTarget) {
        ServerPlayer owner = this.resolveOwner(level);
        if (owner == null) {
            return false;
        }
        PlayerCoreDaggerEntity dagger = new PlayerCoreDaggerEntity(level, owner, pos, this.storedDagger);
        if (hitTarget != null) {
            dagger.bindAttachedTarget(hitTarget, pos);
        }
        if (level.addFreshEntity(dagger)) {
            PlayerCoreDaggerManager.setActive(owner, dagger.getUUID());
            ModSounds.playAt(level, pos, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
            level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z,
                    24, 0.3D, 0.3D, 0.3D, 0.05D);
            return true;
        }
        dagger.discard();
        return false;
    }
}
