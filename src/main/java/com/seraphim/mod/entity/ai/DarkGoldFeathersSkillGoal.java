package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.DarkGoldFeatherEntity;
import com.seraphim.mod.entity.DarkGoldTargeting;
import com.seraphim.mod.entity.Phase3BreakdownWeaponEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

// 第三阶段主动远程技能「六翼·暗金天羽」：扇翼动画期间按上/中/下六翼分三批发射 30 片弱追踪暗金羽毛
public class DarkGoldFeathersSkillGoal extends Goal {
    private final SeraphimPhase3Entity mob;
    private long nextAllowedCastGameTime;
    private int castTicks;
    private int nextBatch;
    private boolean casting;

    public DarkGoldFeathersSkillGoal(SeraphimPhase3Entity mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            return false;
        }
        if (level.getGameTime() < this.nextAllowedCastGameTime) {
            return false;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (!this.mob.isAlive() || this.mob.isPhase3Awakening() || this.mob.isPhase3DeathActive() || this.mob.isNoAi()) {
            return false;
        }
        if (this.mob.isRoarSkillActive() || this.mob.isBullEyeSkillActive()) {
            return false;
        }
        LivingEntity target = this.mob.getTarget();
        if (target == null || !DarkGoldTargeting.isHostileTarget(this.mob, target)) {
            return false;
        }
        return this.mob.distanceToSqr(target)
                <= SeraphimStats.DARK_GOLD_FEATHERS_RANGE * SeraphimStats.DARK_GOLD_FEATHERS_RANGE;
    }

    @Override
    public boolean canContinueToUse() {
        return this.casting && this.mob.isAlive()
                && !this.mob.isPhase3Awakening() && !this.mob.isPhase3DeathActive()
                && this.mob.level().getDifficulty() != Difficulty.PEACEFUL;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            return;
        }
        this.casting = true;
        this.mob.setDarkGoldFeathersCasting(true);
        this.castTicks = 0;
        this.nextBatch = 0;
        this.nextAllowedCastGameTime = level.getGameTime() + SeraphimStats.DARK_GOLD_FEATHERS_COOLDOWN_TICKS;
        this.mob.getNavigation().stop();
        this.faceTarget(this.mob.getTarget());
        this.mob.playDarkGoldFeathersAnimation();
        ModSounds.playAt(level, this.mob, ModSounds.WING_SPREAD, 1.15F, 1.08F);
    }

    @Override
    public void stop() {
        this.casting = false;
        this.mob.setDarkGoldFeathersCasting(false);
    }

    @Override
    public void tick() {
        if (!(this.mob.level() instanceof ServerLevel level)) {
            this.casting = false;
            this.mob.setDarkGoldFeathersCasting(false);
            return;
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            this.casting = false;
            this.mob.setDarkGoldFeathersCasting(false);
            return;
        }
        ++this.castTicks;
        this.mob.getNavigation().stop();
        LivingEntity target = this.mob.getTarget();
        if (target != null && DarkGoldTargeting.isHostileTarget(this.mob, target)) {
            this.mob.getLookControl().setLookAt(target, 20.0F, 20.0F);
        }
        while (this.nextBatch < SeraphimStats.DARK_GOLD_FEATHERS_BATCH_COUNT
                && this.castTicks >= SeraphimStats.DARK_GOLD_FEATHERS_BATCH_FIRST_TICK
                + this.nextBatch * SeraphimStats.DARK_GOLD_FEATHERS_BATCH_INTERVAL_TICKS) {
            this.fireBatch(level, this.nextBatch);
            ++this.nextBatch;
        }
        if (this.castTicks >= SeraphimStats.DARK_GOLD_FEATHERS_CAST_TICKS) {
            this.casting = false;
            this.mob.setDarkGoldFeathersCasting(false);
        }
    }

    // 翅膀分层：0=上翼（偏高）、1=中翼（正前）、2=下翼（偏低）
    private void fireBatch(ServerLevel level, int batchIndex) {
        LivingEntity skillTarget = this.mob.getTarget();
        LivingEntity trackingTarget = skillTarget != null
                && DarkGoldTargeting.isTrackableTarget(this.mob, skillTarget) ? skillTarget : null;
        int layers = SeraphimStats.DARK_GOLD_FEATHERS_WING_Y.length;
        int layer = Mth.clamp(batchIndex, 0, layers - 1);
        double layerY = SeraphimStats.DARK_GOLD_FEATHERS_WING_Y[layer];
        double layerZ = SeraphimStats.DARK_GOLD_FEATHERS_WING_Z[layer];
        double pitchMin = SeraphimStats.DARK_GOLD_FEATHERS_PITCH_MIN[layer];
        double pitchMax = SeraphimStats.DARK_GOLD_FEATHERS_PITCH_MAX[layer];
        for (int sideIndex = 0; sideIndex < 2; ++sideIndex) {
            double side = sideIndex == 0 ? 1.0D : -1.0D;
            for (int i = 0; i < SeraphimStats.DARK_GOLD_FEATHERS_PER_BATCH_PER_SIDE; ++i) {
                double localX = side * (SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MIN
                        + this.mob.getRandom().nextDouble()
                        * (SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MAX - SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MIN));
                double localY = layerY + (this.mob.getRandom().nextDouble() - 0.5D) * 0.55D;
                double localZ = layerZ + (this.mob.getRandom().nextDouble() - 0.5D) * 0.35D;
                Vec3 spawnPos = localModelToWorld(localX, localY, localZ);

                double yawOffset = side * SeraphimStats.DARK_GOLD_FEATHERS_SIDE_FAN_BIAS
                        + (this.mob.getRandom().nextDouble() * 2.0D - 1.0D)
                        * SeraphimStats.DARK_GOLD_FEATHERS_FAN_HALF_ANGLE;
                double pitchOffset = Mth.lerp(this.mob.getRandom().nextDouble(), pitchMin, pitchMax)
                        + (this.mob.getRandom().nextDouble() * 2.0D - 1.0D) * 3.0D;
                float launchYaw = this.mob.getYRot() + (float) yawOffset;
                float launchPitch = Mth.clamp(this.mob.getXRot() + (float) pitchOffset, -80.0F, 80.0F);
                Vec3 direction = Vec3.directionFromRotation(launchPitch, launchYaw);

                DarkGoldFeatherEntity feather = new DarkGoldFeatherEntity(level, this.mob, spawnPos, direction,
                        trackingTarget);
                if (level.addFreshEntity(feather)) {
                    level.sendParticles(Phase3BreakdownWeaponEntity.DARK_DUST,
                            spawnPos.x, spawnPos.y, spawnPos.z, 1, 0.08D, 0.08D, 0.08D, 0.012D);
                    if ((i & 1) == 0) {
                        level.sendParticles(Phase3BreakdownWeaponEntity.GOLD_DUST,
                                spawnPos.x, spawnPos.y, spawnPos.z, 1, 0.06D, 0.06D, 0.06D, 0.01D);
                    }
                }
            }
        }
    }

    // 与第三阶段模型局部坐标一致：模型 +X 对应渲染后世界 -X，模型前方为局部 -Z
    private Vec3 localModelToWorld(double localX, double localY, double localZ) {
        double radians = Math.toRadians(this.mob.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double worldX = -localX * cos + localZ * sin;
        double worldZ = -localX * sin - localZ * cos;
        return new Vec3(this.mob.getX() + worldX, this.mob.getY() + localY, this.mob.getZ() + worldZ);
    }

    private void faceTarget(@Nullable LivingEntity target) {
        if (target == null) {
            return;
        }
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        double targetY = target.getY() + target.getBbHeight() * 0.5D;
        double originY = this.mob.getY() + this.mob.getBbHeight() * 0.65D;
        double dy = targetY - originY;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-4D && Math.abs(dy) < 1.0E-4D) {
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1.0E-4D)));
        this.mob.setYRot(yaw);
        this.mob.setXRot(pitch);
        this.mob.setYHeadRot(yaw);
        this.mob.yBodyRot = yaw;
        this.mob.yRotO = yaw;
        this.mob.xRotO = pitch;
        this.mob.yHeadRotO = yaw;
        this.mob.yBodyRotO = yaw;
    }
}
