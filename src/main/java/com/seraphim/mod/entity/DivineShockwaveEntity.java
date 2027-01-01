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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

// 神圣冲击波视觉/判定实体：PHASE_CHARGE 为蓄力地面光环（纯视觉），PHASE_BURST 为释放扩散冲击波并一次性结算范围伤害
public class DivineShockwaveEntity extends Entity {
    public static final int PHASE_CHARGE = 0;
    public static final int PHASE_BURST = 1;

    public static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.45F), 1.6F);
    public static final DustParticleOptions WHITE_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.98F, 0.92F), 1.4F);

    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(DivineShockwaveEntity.class, EntityDataSerializers.INT);

    public DivineShockwaveEntity(EntityType<? extends DivineShockwaveEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    public static DivineShockwaveEntity spawnChargeHalo(ServerLevel level, SeraphimEntity owner) {
        DivineShockwaveEntity halo = new DivineShockwaveEntity(ModEntities.DIVINE_SHOCKWAVE.get(), level);
        halo.setPhase(PHASE_CHARGE);
        halo.setPos(owner.getX(), owner.getY() + 0.05D, owner.getZ());
        level.addFreshEntity(halo);
        return halo;
    }

    public static DivineShockwaveEntity spawnBurst(ServerLevel level, SeraphimEntity owner) {
        DivineShockwaveEntity wave = new DivineShockwaveEntity(ModEntities.DIVINE_SHOCKWAVE.get(), level);
        wave.setPhase(PHASE_BURST);
        wave.setPos(owner.getX(), owner.getY() + 0.05D, owner.getZ());
        wave.applyBurstDamage(level, owner);
        level.addFreshEntity(wave);
        return wave;
    }

    // 第三阶段「狮首·神威战吼」复用同款冲击波视觉：仅生成视觉实体，不结算任何伤害
    public static DivineShockwaveEntity spawnVisualHalo(ServerLevel level, Entity owner) {
        DivineShockwaveEntity halo = new DivineShockwaveEntity(ModEntities.DIVINE_SHOCKWAVE.get(), level);
        halo.setPhase(PHASE_CHARGE);
        halo.setPos(owner.getX(), owner.getY() + 0.05D, owner.getZ());
        level.addFreshEntity(halo);
        return halo;
    }

    public static DivineShockwaveEntity spawnVisualBurst(ServerLevel level, Entity owner, double x, double y, double z) {
        DivineShockwaveEntity wave = new DivineShockwaveEntity(ModEntities.DIVINE_SHOCKWAVE.get(), level);
        wave.setPhase(PHASE_BURST);
        wave.setPos(x, y, z);
        level.addFreshEntity(wave);
        return wave;
    }

    public int getPhase() {
        return this.entityData.get(DATA_PHASE);
    }

    private void setPhase(int phase) {
        this.entityData.set(DATA_PHASE, phase);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PHASE, PHASE_CHARGE);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel)) {
            return;
        }
        int lifetime = this.getPhase() == PHASE_BURST
                ? SeraphimStats.DIVINE_SHOCKWAVE_BURST_LIFETIME_TICKS
                : SeraphimStats.DIVINE_SHOCKWAVE_HALO_LIFETIME_TICKS;
        if (this.tickCount >= lifetime) {
            this.discard();
        }
    }

    private void applyBurstDamage(ServerLevel level, SeraphimEntity owner) {
        double radius = SeraphimStats.DIVINE_SHOCKWAVE_RADIUS;
        double radiusSqr = radius * radius;
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                owner.getBoundingBox().inflate(radius),
                candidate -> isValidWaveTarget(owner, candidate, radiusSqr));
        DamageSource source = this.damageSources().indirectMagic(this, owner);
        for (LivingEntity target : targets) {
            boolean hurt = target.hurt(source, (float) SeraphimStats.DIVINE_SHOCKWAVE_DAMAGE);
            if (!hurt) {
                continue;
            }
            double dx = owner.getX() - target.getX();
            double dz = owner.getZ() - target.getZ();
            if (dx * dx + dz * dz < 1.0E-4D) {
                dx = 0.0D;
                dz = 1.0D;
            }
            target.knockback(SeraphimStats.DIVINE_SHOCKWAVE_KNOCKBACK, dx, dz);
            if (owner.isPhase2()) {
                target.addEffect(new MobEffectInstance(MobEffects.LEVITATION,
                        SeraphimStats.DIVINE_SHOCKWAVE_PHASE2_LEVITATION_TICKS,
                        SeraphimStats.DIVINE_SHOCKWAVE_PHASE2_LEVITATION_AMPLIFIER), owner);
            }
            ModSounds.playAt(level, target, ModSounds.DIVINE_IMPACT, 1.0F, 1.0F);
            if (target.onGround()) {
                Vec3 motion = target.getDeltaMovement();
                target.setDeltaMovement(motion.x, motion.y + SeraphimStats.DIVINE_SHOCKWAVE_LAUNCH_UP, motion.z);
            }
            level.sendParticles(GOLD_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    14, 0.4D, 0.4D, 0.4D, 0.06D);
            level.sendParticles(WHITE_DUST, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    10, 0.35D, 0.35D, 0.35D, 0.04D);
            level.sendParticles(ParticleTypes.END_ROD, target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    8, 0.3D, 0.3D, 0.3D, 0.03D);
        }
    }

    // 命中规则：除自身与其他炽天使外，所有存活生物；创造/旁观模式玩家除外
    private static boolean isValidWaveTarget(SeraphimEntity owner, LivingEntity candidate, double radiusSqr) {
        if (candidate == owner || candidate instanceof SeraphimEntity) {
            return false;
        }
        if (!candidate.isAlive() || candidate.isSpectator()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return candidate.distanceToSqr(owner) <= radiusSqr;
    }
}
