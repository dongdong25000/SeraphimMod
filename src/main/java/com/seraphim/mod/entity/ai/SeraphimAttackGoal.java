package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

public class SeraphimAttackGoal extends MeleeAttackGoal {
    private int attackCooldown;

    public SeraphimAttackGoal(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(mob, speedModifier, followingTargetEvenIfNotSeen);
    }

    @Override
    public void start() {
        super.start();
        this.attackCooldown = 0;
    }

    @Override
    public void tick() {
        if (this.attackCooldown > 0) {
            --this.attackCooldown;
        }
        super.tick();
    }

    @Override
    protected boolean isTimeToAttack() {
        return this.attackCooldown <= 0;
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target) {
        if (!(this.mob.level() instanceof ServerLevel)) {
            return;
        }
        if (this.canPerformAttack(target)) {
            int interval = this.mob instanceof SeraphimEntity seraphim && seraphim.isPhase2()
                    ? SeraphimStats.ATTACK_INTERVAL_TICKS / 2
                    : SeraphimStats.ATTACK_INTERVAL_TICKS;
            this.attackCooldown = this.adjustedTickDelay(interval);
            if (this.mob instanceof SeraphimEntity seraphim) {
                seraphim.playAttackAnimation();
            }
            this.mob.swing(InteractionHand.MAIN_HAND);
            boolean hit = this.mob.doHurtTarget(target);
            // 普通攻击成功执行后追加刀雨：仅第二阶段、非强化状态（仍手持鲜血匕首）才触发
            if (hit && this.mob instanceof SeraphimEntity seraphim && seraphim.isPhase2()
                    && !seraphim.isBloodSanctuaryActive()
                    && this.mob.level() instanceof ServerLevel serverLevel) {
                seraphim.summonNormalAttackBloodRain(serverLevel, target);
            }
        }
    }
}
