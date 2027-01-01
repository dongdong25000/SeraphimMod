package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.BloodSlashEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.entity.ThrownBloodDaggerEntity;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class SeraphimBloodSlashSkillGoal extends SeraphimSkillGoal {
    public SeraphimBloodSlashSkillGoal(SeraphimEntity mob) {
        super(mob);
    }

    @Override
    protected SeraphimSkillScheduler.Skill getSkill() {
        return SeraphimSkillScheduler.Skill.BLOOD_SLASH;
    }

    @Override
    protected double getMinRange() {
        return SeraphimStats.BLOOD_SLASH_MIN_RANGE;
    }

    @Override
    protected double getMaxRange() {
        return SeraphimStats.BLOOD_SLASH_MAX_RANGE;
    }

    @Override
    protected int getChargeTicks() {
        return this.mob.isPhase2() ? SeraphimStats.BLOOD_SLASH_CHARGE_TICKS / 2 : SeraphimStats.BLOOD_SLASH_CHARGE_TICKS;
    }

    @Override
    protected int getReleaseLockTicks() {
        return this.mob.isPhase2() ? SeraphimStats.BLOOD_SLASH_RELEASE_LOCK_TICKS / 2 : SeraphimStats.BLOOD_SLASH_RELEASE_LOCK_TICKS;
    }

    @Override
    protected int getCooldownTicks() {
        return SeraphimStats.BLOOD_SLASH_COOLDOWN_TICKS;
    }

    @Override
    protected int getRetryTicks() {
        return SeraphimStats.BLOOD_SLASH_RETRY_TICKS;
    }

    // 强化状态下鲜血匕首已投出，不再允许释放鲜血斩击
    @Override
    public boolean canUse() {
        return !this.mob.isBloodSanctuaryActive() && super.canUse();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.isBloodSanctuaryActive() && this.phase == Phase.CHARGING) {
            return false;
        }
        return super.canContinueToUse();
    }

    @Override
    protected void startChargeAnimation() {
        this.mob.playBloodSlashChargeAnimation();
    }

    @Override
    protected void startReleaseAnimation() {
        this.mob.playBloodSlashReleaseAnimation();
    }

    // 约在举起的鲜血匕首附近：目标方向前方 + 右手侧偏移 + 相对眼高上移
    private Vec3 daggerPosition(LivingEntity target) {
        Vec3 forward = new Vec3(target.getX() - this.mob.getX(), 0.0D, target.getZ() - this.mob.getZ());
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = this.mob.getLookAngle().multiply(1.0D, 0.0D, 1.0D);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        return this.mob.getEyePosition()
                .add(forward.scale(SeraphimStats.BLOOD_SLASH_SPAWN_FORWARD))
                .add(right.scale(SeraphimStats.BLOOD_SLASH_SPAWN_RIGHT))
                .add(0.0D, SeraphimStats.BLOOD_SLASH_SPAWN_UP, 0.0D);
    }

    @Override
    protected void onChargeStart(ServerLevel level) {
        ModSounds.playAt(level, this.mob, ModSounds.BLOOD_CHARGE, 1.0F, 1.0F);
    }

    @Override
    protected void onRelease(ServerLevel level, LivingEntity target) {
        ModSounds.playAt(level, this.mob, ModSounds.BLOOD_RELEASE, 1.0F, 1.0F);
    }

    @Override
    protected void spawnChargeParticles(ServerLevel level, LivingEntity target) {
        Vec3 pos = this.daggerPosition(target);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z, 3, 0.28D, 0.28D, 0.28D, 0.0D);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z, 2, 0.5D, 0.5D, 0.5D, 0.02D);
    }

    @Override
    protected void launchAttack(ServerLevel level, LivingEntity target) {
        Vec3 origin = this.daggerPosition(target);
        Vec3 direction = target.getBoundingBox().getCenter().subtract(origin);
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = this.mob.getLookAngle();
        }
        direction = direction.normalize();
        // 第二阶段非强化状态下每第三次释放血色斩击改为投掷鲜血匕首（仍走技能调度器冷却）
        if (this.mob.isPhase2() && !this.mob.isBloodSanctuaryActive()
                && this.mob.incrementBloodSlashReleaseCount() % SeraphimStats.BLOOD_SLASH_THROW_EVERY == 0) {
            ThrownBloodDaggerEntity thrown = new ThrownBloodDaggerEntity(level, this.mob, origin, direction,
                    SeraphimStats.THROWN_DAGGER_SPEED);
            level.addFreshEntity(thrown);
            return;
        }
        BloodSlashEntity slash = new BloodSlashEntity(level, this.mob, origin, direction,
                SeraphimStats.BLOOD_SLASH_SPEED);
        level.addFreshEntity(slash);
    }
}
