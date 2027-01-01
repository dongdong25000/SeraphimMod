package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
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
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

// 刀雨投影：由核心匕首、BOSS 第三阶段被动刀雨或玩家鲜血匕首徽章召唤；纯垂直下落，命中生物结算一次伤害后消失，命中方块消失。
// 不具备实体化、附着跟随、召唤刀雨、核心属性或结束强化状态的能力，不显示名称
public class DaggerProjectionEntity extends Entity {
    private static final String OWNER_TAG = "Owner";

    @Nullable
    private LivingEntity owner;
    @Nullable
    private UUID ownerUuid;
    // 玩家刀雨可命中炽天使，但双方刀雨都忽略太阳精灵；BOSS/核心匕首刀雨保持原有规则。存档记录，避免重新加载时丢失归属类型
    private boolean playerOwned;
    // 标记这枚刀雨由鲜血匕首徽章生成，用于限制单个玩家同时存活的徽章刀雨投影总数（避免背包塞满开启徽章时实体爆炸）
    private boolean badgeRain;
    private final Set<Integer> hitEntityIds = new HashSet<>();

    public DaggerProjectionEntity(EntityType<? extends DaggerProjectionEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public DaggerProjectionEntity(Level level, @Nullable LivingEntity owner, Vec3 spawnPos, Vec3 velocity) {
        this(level, owner, spawnPos, velocity, false);
    }

    public DaggerProjectionEntity(Level level, @Nullable LivingEntity owner, Vec3 spawnPos, Vec3 velocity,
                                  boolean badgeRain) {
        this(ModEntities.DAGGER_PROJECTION.get(), level);
        this.owner = owner;
        this.ownerUuid = owner != null ? owner.getUUID() : null;
        this.playerOwned = owner instanceof Player;
        this.badgeRain = badgeRain;
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(velocity);
    }

    public boolean isBadgeRain() {
        return this.badgeRain;
    }

    // 默认 Entity 渲染距离仅为包围盒尺寸 × 64（本实体 0.4 → 25.6 格），而刀雨区为 20×20、上方 20 格：
    // 静止时四角距摄像机已约 23 格，玩家移动/飞行时较早批次拖在身后，远端角一旦超过 25.6 格就会被整片剔除，
    // 表现为雨区一直缺一个角。放宽到 128 格，保证整片刀雨跟随玩家移动时仍完整渲染。
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0D * 128.0D;
    }

    // 归属者按 UUID 判断：玩家下线重连或区块卸载重载后 owner 引用可能为空，但 ownerUuid 仍保留
    public boolean isOwnedBy(UUID uuid) {
        return uuid != null && uuid.equals(this.ownerUuid);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        tag.putBoolean("PlayerOwned", this.playerOwned);
        tag.putBoolean("BadgeRain", this.badgeRain);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID(OWNER_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_TAG);
            this.owner = null;
        }
        this.playerOwned = tag.getBoolean("PlayerOwned");
        this.badgeRain = tag.getBoolean("BadgeRain");
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.tickCount >= SeraphimStats.BLOOD_RAIN_DAGGER_LIFETIME_TICKS) {
            this.discard();
            return;
        }
        this.resolveOwner(serverLevel);
        Vec3 movement = this.getDeltaMovement();
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            if (this.hitEntityIds.add(living.getId())) {
                Entity causing = this.owner != null ? this.owner : this;
                DamageSource source = this.damageSources().indirectMagic(this, causing);
                living.hurt(source, (float) SeraphimStats.BLOOD_SLASH_DAMAGE);
            }
            this.burst(serverLevel, entityHit.getLocation());
            this.discard();
            return;
        }
        if (hitResult.getType() == HitResult.Type.BLOCK) {
            this.burst(serverLevel, hitResult.getLocation());
            this.discard();
            return;
        }
        Vec3 next = this.position().add(movement);
        if (next.y < serverLevel.getMinBuildHeight() - 16) {
            this.discard();
            return;
        }
        this.setPos(next.x, next.y, next.z);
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

    // 命中规则：双方刀雨都不伤害核心匕首/太阳精灵；BOSS 刀雨不伤害任何炽天使，玩家刀雨可命中炽天使，但不伤害施放者本人
    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        boolean bossOwned = !this.playerOwned;
        if (living instanceof CoreDaggerEntity || living instanceof PlayerCoreDaggerEntity
                || living instanceof SolarSpiritEntity) {
            return false;
        }
        if (bossOwned && (living instanceof SeraphimEntity
                || living instanceof SeraphimPhase3Entity)) {
            return false;
        }
        if (living == this.owner || (this.ownerUuid != null && this.ownerUuid.equals(living.getUUID()))) {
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

    private void burst(ServerLevel level, Vec3 pos) {
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z,
                10, 0.28D, 0.28D, 0.28D, 0.04D);
    }
}
