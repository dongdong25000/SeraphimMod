package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimHeadPositions;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.entity.TriHeadBeamEntity;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class SeraphimTriHeadSkillGoal extends SeraphimSkillGoal {
    public SeraphimTriHeadSkillGoal(SeraphimEntity mob) {
        super(mob);
    }

    @Override
    protected SeraphimSkillScheduler.Skill getSkill() {
        return SeraphimSkillScheduler.Skill.TRI_HEAD_JUDGMENT;
    }

    @Override
    protected double getMinRange() {
        return SeraphimStats.TRI_HEAD_MIN_RANGE;
    }

    @Override
    protected double getMaxRange() {
        return SeraphimStats.TRI_HEAD_MAX_RANGE;
    }

    @Override
    protected int getChargeTicks() {
        return this.mob.isPhase2() ? SeraphimStats.TRI_HEAD_CHARGE_TICKS / 2 : SeraphimStats.TRI_HEAD_CHARGE_TICKS;
    }

    @Override
    protected int getReleaseLockTicks() {
        return this.mob.isPhase2()
                ? (SeraphimStats.TRI_HEAD_RELEASE_LOCK_TICKS + 1) / 2
                : SeraphimStats.TRI_HEAD_RELEASE_LOCK_TICKS;
    }

    @Override
    protected int getCooldownTicks() {
        return SeraphimStats.TRI_HEAD_COOLDOWN_TICKS;
    }

    @Override
    protected int getRetryTicks() {
        return SeraphimStats.TRI_HEAD_RETRY_TICKS;
    }

    @Override
    protected void startChargeAnimation() {
        this.mob.playThreeHeadChargeAnimation();
    }

    @Override
    protected void startReleaseAnimation() {
        this.mob.playThreeHeadReleaseAnimation();
    }

    @Override
    protected void onChargeStart(ServerLevel level) {
        ModSounds.playAt(level, this.mob, ModSounds.THREE_HEAD_CHARGE, 1.0F, 1.0F);
    }

    // 三头各自汇聚对应颜色能量：金（左）/ 白（中）/ 猩红（右），随蓄力进度向各自头颅收紧
    @Override
    protected void spawnChargeParticles(ServerLevel level, LivingEntity target) {
        int chargeTicks = this.getChargeTicks();
        double progress = 1.0D - Math.max(0, this.phaseTicks) / (double) chargeTicks;
        int[] heads = {SeraphimHeadPositions.HEAD_LEFT, SeraphimHeadPositions.HEAD_CENTER, SeraphimHeadPositions.HEAD_RIGHT};
        int[] types = {TriHeadBeamEntity.TYPE_GOLD, TriHeadBeamEntity.TYPE_WHITE, TriHeadBeamEntity.TYPE_CRIMSON};
        for (int i = 0; i < heads.length; i++) {
            Vec3 headPos = SeraphimHeadPositions.get(this.mob, heads[i]);
            double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0D;
            double radius = 1.6D * (1.0D - 0.7D * progress) + 0.15D;
            double x = headPos.x + Math.cos(angle) * radius;
            double y = headPos.y + (this.mob.getRandom().nextDouble() - 0.5D) * radius * 1.2D;
            double z = headPos.z + Math.sin(angle) * radius;
            level.sendParticles(TriHeadBeamEntity.dustFor(types[i]), x, y, z, 2, 0.04D, 0.04D, 0.04D, 0.0D);
            if (types[i] == TriHeadBeamEntity.TYPE_WHITE && this.mob.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.03D, 0.03D, 0.03D, 0.01D);
            }
        }
    }

    // 三道射线依次发射：间隔 0.3 秒（6 刻），各自独立判定
    @Override
    protected void launchAttack(ServerLevel level, LivingEntity target) {
        TriHeadBeamEntity.spawn(level, this.mob, TriHeadBeamEntity.TYPE_GOLD, 0, target);
        TriHeadBeamEntity.spawn(level, this.mob, TriHeadBeamEntity.TYPE_WHITE,
                SeraphimStats.TRI_HEAD_BEAM_INTERVAL_TICKS, target);
        TriHeadBeamEntity.spawn(level, this.mob, TriHeadBeamEntity.TYPE_CRIMSON,
                SeraphimStats.TRI_HEAD_BEAM_INTERVAL_TICKS * 2, target);
        // 仅第二阶段：按成功释放次数计数，每第二次在三束头部激光全部结束后追加胸口黑暗终审激光
        if (this.mob.isPhase2()
                && this.mob.incrementTriHeadReleaseCount() % SeraphimStats.TRI_HEAD_DARK_RELEASE_EVERY == 0) {
            TriHeadBeamEntity.spawnDarkFinale(level, this.mob,
                    SeraphimStats.TRI_HEAD_DARK_START_DELAY_TICKS, target);
        }
    }
}
