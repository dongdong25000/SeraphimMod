package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

// 特殊技能通用流程：目标校验 -> 蓄力(普通状态锁定移动；第二阶段低血量狂暴时可移动) -> 释放 -> 收招锁定 -> 结束
public abstract class SeraphimSkillGoal extends Goal {
    protected enum Phase { NONE, CHARGING, RECOVERING, DONE }

    protected final SeraphimEntity mob;
    protected Phase phase = Phase.NONE;
    protected int phaseTicks;
    private long retryReadyTick;

    protected SeraphimSkillGoal(SeraphimEntity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    protected abstract SeraphimSkillScheduler.Skill getSkill();

    protected abstract double getMinRange();

    protected abstract double getMaxRange();

    protected abstract int getChargeTicks();

    protected abstract int getReleaseLockTicks();

    protected abstract int getCooldownTicks();

    protected abstract int getRetryTicks();

    protected abstract void startChargeAnimation();

    protected abstract void startReleaseAnimation();

    protected abstract void spawnChargeParticles(ServerLevel level, LivingEntity target);

    protected abstract void launchAttack(ServerLevel level, LivingEntity target);

    protected void onChargeStart(ServerLevel level) {}

    protected void onRelease(ServerLevel level, LivingEntity target) {}

    protected void onSkillStop() {}

    protected double getCancelRange() {
        return this.getMaxRange() + 6.0D;
    }

    @Override
    public boolean canUse() {
        if (!(this.mob.level() instanceof ServerLevel)) {
            return false;
        }
        long gameTime = this.mob.level().getGameTime();
        if (!this.mob.getSkillScheduler().isReady(this.getSkill(), gameTime)) {
            return false;
        }
        if (gameTime < this.retryReadyTick) {
            return false;
        }
        if (!this.mob.isAlive() || this.mob.isDeadOrDying()) {
            return false;
        }
        // 黑暗终审存续期间（含等待三束头部激光结束的延迟阶段）禁止释放其他技能
        if (this.mob.isDarkFinaleActive()) {
            return false;
        }
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive() || !SeraphimEntity.isValidTarget(target)) {
            return false;
        }
        double distSqr = this.mob.distanceToSqr(target);
        double min = this.getMinRange();
        double max = this.getMaxRange();
        if (distSqr < min * min || distSqr > max * max) {
            return false;
        }
        if (!this.mob.getSensing().hasLineOfSight(target)) {
            return false;
        }
        return this.mob.getSkillScheduler().isPreferredTurn(this.getSkill(), gameTime, distSqr);
    }

    @Override
    public void start() {
        this.phase = Phase.CHARGING;
        this.phaseTicks = this.getChargeTicks();
        if (!this.mob.isPhase2Enraged()) {
            this.mob.getNavigation().stop();
        }
        this.mob.setCastingSkill(true);
        this.startChargeAnimation();
        if (this.mob.level() instanceof ServerLevel level) {
            this.onChargeStart(level);
        }
    }

    @Override
    public boolean canContinueToUse() {
        if (this.phase == Phase.DONE) {
            return false;
        }
        if (!this.mob.isAlive() || this.mob.isDeadOrDying()) {
            return false;
        }
        LivingEntity target = this.mob.getTarget();
        if (target == null || !target.isAlive() || !SeraphimEntity.isValidTarget(target)) {
            return false;
        }
        double cancel = this.getCancelRange();
        if (this.mob.distanceToSqr(target) > cancel * cancel) {
            return false;
        }
        return this.mob.getSensing().hasLineOfSight(target);
    }

    @Override
    public void tick() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            return;
        }
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            this.phase = Phase.DONE;
            return;
        }
        if (this.mob.isPhase2Enraged()) {
            // 狂暴状态施法期间可移动：持续朝目标推进
            if (this.mob.tickCount % 8 == 0 || this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().moveTo(target, SeraphimStats.CHASE_SPEED_MODIFIER);
            }
        } else {
            this.mob.getNavigation().stop();
        }
        this.mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

        switch (this.phase) {
            case CHARGING -> {
                this.spawnChargeParticles(level, target);
                if (--this.phaseTicks <= 0) {
                    this.startReleaseAnimation();
                    this.launchAttack(level, target);
                    this.onRelease(level, target);
                    this.mob.getSkillScheduler().markUsed(this.getSkill(), level.getGameTime(), this.getCooldownTicks());
                    this.phase = Phase.RECOVERING;
                    this.phaseTicks = this.getReleaseLockTicks();
                }
            }
            case RECOVERING -> {
                if (--this.phaseTicks <= 0) {
                    this.phase = Phase.DONE;
                }
            }
            default -> {
            }
        }
    }

    @Override
    public void stop() {
        if (this.phase == Phase.CHARGING && this.mob.level() instanceof ServerLevel level) {
            this.retryReadyTick = level.getGameTime() + this.getRetryTicks();
        }
        this.mob.setCastingSkill(false);
        this.onSkillStop();
        this.phase = Phase.NONE;
        this.phaseTicks = 0;
        this.mob.getNavigation().stop();
    }
}
