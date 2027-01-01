package com.seraphim.mod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 三阶段共用的服务端智能追击控制器：GROUND_CHASE / AIR_CHASE / ESCAPE_FLIGHT / LANDING
// 每 tick 由实体在 AI 与物理步进之后调用，统一决定当前由地面寻路还是飞行控制负责移动
public final class SeraphimFlightController {
    public static final int STATE_GROUND = 0;
    public static final int STATE_AIR_CHASE = 1;
    public static final int STATE_ESCAPE_FLIGHT = 2;
    public static final int STATE_LANDING = 3;

    private final PathfinderMob mob;
    private final SeraphimFlyer flyer;

    private int state = STATE_GROUND;
    private int stateTicks;
    private int escapeCooldownTicks;

    @Nullable
    private UUID trackedTarget;

    // 目标空中/地面状态缓冲
    private int targetAirTicks;
    private int targetStrongAirTicks;
    private int targetGroundTicks;

    // 地面卡住检测
    private double stuckAnchorX;
    private double stuckAnchorZ;
    private int stuckNoMoveTicks;
    private int stuckNoProgressTicks;
    private int stuckCollisionTicks;
    private double bestTargetDistance;
    private boolean hasBestTargetDistance;
    private int pathCheckCooldown;
    private boolean groundPathAvailable;

    // 脱困飞行
    private double escapeStartY;
    private boolean escapeReevaluated;
    private double climbBoost;

    public SeraphimFlightController(PathfinderMob mob, SeraphimFlyer flyer) {
        this.mob = mob;
        this.flyer = flyer;
    }

    public int getState() {
        return this.state;
    }

    public boolean isFlying() {
        return this.state != STATE_GROUND;
    }

    // 实体死亡/阶段转换/苏醒/读档/移除时的强制复位：清理全部临时状态并恢复重力
    public void reset() {
        this.state = STATE_GROUND;
        this.stateTicks = 0;
        this.escapeCooldownTicks = 0;
        this.trackedTarget = null;
        this.clearTargetTimers();
        this.clearStuckMetrics(null);
        this.groundPathAvailable = false;
        this.pathCheckCooldown = 0;
        this.escapeStartY = 0.0D;
        this.escapeReevaluated = false;
        this.climbBoost = 0.0D;
        this.mob.setNoGravity(false);
        this.flyer.setFlightState(STATE_GROUND);
    }

    public void tick(ServerLevel level) {
        if (this.mob.isRemoved() || !this.flyer.isFlightAllowed()) {
            if (this.state != STATE_GROUND) {
                this.reset();
            } else {
                this.clearTargetTimers();
                this.clearStuckMetrics(null);
            }
            return;
        }
        if (this.escapeCooldownTicks > 0) {
            --this.escapeCooldownTicks;
        }

        LivingEntity target = this.mob.getTarget();
        if (target != null && (target.isRemoved() || !target.isAlive() || target.level() != level
                || !this.flyer.isValidFlightTarget(target))) {
            target = null;
        }
        this.handleTargetChange(level, target);
        this.updateTargetAirState(target);

        if (this.flyer.isFlightCasting()) {
            // 技能施法中：地面状态交由技能/原 AI 处理；飞行中只悬停，不积累卡住计时
            if (this.state != STATE_GROUND) {
                this.stopGroundNavigation();
                this.steer(0.0D, 0.0D, 0.0D, SeraphimStats.FLIGHT_ACCELERATION);
            } else {
                this.clearStuckMetrics(target);
            }
            return;
        }

        ++this.stateTicks;
        switch (this.state) {
            case STATE_AIR_CHASE -> this.tickAirChase(level, target);
            case STATE_ESCAPE_FLIGHT -> this.tickEscapeFlight(level, target);
            case STATE_LANDING -> this.tickLanding(level, target);
            default -> this.tickGround(level, target);
        }
    }

    // 仅服务端调用：飞行状态下的自定义物理移动，绕过地面重力和输入推进
    public void travelFlying() {
        Vec3 velocity = this.mob.getDeltaMovement();
        this.mob.move(MoverType.SELF, velocity);
        this.mob.fallDistance = 0.0F;
    }

    private void handleTargetChange(ServerLevel level, @Nullable LivingEntity target) {
        UUID targetId = target == null ? null : target.getUUID();
        boolean changed = targetId == null ? this.trackedTarget != null : !targetId.equals(this.trackedTarget);
        if (!changed) {
            return;
        }
        this.trackedTarget = targetId;
        this.clearTargetTimers();
        this.clearStuckMetrics(target);
        if (this.state == STATE_AIR_CHASE || this.state == STATE_ESCAPE_FLIGHT) {
            // 目标更换或失效时不瞬移，统一进入平滑降落，再由新目标重新评估
            this.transition(level, STATE_LANDING);
        }
    }

    private void clearTargetTimers() {
        this.targetAirTicks = 0;
        this.targetStrongAirTicks = 0;
        this.targetGroundTicks = 0;
    }

    private void clearStuckMetrics(@Nullable LivingEntity target) {
        this.stuckAnchorX = this.mob.getX();
        this.stuckAnchorZ = this.mob.getZ();
        this.stuckNoMoveTicks = 0;
        this.stuckNoProgressTicks = 0;
        this.stuckCollisionTicks = 0;
        this.hasBestTargetDistance = target != null;
        this.bestTargetDistance = target == null ? 0.0D : this.mob.distanceTo(target);
    }

    private void updateTargetAirState(@Nullable LivingEntity target) {
        if (target == null) {
            this.clearTargetTimers();
            return;
        }
        boolean strongAir = this.isStrongAir(target);
        boolean airborne = this.isAirborneNow(target);
        if (airborne) {
            ++this.targetAirTicks;
            if (strongAir) {
                ++this.targetStrongAirTicks;
            }
            this.targetGroundTicks = 0;
        } else if (target.onGround() && !strongAir) {
            ++this.targetGroundTicks;
            this.targetAirTicks = 0;
            this.targetStrongAirTicks = 0;
        } else {
            // 低空短暂离地（普通跳跃、下落）缓慢衰减，避免频繁误判目标起飞
            if (this.targetAirTicks > 0) {
                --this.targetAirTicks;
            }
            if (this.targetStrongAirTicks > 0) {
                --this.targetStrongAirTicks;
            }
            this.targetGroundTicks = 0;
        }
    }

    private boolean isStrongAir(LivingEntity target) {
        if (target instanceof Player player && (player.getAbilities().flying || player.isFallFlying())) {
            return true;
        }
        return !target.onGround() && (target instanceof FlyingMob || target.isNoGravity());
    }

    private boolean isAirborneNow(LivingEntity target) {
        if (target.isInWater() || target.isInLava()) {
            if (!(target instanceof Player player && player.getAbilities().flying)) {
                return false;
            }
        }
        if (target instanceof Player player && (player.getAbilities().flying || player.isFallFlying())) {
            return true;
        }
        if (!target.onGround()) {
            if (target instanceof FlyingMob || target.isNoGravity()) {
                return true;
            }
            double heightAbove = target.getY() - this.mob.getY();
            if (heightAbove > 1.8D) {
                return true;
            }
            return target.getDeltaMovement().y > 0.08D && heightAbove > 0.6D;
        }
        return false;
    }

    private boolean isTargetAirConfirmed() {
        return this.targetStrongAirTicks >= SeraphimStats.FLIGHT_STRONG_AIR_CONFIRM_TICKS
                || this.targetAirTicks >= SeraphimStats.FLIGHT_AIR_CONFIRM_TICKS;
    }

    private boolean isTargetGroundConfirmed(LivingEntity target) {
        return target.onGround() && !this.isStrongAir(target)
                && this.targetGroundTicks >= SeraphimStats.FLIGHT_GROUND_CONFIRM_TICKS;
    }

    private void tickGround(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) {
            this.clearStuckMetrics(null);
            return;
        }
        if (this.isTargetAirConfirmed()) {
            this.transition(level, STATE_AIR_CHASE);
            return;
        }
        if (!target.onGround()) {
            // 目标处于低空短暂离地/跳跃：保持地面追击，不判卡住
            this.clearStuckMetrics(target);
            return;
        }
        double distance = this.mob.distanceTo(target);
        if (distance <= this.flyer.getFlightAttackReach() + 1.5D) {
            // 已进入攻击距离，正在正常近战，不判卡住
            this.clearStuckMetrics(target);
            return;
        }
        this.updateStuckMetrics(level, target, distance);
        if (this.stuckNoMoveTicks >= SeraphimStats.FLIGHT_STUCK_NO_MOVE_TICKS
                && this.stuckNoProgressTicks >= SeraphimStats.FLIGHT_STUCK_NO_PROGRESS_TICKS
                && this.escapeCooldownTicks <= 0
                && (!this.groundPathAvailable || this.stuckCollisionTicks >= SeraphimStats.FLIGHT_STUCK_COLLISION_TICKS)) {
            this.transition(level, STATE_ESCAPE_FLIGHT);
        }
    }

    private void updateStuckMetrics(ServerLevel level, LivingEntity target, double distance) {
        double dx = this.mob.getX() - this.stuckAnchorX;
        double dz = this.mob.getZ() - this.stuckAnchorZ;
        double moveThreshold = SeraphimStats.FLIGHT_STUCK_MOVE_DISTANCE;
        if (dx * dx + dz * dz > moveThreshold * moveThreshold) {
            this.stuckAnchorX = this.mob.getX();
            this.stuckAnchorZ = this.mob.getZ();
            this.stuckNoMoveTicks = 0;
        } else {
            ++this.stuckNoMoveTicks;
        }

        if (!this.hasBestTargetDistance
                || distance < this.bestTargetDistance - SeraphimStats.FLIGHT_STUCK_PROGRESS_DISTANCE) {
            this.bestTargetDistance = distance;
            this.hasBestTargetDistance = true;
            this.stuckNoProgressTicks = 0;
        } else {
            if (distance < this.bestTargetDistance) {
                this.bestTargetDistance = distance;
            }
            ++this.stuckNoProgressTicks;
        }

        if (this.mob.horizontalCollision) {
            ++this.stuckCollisionTicks;
        } else if (this.stuckCollisionTicks > 0) {
            --this.stuckCollisionTicks;
        }

        this.updateGroundPathCheck(target, false);
    }

    private void tickAirChase(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) {
            this.transition(level, STATE_LANDING);
            return;
        }
        if (this.isTargetGroundConfirmed(target)) {
            this.updateGroundPathCheck(target, false);
            if (this.groundPathAvailable
                    || this.targetGroundTicks >= SeraphimStats.FLIGHT_GROUND_FORCE_LAND_TICKS) {
                this.transition(level, STATE_LANDING);
                return;
            }
        }
        this.steerAirChase(target);
    }

    private void steerAirChase(LivingEntity target) {
        this.stopGroundNavigation();
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double targetCenterY = target.getY() + target.getBbHeight() * 0.5D;
        double desiredFeetY = targetCenterY - this.mob.getBbHeight() * 0.5D;
        int surfaceY = this.getSurfaceY(this.mob.getX(), this.mob.getZ());
        desiredFeetY = Math.max(desiredFeetY, surfaceY + SeraphimStats.FLIGHT_MIN_ALTITUDE);
        double verticalError = desiredFeetY - this.mob.getY();
        double desiredY = Mth.clamp(verticalError * 0.55D,
                -SeraphimStats.FLIGHT_VERTICAL_SPEED, SeraphimStats.FLIGHT_VERTICAL_SPEED);

        boolean inAttackRange = this.mob.distanceTo(target) <= this.flyer.getFlightAttackReach() * 0.82D;
        double desiredX = 0.0D;
        double desiredZ = 0.0D;
        if (!inAttackRange && horizontal > 1.0E-3D) {
            double speed = SeraphimStats.FLIGHT_AIR_CHASE_SPEED * this.flyer.getFlightSpeedMultiplier();
            if (horizontal < 1.2D) {
                speed *= horizontal / 1.2D;
            }
            desiredX = dx / horizontal * speed;
            desiredZ = dz / horizontal * speed;
        }
        if (this.mob.onGround()) {
            // 目标在空中时强制离地，避免停留在地面反复尝试攻击
            desiredY = Math.max(desiredY, 0.20D);
        }
        if (this.mob.horizontalCollision && !inAttackRange) {
            // 前方受阻挡时抬高飞行轨迹越过障碍
            this.climbBoost = Math.min(SeraphimStats.FLIGHT_MAX_CLIMB_BOOST, this.climbBoost + 0.08D);
        } else {
            this.climbBoost *= 0.85D;
        }
        if (this.climbBoost > 0.02D) {
            desiredY = Math.max(desiredY, Math.min(this.climbBoost, SeraphimStats.FLIGHT_VERTICAL_SPEED));
        }
        this.steer(desiredX, desiredY, desiredZ, SeraphimStats.FLIGHT_ACCELERATION);
        this.faceTarget(target);
    }

    private void tickEscapeFlight(ServerLevel level, @Nullable LivingEntity target) {
        if (target == null) {
            this.transition(level, STATE_LANDING);
            return;
        }
        if (this.isTargetAirConfirmed()) {
            this.transition(level, STATE_AIR_CHASE);
            return;
        }
        int ticks = this.stateTicks;
        boolean reevaluateTick = ticks == SeraphimStats.FLIGHT_ESCAPE_FLIGHT_TICKS;
        this.updateGroundPathCheck(target, reevaluateTick);
        if (reevaluateTick) {
            this.escapeReevaluated = true;
        }
        if (ticks >= SeraphimStats.FLIGHT_ESCAPE_MIN_HOLD_TICKS
                && this.targetGroundTicks >= 10
                && this.groundPathAvailable) {
            // 提前脱困成功且地面路径恢复：进入降落流程
            this.transition(level, STATE_LANDING);
            return;
        }
        if (ticks >= SeraphimStats.FLIGHT_ESCAPE_MAX_TICKS) {
            // 最大延长时间已到：强制降落恢复地面行动，避免无限悬空
            if (this.escapeReevaluated) {
                this.transition(level, STATE_LANDING);
                return;
            }
        }
        this.steerEscape(target);
    }

    private void steerEscape(LivingEntity target) {
        this.stopGroundNavigation();
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double dirX = horizontal > 1.0E-3D ? dx / horizontal : 0.0D;
        double dirZ = horizontal > 1.0E-3D ? dz / horizontal : 0.0D;
        double speed = SeraphimStats.FLIGHT_ESCAPE_SPEED * this.flyer.getFlightSpeedMultiplier();
        if (horizontal < 1.2D) {
            speed *= horizontal / 1.2D;
        }
        double desiredX = dirX * speed;
        double desiredZ = dirZ * speed;

        int surfaceY = this.getSurfaceY(this.mob.getX(), this.mob.getZ());
        double obstacleTop = surfaceY;
        for (int step = 1; step <= 4; ++step) {
            double sampleDistance = step * 1.4D;
            obstacleTop = Math.max(obstacleTop,
                    this.getSurfaceY(this.mob.getX() + dirX * sampleDistance, this.mob.getZ() + dirZ * sampleDistance));
        }
        double desiredFeetY = Math.max(this.escapeStartY + SeraphimStats.FLIGHT_ESCAPE_CLIMB_HEIGHT,
                Math.max(obstacleTop + SeraphimStats.FLIGHT_ESCAPE_OBSTACLE_CLEARANCE, target.getY() + 1.0D));
        double desiredY = Mth.clamp((desiredFeetY - this.mob.getY()) * 0.55D,
                -SeraphimStats.FLIGHT_VERTICAL_SPEED, SeraphimStats.FLIGHT_VERTICAL_SPEED);
        if (this.mob.onGround()) {
            desiredY = Math.max(desiredY, 0.28D);
        }
        if (this.mob.horizontalCollision) {
            this.climbBoost = Math.min(SeraphimStats.FLIGHT_MAX_CLIMB_BOOST, this.climbBoost + 0.10D);
        } else {
            this.climbBoost *= 0.88D;
        }
        if (this.climbBoost > 0.02D) {
            desiredY = Math.max(desiredY, Math.min(this.climbBoost, SeraphimStats.FLIGHT_VERTICAL_SPEED));
        }
        this.steer(desiredX, desiredY, desiredZ, SeraphimStats.FLIGHT_ACCELERATION);
        this.faceTarget(target);
    }

    private void tickLanding(ServerLevel level, @Nullable LivingEntity target) {
        if (target != null && this.isTargetAirConfirmed()) {
            this.transition(level, STATE_AIR_CHASE);
            return;
        }
        this.stopGroundNavigation();
        int surfaceY = this.getSurfaceY(this.mob.getX(), this.mob.getZ());
        double heightAboveGround = this.mob.getY() - surfaceY;
        double desiredY = -Math.min(SeraphimStats.FLIGHT_LANDING_SPEED, Math.max(0.04D, heightAboveGround * 0.5D));
        double desiredX = 0.0D;
        double desiredZ = 0.0D;
        if (target != null) {
            double dx = target.getX() - this.mob.getX();
            double dz = target.getZ() - this.mob.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            if (horizontal > 0.4D && this.mob.distanceTo(target) > this.flyer.getFlightAttackReach() * 0.8D) {
                double speed = SeraphimStats.FLIGHT_LANDING_HORIZONTAL_SPEED * this.flyer.getFlightSpeedMultiplier();
                desiredX = dx / horizontal * speed;
                desiredZ = dz / horizontal * speed;
            }
            this.faceTarget(target);
        }
        this.steer(desiredX, desiredY, desiredZ, SeraphimStats.FLIGHT_ACCELERATION);
        if (this.mob.onGround() && this.mob.getDeltaMovement().y <= 0.02D) {
            this.transition(level, STATE_GROUND);
            return;
        }
        if (this.stateTicks >= SeraphimStats.FLIGHT_LANDING_MAX_TICKS) {
            // 超过最大降落时长（如降落在水面/虚空边缘）时交回原版重力与移动
            this.transition(level, STATE_GROUND);
        }
    }

    private void transition(ServerLevel level, int nextState) {
        if (this.state == nextState) {
            return;
        }
        int previous = this.state;
        this.state = nextState;
        this.stateTicks = 0;
        this.flyer.setFlightState(nextState);
        if (nextState == STATE_GROUND) {
            this.mob.setNoGravity(false);
            this.mob.setDeltaMovement(Vec3.ZERO);
            this.mob.fallDistance = 0.0F;
            if (this.mob.getMoveControl() != null) {
                this.mob.getMoveControl().setWantedPosition(this.mob.getX(), this.mob.getY(), this.mob.getZ(), 0.0D);
            }
            this.climbBoost = 0.0D;
            this.clearStuckMetrics(this.mob.getTarget());
            this.groundPathAvailable = false;
            if (previous != STATE_GROUND) {
                this.escapeCooldownTicks = SeraphimStats.FLIGHT_ESCAPE_RETRIGGER_COOLDOWN_TICKS;
            }
            return;
        }
        this.mob.setNoGravity(true);
        this.mob.fallDistance = 0.0F;
        this.mob.getNavigation().stop();
        this.climbBoost = 0.0D;
        this.groundPathAvailable = false;
        this.pathCheckCooldown = 0;
        if (nextState == STATE_ESCAPE_FLIGHT) {
            this.escapeStartY = this.mob.getY();
            this.escapeReevaluated = false;
            this.clearStuckMetrics(this.mob.getTarget());
        }
    }

    private void stopGroundNavigation() {
        this.mob.getNavigation().stop();
    }

    private void steer(double desiredX, double desiredY, double desiredZ, double acceleration) {
        Vec3 current = this.mob.getDeltaMovement();
        double nextX = approach(current.x, desiredX, acceleration);
        double nextY = approach(current.y, desiredY, acceleration);
        double nextZ = approach(current.z, desiredZ, acceleration);
        this.mob.setDeltaMovement(nextX, nextY, nextZ);
    }

    private static double approach(double current, double target, double maxDelta) {
        double diff = target - current;
        if (Math.abs(diff) <= maxDelta) {
            return target;
        }
        return current + Math.signum(diff) * maxDelta;
    }

    private void faceTarget(LivingEntity target) {
        double dx = target.getX() - this.mob.getX();
        double dz = target.getZ() - this.mob.getZ();
        double dy = target.getY() + target.getBbHeight() * 0.5D
                - (this.mob.getY() + this.mob.getBbHeight() * 0.65D);
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-4D && Math.abs(dy) < 1.0E-4D) {
            return;
        }
        float targetYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float targetPitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1.0E-4D))));
        float yaw = Mth.clamp(Mth.wrapDegrees(targetYaw - this.mob.getYRot()), -16.0F, 16.0F) + this.mob.getYRot();
        float pitch = Mth.clamp(Mth.wrapDegrees(targetPitch - this.mob.getXRot()), -10.0F, 10.0F) + this.mob.getXRot();
        pitch = Mth.clamp(pitch, -75.0F, 75.0F);
        this.mob.setYRot(yaw);
        this.mob.setYHeadRot(yaw);
        this.mob.yBodyRot = yaw;
        this.mob.setXRot(pitch);
    }

    private void updateGroundPathCheck(LivingEntity target, boolean force) {
        if (force) {
            this.groundPathAvailable = this.hasGroundPath(target);
            this.pathCheckCooldown = SeraphimStats.FLIGHT_GROUND_PATH_CHECK_INTERVAL_TICKS;
            return;
        }
        if (this.pathCheckCooldown > 0) {
            --this.pathCheckCooldown;
            return;
        }
        this.groundPathAvailable = this.hasGroundPath(target);
        this.pathCheckCooldown = SeraphimStats.FLIGHT_GROUND_PATH_CHECK_INTERVAL_TICKS;
    }

    private boolean hasGroundPath(LivingEntity target) {
        if (!target.onGround()) {
            return false;
        }
        Path path = this.mob.getNavigation().createPath(target, 1);
        return path != null && path.canReach();
    }

    private int getSurfaceY(double x, double z) {
        Level level = this.mob.level();
        BlockPos pos = BlockPos.containing(x, this.mob.getY(), z);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
    }
}
