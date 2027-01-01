package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

// 第三阶段主动技能「狮首·神威战吼」服务端状态机：战吼起手 → 三次高速冲锋（每次后接 10 刻低速蓄力停顿）→ 消散
// 仅服务端决定状态、目标、移动、实际速度伤害、命中去重与方块破坏；客户端只读取同步的状态与刻数渲染狮首与特效
public final class SeraphimPhase3RoarSkillController {
    public enum RoarState {
        IDLE, ROAR, CHARGE_1, PAUSE_1, CHARGE_2, PAUSE_2, CHARGE_3, PAUSE_3, END,
        // 玩家版持续激活状态：狮首跟随玩家移动，不改变 BOSS 原有状态语义
        ACTIVE;

        public static RoarState byId(int id) {
            RoarState[] values = values();
            return id >= 0 && id < values.length ? values[id] : IDLE;
        }

        public boolean isCharge() {
            return this == CHARGE_1 || this == CHARGE_2 || this == CHARGE_3;
        }

        public boolean isPause() {
            return this == PAUSE_1 || this == PAUSE_2 || this == PAUSE_3;
        }

        public int chargeIndex() {
            return switch (this) {
                case CHARGE_1 -> 1;
                case CHARGE_2 -> 2;
                case CHARGE_3 -> 3;
                default -> 0;
            };
        }
    }

    private static final DustParticleOptions DARK_GOLD_DUST =
            new DustParticleOptions(new Vector3f(0.72F, 0.52F, 0.16F), 1.35F);
    private static final DustParticleOptions BRIGHT_GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.84F, 0.40F), 1.1F);

    private final SeraphimPhase3Entity owner;
    private int cooldownTicks = SeraphimStats.ROAR_SKILL_INITIAL_COOLDOWN_TICKS;
    private int idleScanCooldown;
    private boolean active;
    private RoarState state = RoarState.IDLE;
    private int stateTicks;
    @Nullable
    private LivingEntity target;
    private final Set<UUID> hitThisCharge = new HashSet<>();
    private Vec3 chargeDir = Vec3.ZERO;
    private Vec3 lastLionCenter = Vec3.ZERO;
    private Vec3 lastEntityPos = Vec3.ZERO;
    private int targetLostTicks;
    private int effectTicks;
    private Vec3 moveVelocity = Vec3.ZERO;

    public SeraphimPhase3RoarSkillController(SeraphimPhase3Entity owner) {
        this.owner = owner;
    }

    public boolean isActive() {
        return this.active;
    }

    // 技能独占移动期间由 travel() 直接读取，避免 AI 跳跃/浮水等瞬时修改实体 deltaMovement 干扰冲锋轨迹
    public Vec3 getMoveVelocity() {
        return this.moveVelocity;
    }

    private void setMoveVelocity(Vec3 velocity) {
        this.moveVelocity = velocity;
        this.owner.setDeltaMovement(velocity);
    }

    public RoarState getState() {
        return this.state;
    }

    public void tick(ServerLevel level) {
        if (!this.owner.isAlive() || this.owner.isDeadOrDying() || this.owner.isNoAi()
                || this.owner.isPhase3Awakening() || this.owner.isPhase3DeathActive()) {
            if (this.active) {
                this.abort();
            }
            return;
        }
        if (!this.active) {
            if (this.cooldownTicks > 0) {
                --this.cooldownTicks;
                return;
            }
            if (this.idleScanCooldown > 0) {
                --this.idleScanCooldown;
                return;
            }
            this.idleScanCooldown = SeraphimStats.ROAR_IDLE_SCAN_INTERVAL_TICKS;
            if (this.owner.isDarkGoldFeathersCasting() || this.owner.getEagleEyeSkillTicks() > 0
                    || this.owner.isBullEyeSkillActive()) {
                return;
            }
            LivingEntity candidate = this.findNearestHostile(level, SeraphimStats.ROAR_TRIGGER_RANGE);
            if (candidate != null) {
                this.startSkill(level, candidate);
            }
            return;
        }
        ++this.stateTicks;
        this.owner.setRoarSkillStateTicks(this.stateTicks);
        switch (this.state) {
            case ROAR -> this.tickRoar(level);
            case CHARGE_1, CHARGE_2, CHARGE_3 -> this.tickCharge(level);
            case PAUSE_1, PAUSE_2, PAUSE_3 -> this.tickPause(level);
            case END -> this.tickEnd(level);
            default -> this.abort();
        }
    }

    private void startSkill(ServerLevel level, LivingEntity initialTarget) {
        this.active = true;
        this.target = initialTarget;
        this.owner.setTarget(initialTarget);
        this.hitThisCharge.clear();
        this.chargeDir = Vec3.ZERO;
        this.lastLionCenter = this.lionCenter();
        this.lastEntityPos = this.owner.position();
        this.targetLostTicks = 0;
        this.effectTicks = 0;
        this.enterState(RoarState.ROAR);
        this.setMoveVelocity(Vec3.ZERO);
        this.owner.getNavigation().stop();
        this.faceTarget(initialTarget);
        DivineShockwaveEntity.spawnVisualHalo(level, this.owner);
        ModSounds.playAt(level, this.owner, ModSounds.LION_ROAR, 0.65F, 0.95F);
        ModSounds.playAt(level, this.owner, ModSounds.WING_SPREAD, 0.65F, 0.88F);
        this.emitRoarParticles(level);
    }

    private void enterState(RoarState next) {
        this.state = next;
        this.stateTicks = 0;
        this.owner.setRoarSkillState(next.ordinal());
        this.owner.setRoarSkillStateTicks(0);
    }

    // ===== 战吼起手：锁定朝向、暗金能量扩散、狮首渐显 =====
    private void tickRoar(ServerLevel level) {
        this.owner.getNavigation().stop();
        this.setMoveVelocity(Vec3.ZERO);
        if (this.target == null || !DarkGoldTargeting.isHostileTarget(this.owner, this.target)) {
            if (this.stateTicks % 3 == 0) {
                LivingEntity found = this.findNearestHostile(level, SeraphimStats.ROAR_TARGET_SEARCH_RANGE);
                if (found != null) {
                    this.target = found;
                    this.owner.setTarget(found);
                }
            }
        }
        if (this.target != null) {
            this.faceTarget(this.target);
        }
        this.emitRoarParticles(level);
        if (this.stateTicks >= SeraphimStats.ROAR_ROAR_TICKS) {
            LivingEntity nextTarget = this.findNearestHostile(level, SeraphimStats.ROAR_TARGET_SEARCH_RANGE);
            if (nextTarget == null) {
                this.beginEnd(level);
                return;
            }
            this.target = nextTarget;
            this.owner.setTarget(nextTarget);
            this.beginCharge(level, RoarState.CHARGE_1);
        }
    }

    // ===== 高速冲锋：实时追踪最近有效目标，按实际位移速度结算路径伤害与沿途方块破坏 =====
    private void tickCharge(ServerLevel level) {
        ++this.effectTicks;
        if (this.target == null || !DarkGoldTargeting.isHostileTarget(this.owner, this.target)) {
            LivingEntity found = this.findNearestHostile(level, SeraphimStats.ROAR_TARGET_SEARCH_RANGE);
            if (found != null) {
                this.target = found;
                this.owner.setTarget(found);
                this.targetLostTicks = 0;
            } else {
                ++this.targetLostTicks;
                if (this.targetLostTicks >= SeraphimStats.ROAR_TARGET_LOST_ABORT_TICKS) {
                    this.setMoveVelocity(Vec3.ZERO);
                    this.beginEnd(level);
                    return;
                }
            }
        }
        Vec3 currentPos = this.owner.position();
        Vec3 currentCenter = this.lionCenter();
        double actualSpeed = currentPos.distanceTo(this.lastEntityPos);
        if (this.target != null) {
            Vec3 desired = this.desiredDirectionToTarget();
            if (this.stateTicks <= 1 || this.chargeDir.lengthSqr() < 1.0E-6D) {
                this.chargeDir = desired;
            } else {
                Vec3 blended = this.chargeDir.scale(1.0D - SeraphimStats.ROAR_CHARGE_TRACKING)
                        .add(desired.scale(SeraphimStats.ROAR_CHARGE_TRACKING));
                this.chargeDir = blended.lengthSqr() > 1.0E-6D ? blended.normalize() : desired;
            }
        }
        if (this.chargeDir.lengthSqr() < 1.0E-6D) {
            this.chargeDir = Vec3.directionFromRotation(0.0F, this.owner.getYRot());
        }
        this.applyFacing(this.chargeDir);

        this.applyPathDamage(level, this.lastLionCenter, currentCenter, actualSpeed);
        this.breakBlocksAlongPath(level, currentCenter,
                currentCenter.add(this.chargeDir.scale(SeraphimStats.ROAR_CHARGE_SPEED)));
        this.lastLionCenter = currentCenter;
        this.lastEntityPos = currentPos;

        if (this.effectTicks % 2 == 0) {
            this.emitChargeTrailParticles(level, currentCenter);
        }

        boolean reachedTarget = this.target != null
                && this.stateTicks >= SeraphimStats.ROAR_CHARGE_MIN_TICKS
                && currentCenter.distanceTo(this.targetCenter(this.target)) <= SeraphimStats.ROAR_CHARGE_STOP_DISTANCE;
        if (this.stateTicks >= SeraphimStats.ROAR_CHARGE_TICKS || reachedTarget) {
            this.emitImpactEffects(level, currentCenter);
            if (this.state == RoarState.CHARGE_1) {
                this.beginPause(level, RoarState.PAUSE_1);
            } else if (this.state == RoarState.CHARGE_2) {
                this.beginPause(level, RoarState.PAUSE_2);
            } else {
                this.beginPause(level, RoarState.PAUSE_3);
            }
            return;
        }
        this.setMoveVelocity(this.chargeDir.scale(SeraphimStats.ROAR_CHARGE_SPEED));
    }

    private void beginCharge(ServerLevel level, RoarState chargeState) {
        this.enterState(chargeState);
        this.hitThisCharge.clear();
        this.targetLostTicks = 0;
        this.lastLionCenter = this.lionCenter();
        this.lastEntityPos = this.owner.position();
        this.chargeDir = this.desiredDirectionToTarget();
        this.applyFacing(this.chargeDir);
        this.setMoveVelocity(this.chargeDir.scale(SeraphimStats.ROAR_CHARGE_SPEED));
        this.owner.getNavigation().stop();
        DivineShockwaveEntity.spawnVisualBurst(level, this.owner,
                this.owner.getX(), this.owner.getY() + 0.05D, this.owner.getZ());
        ModSounds.playAt(level, this.owner, ModSounds.LION_ROAR,
                0.5F, 1.02F + 0.05F * chargeState.chargeIndex());
    }

    // ===== 低速蓄力停顿：保持向前低速移动，0.5 秒后重新选择最近有效敌对目标 =====
    private void tickPause(ServerLevel level) {
        ++this.effectTicks;
        if (this.target == null || !DarkGoldTargeting.isHostileTarget(this.owner, this.target)) {
            LivingEntity found = this.findNearestHostile(level, SeraphimStats.ROAR_TARGET_SEARCH_RANGE);
            if (found != null) {
                this.target = found;
                this.owner.setTarget(found);
            }
        }
        if (this.target != null) {
            this.smoothFaceTarget(this.target, 0.22F);
        }
        this.setMoveVelocity(this.pauseVelocity());
        if (this.effectTicks % 2 == 0) {
            this.emitPauseParticles(level);
        }
        if (this.stateTicks >= SeraphimStats.ROAR_PAUSE_TICKS) {
            if (this.state == RoarState.PAUSE_3) {
                this.setMoveVelocity(Vec3.ZERO);
                this.beginEnd(level);
                return;
            }
            LivingEntity nextTarget = this.findNearestHostile(level, SeraphimStats.ROAR_TARGET_SEARCH_RANGE);
            if (nextTarget == null) {
                this.setMoveVelocity(Vec3.ZERO);
                this.beginEnd(level);
                return;
            }
            this.target = nextTarget;
            this.owner.setTarget(nextTarget);
            this.beginCharge(level, this.state == RoarState.PAUSE_1 ? RoarState.CHARGE_2 : RoarState.CHARGE_3);
        }
    }

    private Vec3 pauseVelocity() {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.owner.getYRot());
        double dy = this.owner.onGround() ? 0.0D : -0.14D;
        return new Vec3(forward.x * SeraphimStats.ROAR_PAUSE_SPEED, dy, forward.z * SeraphimStats.ROAR_PAUSE_SPEED);
    }

    private void beginPause(ServerLevel level, RoarState pauseState) {
        this.enterState(pauseState);
        this.owner.getNavigation().stop();
        this.setMoveVelocity(this.pauseVelocity());
        if (this.target != null) {
            this.smoothFaceTarget(this.target, 0.20F);
        }
        this.emitPauseParticles(level);
    }

    // ===== 结束消散：保持控制并停住速度，消散完成后恢复全部 AI/移动控制 =====
    private void beginEnd(ServerLevel level) {
        this.enterState(RoarState.END);
        this.setMoveVelocity(Vec3.ZERO);
        this.owner.getNavigation().stop();
        ModSounds.playAt(level, this.owner, ModSounds.WING_SPREAD, 0.95F, 0.72F);
    }

    private void tickEnd(ServerLevel level) {
        this.setMoveVelocity(Vec3.ZERO);
        this.owner.getNavigation().stop();
        if (this.stateTicks % 2 == 0) {
            this.emitEndParticles(level);
        }
        if (this.stateTicks >= SeraphimStats.ROAR_END_TICKS) {
            this.finishSkill();
        }
    }

    private void finishSkill() {
        this.cooldownTicks = SeraphimStats.ROAR_SKILL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.clearRuntimeState();
    }

    public void abort() {
        this.cooldownTicks = SeraphimStats.ROAR_SKILL_INITIAL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.clearRuntimeState();
    }

    public void reset() {
        this.abort();
    }

    private void clearRuntimeState() {
        this.active = false;
        this.state = RoarState.IDLE;
        this.stateTicks = 0;
        this.owner.setRoarSkillState(RoarState.IDLE.ordinal());
        this.owner.setRoarSkillStateTicks(0);
        this.hitThisCharge.clear();
        this.target = null;
        this.chargeDir = Vec3.ZERO;
        this.targetLostTicks = 0;
        this.effectTicks = 0;
        this.setMoveVelocity(Vec3.ZERO);
        this.owner.getNavigation().stop();
    }

    // ===== 目标选择 =====
    @Nullable
    private LivingEntity findNearestHostile(ServerLevel level, double range) {
        AABB box = this.owner.getBoundingBox().inflate(range);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != this.owner && DarkGoldTargeting.isHostileTarget(this.owner, e));
        LivingEntity nearest = null;
        int bestPriority = Integer.MAX_VALUE;
        double bestDistance = range * range;
        for (LivingEntity candidate : candidates) {
            double distSqr = candidate.distanceToSqr(this.owner);
            if (distSqr > range * range) {
                continue;
            }
            int priority = DarkGoldTargeting.targetPriority(this.owner, candidate);
            if (priority < bestPriority || (priority == bestPriority && distSqr < bestDistance)) {
                bestPriority = priority;
                bestDistance = distSqr;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private Vec3 targetCenter(LivingEntity entity) {
        return new Vec3(entity.getX(), entity.getY() + entity.getBbHeight() * 0.5D, entity.getZ());
    }

    private Vec3 desiredDirectionToTarget() {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.owner.getYRot());
        if (this.target == null) {
            return this.chargeDir.lengthSqr() > 1.0E-6D ? this.chargeDir : forward;
        }
        Vec3 from = this.lionCenter();
        Vec3 delta = this.targetCenter(this.target).subtract(from);
        if (delta.lengthSqr() < 1.0E-6D) {
            return this.chargeDir.lengthSqr() > 1.0E-6D ? this.chargeDir : forward;
        }
        return delta.normalize();
    }

    private void faceTarget(LivingEntity entity) {
        Vec3 from = this.lionCenter();
        Vec3 delta = this.targetCenter(entity).subtract(from);
        if (delta.lengthSqr() < 1.0E-6D) {
            return;
        }
        this.applyFacing(delta.normalize());
    }

    private void smoothFaceTarget(LivingEntity entity, float alpha) {
        Vec3 from = this.lionCenter();
        Vec3 delta = this.targetCenter(entity).subtract(from);
        if (delta.lengthSqr() < 1.0E-6D) {
            return;
        }
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float targetYaw = (float) (Mth.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(Mth.atan2(delta.y, horizontal) * (180.0D / Math.PI)));
        float yaw = Mth.rotLerp(alpha, this.owner.getYRot(), targetYaw);
        float pitch = Mth.lerp(alpha, this.owner.getXRot(), Mth.clamp(targetPitch, -80.0F, 80.0F));
        this.owner.setYRot(yaw);
        this.owner.setYHeadRot(yaw);
        this.owner.yBodyRot = yaw;
        this.owner.setXRot(pitch);
    }

    private void applyFacing(Vec3 dir) {
        double horizontal = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float yaw = (float) (Mth.atan2(dir.z, dir.x) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dir.y, horizontal) * (180.0D / Math.PI)));
        this.owner.setYRot(yaw);
        this.owner.setYHeadRot(yaw);
        this.owner.yBodyRot = yaw;
        this.owner.setXRot(Mth.clamp(pitch, -80.0F, 80.0F));
    }

    // 与客户端渲染变换一致：局部 (0, CENTER_Y, CENTER_Z) 先绕 X(-pitch) 再绕 Y(180 - yaw)
    private Vec3 lionCenter() {
        return lionCenterOf(this.owner);
    }

    public static Vec3 lionCenterOf(Entity entity) {
        double localY = SeraphimStats.ROAR_LION_CENTER_Y;
        double localZ = SeraphimStats.ROAR_LION_CENTER_Z;
        double pitchRad = Math.toRadians(-entity.getXRot());
        double y1 = localY * Math.cos(pitchRad) - localZ * Math.sin(pitchRad);
        double z1 = localY * Math.sin(pitchRad) + localZ * Math.cos(pitchRad);
        double yawRad = Math.toRadians(entity.getYRot());
        double xOff = z1 * Math.sin(yawRad);
        double zOff = -z1 * Math.cos(yawRad);
        return new Vec3(entity.getX() + xOff, entity.getY() + y1, entity.getZ() + zOff);
    }

    // ===== 速度-伤害公式与路径实体命中（与其他狮首技能共用 RoarSkillSupport） =====
    public static double computeChargeDamage(double actualSpeed) {
        return RoarSkillSupport.computeChargeDamage(actualSpeed);
    }

    private void applyPathDamage(ServerLevel level, Vec3 from, Vec3 to, double actualSpeed) {
        RoarSkillSupport.applyPathDamage(level, this.owner, from, to, actualSpeed,
                e -> e != this.owner && DarkGoldTargeting.isHostileTarget(this.owner, e),
                this.hitThisCharge);
    }

    private static Vec3 closestPointOnSegment(Vec3 point, Vec3 from, Vec3 to) {
        return RoarSkillSupport.closestPointOnSegment(point, from, to);
    }

    // ===== 沿途方块破坏：与玩家狮面首头颅共用同一套范围/硬度/保护事件判定 =====
    private void breakBlocksAlongPath(ServerLevel level, Vec3 from, Vec3 to) {
        RoarSkillSupport.breakBlocksAlongPath(level, this.owner, from, to);
    }

    // ===== 服务端粒子与冲击波视觉（数量克制，仅由附近客户端接收） =====
    private void emitRoarParticles(ServerLevel level) {
        RoarSkillSupport.emitRoarParticles(level, this.lionCenter(), this.stateTicks);
    }

    private void emitChargeTrailParticles(ServerLevel level, Vec3 center) {
        RoarSkillSupport.emitChargeTrailParticles(level, center, this.chargeDir, this.effectTicks);
    }

    private void emitPauseParticles(ServerLevel level) {
        RoarSkillSupport.emitPauseParticles(level, this.lionCenter(), this.effectTicks);
    }

    private void emitImpactEffects(ServerLevel level, Vec3 center) {
        RoarSkillSupport.emitImpactEffects(level, this.owner, center);
    }

    private void emitEndParticles(ServerLevel level) {
        RoarSkillSupport.emitEndParticles(level, this.lionCenter(), this.stateTicks);
    }
}
