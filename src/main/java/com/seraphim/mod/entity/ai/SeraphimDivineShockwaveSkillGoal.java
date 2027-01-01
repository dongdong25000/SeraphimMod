package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.DivineShockwaveEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public class SeraphimDivineShockwaveSkillGoal extends SeraphimSkillGoal {
    @Nullable
    private DivineShockwaveEntity chargeHalo;

    public SeraphimDivineShockwaveSkillGoal(SeraphimEntity mob) {
        super(mob);
    }

    @Override
    protected SeraphimSkillScheduler.Skill getSkill() {
        return SeraphimSkillScheduler.Skill.DIVINE_SHOCKWAVE;
    }

    @Override
    protected double getMinRange() {
        return 0.0D;
    }

    @Override
    protected double getMaxRange() {
        return SeraphimStats.DIVINE_SHOCKWAVE_TRIGGER_RANGE;
    }

    @Override
    protected int getChargeTicks() {
        return this.mob.isPhase2() ? SeraphimStats.DIVINE_SHOCKWAVE_CHARGE_TICKS / 2 : SeraphimStats.DIVINE_SHOCKWAVE_CHARGE_TICKS;
    }

    @Override
    protected int getReleaseLockTicks() {
        return this.mob.isPhase2() ? SeraphimStats.DIVINE_SHOCKWAVE_RELEASE_LOCK_TICKS / 2 : SeraphimStats.DIVINE_SHOCKWAVE_RELEASE_LOCK_TICKS;
    }

    @Override
    protected int getCooldownTicks() {
        return SeraphimStats.DIVINE_SHOCKWAVE_COOLDOWN_TICKS;
    }

    @Override
    protected int getRetryTicks() {
        return SeraphimStats.DIVINE_SHOCKWAVE_RETRY_TICKS;
    }

    @Override
    protected void startChargeAnimation() {
        this.mob.playDivineShockwaveChargeAnimation();
    }

    @Override
    protected void startReleaseAnimation() {
        this.mob.playDivineShockwaveReleaseAnimation();
    }

    @Override
    protected void onChargeStart(ServerLevel level) {
        this.chargeHalo = DivineShockwaveEntity.spawnChargeHalo(level, this.mob);
        ModSounds.playAt(level, this.mob, ModSounds.WING_SPREAD, 1.0F, 1.0F);
        ModSounds.playAt(level, this.mob, ModSounds.DIVINE_CHARGE, 0.9F, 1.0F);
    }

    @Override
    protected void onRelease(ServerLevel level, LivingEntity target) {
        ModSounds.playAt(level, this.mob, ModSounds.DIVINE_SHOCKWAVE, 1.0F, 1.0F);
    }

    @Override
    protected void onSkillStop() {
        if (this.chargeHalo != null) {
            this.chargeHalo.discard();
            this.chargeHalo = null;
        }
    }

    // 金色与白色能量粒子围绕身体汇聚上升
    @Override
    protected void spawnChargeParticles(ServerLevel level, LivingEntity target) {
        Vec3 center = this.mob.position();
        double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
        double radius = 1.8D + this.mob.getRandom().nextDouble() * 2.0D;
        double x = center.x + Math.cos(angle) * radius;
        double z = center.z + Math.sin(angle) * radius;
        double y = center.y + 0.3D + this.mob.getRandom().nextDouble() * 3.6D;
        level.sendParticles(DivineShockwaveEntity.GOLD_DUST, x, y, z, 1, 0.05D, 0.05D, 0.05D, 0.0D);
        if (this.mob.tickCount % 2 == 0) {
            level.sendParticles(DivineShockwaveEntity.WHITE_DUST, x, y, z, 1, 0.05D, 0.05D, 0.05D, 0.0D);
        }
        if (this.mob.tickCount % 3 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.04D, 0.04D, 0.04D, 0.01D);
        }
        if (this.mob.tickCount % 4 == 0) {
            level.sendParticles(ParticleTypes.GLOW, x, y, z, 1, 0.1D, 0.1D, 0.1D, 0.0D);
        }
    }

    @Override
    protected void launchAttack(ServerLevel level, LivingEntity target) {
        DivineShockwaveEntity.spawnBurst(level, this.mob);
    }
}
