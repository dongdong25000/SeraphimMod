package com.seraphim.mod.entity;

import com.seraphim.mod.network.SolarBlindPayload;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class SolarOrbEntity extends Entity implements ItemSupplier {
    private static final String OWNER_TAG = "Owner";

    @Nullable
    private LivingEntity owner;
    @Nullable
    private UUID ownerUuid;
    // 玩家由太阳权杖或玩家太阳精灵发射：始终启用第二阶段爆炸强化，并允许命中炽天使；太阳精灵无敌，玩家光弹会忽略它
    private boolean playerOwned;
    private final Set<Integer> hitEntityIds = new HashSet<>();

    public SolarOrbEntity(EntityType<? extends SolarOrbEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
    }

    public SolarOrbEntity(Level level, LivingEntity owner, Vec3 spawnPos, Vec3 velocity) {
        this(ModEntities.SOLAR_ORB.get(), level);
        this.owner = owner;
        this.ownerUuid = owner.getUUID();
        this.playerOwned = owner instanceof Player;
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(velocity);
    }

    @Override
    public ItemStack getItem() {
        return ItemStack.EMPTY;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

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
        this.playerOwned = tag.getBoolean("PlayerOwned");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        tag.putBoolean("PlayerOwned", this.playerOwned);
    }

    // 第二阶段炽天使、太阳精灵与玩家侧发射的圣光制裁均触发强化爆炸与致盲
    private boolean isPhase2Orb() {
        return this.playerOwned
                || (this.owner instanceof SeraphimEntity seraphim && seraphim.isPhase2())
                || this.owner instanceof SolarSpiritEntity;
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

    // 供太阳精灵识别弹射物原始攻击者
    @Nullable
    public Entity getOwnerEntity() {
        if (this.owner != null && !this.owner.isRemoved()) {
            return this.owner;
        }
        if (this.ownerUuid != null && this.level() instanceof ServerLevel serverLevel
                && serverLevel.getEntity(this.ownerUuid) instanceof LivingEntity living) {
            this.owner = living;
            return living;
        }
        return this.owner;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.resolveOwner(serverLevel);
        if (this.tickCount >= SeraphimStats.SOLAR_ORB_MAX_LIFETIME_TICKS) {
            this.discard();
            return;
        }
        Vec3 movement = this.getDeltaMovement();
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            this.hitEntity(serverLevel, living);
            return;
        }
        if (hitResult.getType() != HitResult.Type.MISS) {
            Vec3 impactPos = hitResult.getLocation();
            boolean enhanced = this.isPhase2Orb();
            this.burst(serverLevel, impactPos);
            if (enhanced) {
                this.smallExplosion(serverLevel, impactPos);
            }
            this.discard();
            return;
        }
        this.setPos(this.getX() + movement.x, this.getY() + movement.y, this.getZ() + movement.z);
        this.spawnTrail(serverLevel);
    }

    // 命中规则：除自身、核心匕首外的存活生物；
    // BOSS 光弹保持原有规则（不伤害任何炽天使/太阳精灵），玩家光弹可命中炽天使但不命中太阳精灵
    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (living == this.owner
                || (this.ownerUuid != null && this.ownerUuid.equals(living.getUUID()))
                || living instanceof CoreDaggerEntity
                || living instanceof PlayerCoreDaggerEntity) {
            return false;
        }
        // 玩家光弹不命中任何太阳精灵：它们无敌，且用于避免玩家精灵的反击光弹打到自己
        if (this.playerOwned && living instanceof SolarSpiritEntity) {
            return false;
        }
        if (!this.playerOwned && (living instanceof SeraphimEntity
                || living instanceof SeraphimPhase3Entity || living instanceof SolarSpiritEntity)) {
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

    private void hitEntity(ServerLevel level, LivingEntity target) {
        this.hitEntityIds.add(target.getId());
        Entity causing = this.owner != null ? this.owner : this;
        DamageSource source = this.damageSources().indirectMagic(this, causing);
        target.hurt(source, (float) SeraphimStats.SOLAR_ORB_DAMAGE);
        // 第三阶段圣光制裁强化：太阳精灵发射的制裁命中存活的敌人时施加原版发光效果
        if (causing instanceof SolarSpiritEntity && target.isAlive()) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                    SeraphimStats.SOLAR_SANCTION_GLOWING_TICKS, 0), causing);
        }
        Vec3 impactPos = target.getBoundingBox().getCenter();
        boolean enhanced = this.isPhase2Orb();
        this.burst(level, impactPos);
        if (enhanced) {
            this.smallExplosion(level, impactPos);
        }
        this.discard();
    }

    // 第二阶段命中强化：受控的小范围爆炸（不调用原版 Explosion，避免不受控的方块破坏与范围伤害）
    private void smallExplosion(ServerLevel level, Vec3 pos) {
        SeraphimBlockUtil.breakSphere(level, pos, SeraphimStats.SOLAR_PHASE2_EXPLOSION_BLOCK_RADIUS);

        level.sendParticles(ParticleTypes.EXPLOSION, pos.x, pos.y, pos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.FLASH, pos.x, pos.y, pos.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 40, 1.0D, 1.0D, 1.0D, 0.12D);
        level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y, pos.z, 30, 1.1D, 1.1D, 1.1D, 0.04D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 24, 0.9D, 0.9D, 0.9D, 0.08D);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y, pos.z, 12, 0.7D, 0.5D, 0.7D, 0.02D);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.0F, 1.25F);

        double playerRadius = SeraphimStats.SOLAR_PHASE2_EXPLOSION_PLAYER_RADIUS;
        double radiusSqr = playerRadius * playerRadius;
        AABB area = new AABB(pos, pos).inflate(playerRadius);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area,
                candidate -> candidate.isAlive() && !candidate.isSpectator() && !candidate.isCreative()
                        && candidate.distanceToSqr(pos) <= radiusSqr)) {
            PacketDistributor.sendToPlayer(player, new SolarBlindPayload(SeraphimStats.SOLAR_PHASE2_BLIND_TICKS));
        }
    }

    private void spawnTrail(ServerLevel level) {
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(), 2, 0.05D, 0.05D, 0.05D, 0.0D);
        level.sendParticles(ParticleTypes.GLOW, this.getX(), this.getY(), this.getZ(), 3, 0.12D, 0.12D, 0.12D, 0.0D);
    }

    private void burst(ServerLevel level, Vec3 pos) {
        ModSounds.playAt(level, pos, ModSounds.SOLAR_IMPACT, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 24, 0.4D, 0.4D, 0.4D, 0.08D);
        level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y, pos.z, 20, 0.5D, 0.5D, 0.5D, 0.02D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y, pos.z, 12, 0.35D, 0.35D, 0.35D, 0.05D);
    }
}
