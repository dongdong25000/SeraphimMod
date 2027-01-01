package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 核心匕首：第二阶段第三次血色斩击投出并实体化的唯一核心，无 AI、不可推动；
// 命中生物后按相对偏移附着跟随（仅服务端计算位置并同步），每秒以自身位置为中心召唤刀雨投影；
// 可被玩家及其他有效攻击生物摧毁，被摧毁后结束对应炽天使的强化状态
public class CoreDaggerEntity extends Mob {
    private static final String OWNER_TAG = "SeraphimOwner";
    private static final String TARGET_TAG = "AttachTarget";
    private static final String OFFSET_TAG = "AttachOffset";
    private static final String DETACHED_TAG = "AttachDetached";
    private static final String RAIN_TICKS_TAG = "RainTicks";
    private static final Component DISPLAY_NAME = Component.literal("核心匕首");

    @Nullable
    private SeraphimEntity owner;
    @Nullable
    private UUID ownerUuid;
    private boolean ownerNotified;

    @Nullable
    private UUID attachedTargetUuid;
    private Vec3 attachOffset = Vec3.ZERO;
    private boolean attachmentDetached;
    private int rainTicks;

    public CoreDaggerEntity(EntityType<? extends CoreDaggerEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.applyCoreName();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, SeraphimStats.CORE_DAGGER_MAX_HEALTH)
                .add(Attributes.ARMOR, SeraphimStats.CORE_DAGGER_ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, SeraphimStats.CORE_DAGGER_ARMOR_TOUGHNESS)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    private void applyCoreName() {
        this.setCustomName(DISPLAY_NAME);
        this.setCustomNameVisible(true);
    }

    public void bindOwner(SeraphimEntity owner) {
        this.owner = owner;
        this.ownerUuid = owner.getUUID();
    }

    // 命中生物时记录目标 UUID 与相对目标脚底的位置偏移；实际位置更新完全由服务端 tick 完成并自动同步客户端
    public void bindAttachedTarget(LivingEntity target, Vec3 materializePos) {
        this.attachedTargetUuid = target.getUUID();
        this.attachOffset = materializePos.subtract(target.position());
        this.attachmentDetached = false;
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        if (this.attachedTargetUuid != null) {
            tag.putUUID(TARGET_TAG, this.attachedTargetUuid);
            tag.putDouble(OFFSET_TAG + "X", this.attachOffset.x);
            tag.putDouble(OFFSET_TAG + "Y", this.attachOffset.y);
            tag.putDouble(OFFSET_TAG + "Z", this.attachOffset.z);
        }
        tag.putBoolean(DETACHED_TAG, this.attachmentDetached);
        tag.putInt(RAIN_TICKS_TAG, this.rainTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(OWNER_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_TAG);
            this.owner = null;
        }
        if (tag.hasUUID(TARGET_TAG)) {
            this.attachedTargetUuid = tag.getUUID(TARGET_TAG);
            this.attachOffset = new Vec3(tag.getDouble(OFFSET_TAG + "X"),
                    tag.getDouble(OFFSET_TAG + "Y"), tag.getDouble(OFFSET_TAG + "Z"));
        } else {
            this.attachedTargetUuid = null;
            this.attachOffset = Vec3.ZERO;
        }
        this.attachmentDetached = tag.getBoolean(DETACHED_TAG) || this.attachedTargetUuid == null;
        this.rainTicks = tag.getInt(RAIN_TICKS_TAG);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.applyCoreName();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.setDeltaMovement(Vec3.ZERO);
        SeraphimEntity resolved = this.resolveOwner(serverLevel);
        this.owner = resolved;
        // 仅当仍与创建它的炽天使保持绑定关系时保留；否则视为无主/过期实体清理
        if (this.ownerUuid == null || resolved == null || resolved.isRemoved() || !resolved.isAlive()
                || !resolved.isBoundCoreDagger(this)) {
            this.ownerNotified = true;
            this.discard();
            return;
        }
        this.tickAttachment(serverLevel);
        this.tickRain(serverLevel);
    }

    private void tickAttachment(ServerLevel level) {
        if (this.attachmentDetached || this.attachedTargetUuid == null) {
            return;
        }
        Entity target = level.getEntity(this.attachedTargetUuid);
        if (target == null) {
            // 目标暂时卸载/跨维度不可用：保持最后位置等待，不判定死亡、不删除
            return;
        }
        if (!(target instanceof LivingEntity living) || !living.isAlive()) {
            // 目标死亡：解除附着，停留在最后有效位置，继续存在并继续召唤刀雨
            this.attachmentDetached = true;
            return;
        }
        Vec3 pos = living.position().add(this.attachOffset);
        this.setPos(pos.x, pos.y, pos.z);
    }

    private void tickRain(ServerLevel level) {
        if (++this.rainTicks >= SeraphimStats.BLOOD_SANCTUARY_RAIN_INTERVAL_TICKS) {
            this.rainTicks = 0;
            this.summonDaggerRain(level);
        }
    }

    // 以核心匕首当前同步位置为中心：上方 10 格、水平 10×10 区域内随机 5～8 把匕首投影垂直下落
    private void summonDaggerRain(ServerLevel level) {
        int count = SeraphimStats.BLOOD_SANCTUARY_RAIN_MIN_COUNT
                + this.random.nextInt(SeraphimStats.BLOOD_SANCTUARY_RAIN_MAX_COUNT
                - SeraphimStats.BLOOD_SANCTUARY_RAIN_MIN_COUNT + 1);
        double halfExtent = SeraphimStats.BLOOD_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int i = 0; i < count; i++) {
            double offsetX = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            double offsetZ = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            Vec3 spawnPos = new Vec3(this.getX() + offsetX,
                    this.getY() + SeraphimStats.BLOOD_RAIN_HEIGHT_OFFSET,
                    this.getZ() + offsetZ);
            DaggerProjectionEntity projection = new DaggerProjectionEntity(level, this, spawnPos,
                    new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D));
            level.addFreshEntity(projection);
        }
    }

    @Nullable
    private SeraphimEntity resolveOwner(ServerLevel level) {
        if (this.owner != null && !this.owner.isRemoved()) {
            return this.owner;
        }
        if (this.ownerUuid != null && level.getEntity(this.ownerUuid) instanceof SeraphimEntity seraphim) {
            this.owner = seraphim;
            return seraphim;
        }
        this.owner = null;
        return null;
    }

    // 仅允许玩家或其他有效攻击生物（及其投射物）造成伤害；
    // 环境伤害、炽天使及其技能投射物、其他核心匕首均无效
    private boolean isDamageableBy(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof SeraphimEntity || direct instanceof DaggerProjectionEntity
                || direct instanceof ThrownBloodDaggerEntity || direct instanceof CoreDaggerEntity) {
            return false;
        }
        if (direct instanceof Projectile projectile && projectile.getOwner() instanceof SeraphimEntity) {
            return false;
        }
        Entity causing = source.getEntity();
        if (causing == null && direct instanceof Projectile projectile) {
            causing = projectile.getOwner();
        }
        if (!(causing instanceof LivingEntity)) {
            return false;
        }
        return !(causing instanceof SeraphimEntity) && !(causing instanceof CoreDaggerEntity);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !this.isDamageableBy(source) || super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.isDamageableBy(source)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        this.notifyOwnerRemoved();
        if (this.level() instanceof ServerLevel serverLevel) {
            ModSounds.playAt(serverLevel, this, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
            serverLevel.sendParticles(BloodSlashEntity.CRIMSON_DUST, this.getX(), this.getY() + 0.7D, this.getZ(),
                    24, 0.35D, 0.45D, 0.35D, 0.05D);
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        this.notifyOwnerRemoved();
        super.remove(reason);
    }

    // 幂等通知：多次死亡/移除回调只结束对应炽天使的一次强化状态
    private void notifyOwnerRemoved() {
        if (this.ownerNotified) {
            return;
        }
        this.ownerNotified = true;
        if (this.level() instanceof ServerLevel && this.owner != null) {
            this.owner.onCoreDaggerRemoved(this);
        }
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public void travel(Vec3 travelVector) {
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }
}
