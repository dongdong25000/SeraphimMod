package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.entity.SolarOrbEntity;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class SeraphimSolarSkillGoal extends SeraphimSkillGoal {
    public SeraphimSolarSkillGoal(SeraphimEntity mob) {
        super(mob);
    }

    @Override
    protected SeraphimSkillScheduler.Skill getSkill() {
        return SeraphimSkillScheduler.Skill.SOLAR_JUDGMENT;
    }

    @Override
    protected double getMinRange() {
        return SeraphimStats.SOLAR_SKILL_MIN_RANGE;
    }

    @Override
    protected double getMaxRange() {
        return SeraphimStats.SOLAR_SKILL_MAX_RANGE;
    }

    private boolean isEnhancedPhase2() {
        return this.mob.isPhase2() && this.mob.isBloodSanctuaryActive();
    }

    @Override
    protected int getChargeTicks() {
        // 强化状态在第二阶段基准上再减半（30 -> 15 -> 7），始终从原始常量计算，不叠加
        int base = SeraphimStats.SOLAR_CHARGE_TICKS;
        if (this.isEnhancedPhase2()) {
            return Math.max(1, base / 4);
        }
        return this.mob.isPhase2() ? base / 2 : base;
    }

    @Override
    protected int getReleaseLockTicks() {
        // 强化状态后摇同样在第二阶段基准上再减半（12 -> 6 -> 3）
        int base = SeraphimStats.SOLAR_RELEASE_LOCK_TICKS;
        if (this.isEnhancedPhase2()) {
            return Math.max(1, base / 4);
        }
        return this.mob.isPhase2() ? base / 2 : base;
    }

    @Override
    protected int getCooldownTicks() {
        // 强化状态：在第二阶段原有间隔基础上再缩短至 50%；始终基于原始常量计算，不叠加倍率
        int base = SeraphimStats.SOLAR_SKILL_COOLDOWN_TICKS;
        return this.isEnhancedPhase2() ? base / 2 : base;
    }

    @Override
    protected int getRetryTicks() {
        return SeraphimStats.SOLAR_SKILL_RETRY_TICKS;
    }

    @Override
    protected void startChargeAnimation() {
        this.mob.playSolarChargeAnimation();
    }

    @Override
    protected void startReleaseAnimation() {
        this.mob.playSolarReleaseAnimation();
    }

    // 约在举起的太阳权杖附近的发射点：看向目标方向前方偏移 + 相对眼高上移
    private Vec3 scepterPosition(LivingEntity target) {
        Vec3 forward = new Vec3(target.getX() - this.mob.getX(), 0.0D, target.getZ() - this.mob.getZ());
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = this.mob.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        }
        forward = forward.normalize();
        return this.mob.getEyePosition()
                .add(forward.scale(SeraphimStats.SOLAR_ORB_SPAWN_FORWARD))
                .add(0.0D, SeraphimStats.SOLAR_ORB_SPAWN_UP, 0.0D);
    }

    @Override
    protected void onChargeStart(ServerLevel level) {
        ModSounds.playAt(level, this.mob, ModSounds.SOLAR_CHARGE, 1.0F, 1.0F);
    }

    @Override
    protected void onRelease(ServerLevel level, LivingEntity target) {
        ModSounds.playAt(level, this.mob, ModSounds.SOLAR_RELEASE, 1.0F, 1.0F);
    }

    @Override
    protected void spawnChargeParticles(ServerLevel level, LivingEntity target) {
        Vec3 pos = this.scepterPosition(target);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 2, 0.35D, 0.35D, 0.35D, 0.02D);
        level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y, pos.z, 3, 0.4D, 0.4D, 0.4D, 0.0D);
    }

    @Override
    protected void launchAttack(ServerLevel level, LivingEntity target) {
        Vec3 origin = this.scepterPosition(target);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = this.mob.getLookAngle();
        }
        direction = direction.normalize();
        SolarOrbEntity orb = new SolarOrbEntity(level, this.mob, origin,
                direction.scale(SeraphimStats.SOLAR_ORB_SPEED));
        level.addFreshEntity(orb);
    }
}
