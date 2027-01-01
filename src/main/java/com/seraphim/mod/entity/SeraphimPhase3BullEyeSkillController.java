package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.BullEyeShakePayload;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 第三阶段终极主动技能「牛眼·混沌虹蚀」服务端状态机：
// IDLE → EYE_OPEN(15) → CHARGING(30) → FIRING(100) → RECOVERY(20) → IDLE
// 服务器独占技能状态、净化/伤害吸收/吸血、光束起点方向与方块遮挡射线、多目标伤害结算、移动控制与屏幕震动发包
public final class SeraphimPhase3BullEyeSkillController {
    public enum BullEyeState {
        IDLE, EYE_OPEN, CHARGING, FIRING, RECOVERY;

        public static BullEyeState byId(int id) {
            BullEyeState[] values = values();
            return id >= 0 && id < values.length ? values[id] : IDLE;
        }

        public boolean locksMovement() {
            return this == EYE_OPEN || this == CHARGING || this == FIRING;
        }
    }

    public static final ResourceKey<DamageType> BULL_EYE_DAMAGE_TYPE = BullEyeSkillSupport.BULL_EYE_DAMAGE_TYPE;

    private final SeraphimPhase3Entity owner;
    private int cooldownTicks = SeraphimStats.BULL_EYE_SKILL_INITIAL_COOLDOWN_TICKS;
    private int idleScanCooldown;
    private boolean active;
    private BullEyeState state = BullEyeState.IDLE;
    private int stateTicks;
    @Nullable
    private LivingEntity target;
    private Vec3 moveVelocity = Vec3.ZERO;
    private float lastYaw;
    private float lastPitch;
    private float beamLength;
    private int lifestealTicks;
    private double intervalHealed;
    private int lastHealIntervalKey = -1;
    private final Set<UUID> hitThisInterval = new HashSet<>();
    // 激光逐刻累积的方块破坏进度（按硬度计量）；每次技能启动/结束/中断清空，避免残留到下一次
    private final Map<BlockPos, Float> blockBreakProgress = new HashMap<>();

    public SeraphimPhase3BullEyeSkillController(SeraphimPhase3Entity owner) {
        this.owner = owner;
    }

    public boolean isActive() {
        return this.active && this.state != BullEyeState.IDLE;
    }

    public BullEyeState getState() {
        return this.state;
    }

    // 睁眼/蓄力/射击期间由技能独占移动与朝向，RECOVERY 开始释放给原 AI 与飞行控制器
    public boolean isMovementControlling() {
        return this.active && this.state.locksMovement();
    }

    public Vec3 getMoveVelocity() {
        return this.moveVelocity;
    }

    public boolean isLifestealActive() {
        return this.lifestealTicks > 0;
    }

    private void setSkillVelocity(double vx, double vy, double vz) {
        this.moveVelocity = new Vec3(vx, vy, vz);
        if (this.owner.isNoGravity()) {
            this.owner.setDeltaMovement(vx, vy, vz);
        } else {
            Vec3 current = this.owner.getDeltaMovement();
            this.owner.setDeltaMovement(vx, current.y, vz);
        }
    }

    private void stopSkillMovement() {
        this.moveVelocity = Vec3.ZERO;
        if (this.owner.isNoGravity()) {
            this.owner.setDeltaMovement(Vec3.ZERO);
        } else {
            // 保留垂直速度由 travel() 正常叠加环境重力，不强制关闭重力
            Vec3 current = this.owner.getDeltaMovement();
            this.owner.setDeltaMovement(0.0D, current.y, 0.0D);
        }
        this.owner.getNavigation().stop();
    }

    public void tick(ServerLevel level) {
        if (this.lifestealTicks > 0) {
            --this.lifestealTicks;
        }
        if (!this.owner.isAlive() || this.owner.isDeadOrDying() || this.owner.isNoAi()
                || this.owner.isPhase3Awakening() || this.owner.isPhase3DeathActive()) {
            if (this.active) {
                this.abort(level);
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
            this.idleScanCooldown = SeraphimStats.BULL_EYE_IDLE_SCAN_INTERVAL_TICKS;
            if (this.owner.isDarkGoldFeathersCasting() || this.owner.getEagleEyeSkillTicks() > 0
                    || this.owner.isRoarSkillActive()) {
                return;
            }
            LivingEntity candidate = this.findNearestHostile(level, SeraphimStats.BULL_EYE_TRIGGER_RANGE);
            if (candidate != null) {
                this.startSkill(level, candidate);
            }
            return;
        }
        ++this.stateTicks;
        this.owner.setBullEyeStateTicks(this.stateTicks);
        switch (this.state) {
            case EYE_OPEN -> this.tickEyeOpen(level);
            case CHARGING -> this.tickCharging(level);
            case FIRING -> this.tickFiring(level);
            case RECOVERY -> this.tickRecovery(level);
            default -> this.abort(level);
        }
    }

    private void startSkill(ServerLevel level, LivingEntity initialTarget) {
        this.active = true;
        this.target = initialTarget;
        this.lastYaw = this.owner.getYRot();
        this.lastPitch = this.owner.getXRot();
        this.beamLength = 0.0F;
        this.hitThisInterval.clear();
        this.blockBreakProgress.clear();
        this.intervalHealed = 0.0D;
        this.lastHealIntervalKey = -1;
        this.lifestealTicks = SeraphimStats.BULL_EYE_BUFF_DURATION_TICKS;
        this.owner.setTarget(initialTarget);
        this.owner.setBullEyeBeamLength(0.0F);
        this.cleanseNegativeEffects();
        this.applyAbsorptionBuff();
        this.enterState(BullEyeState.EYE_OPEN);
        this.stopSkillMovement();
        this.broadcastShake(level, SeraphimStats.BULL_EYE_SHAKE_EYE_OPEN_AMPLITUDE,
                SeraphimStats.BULL_EYE_SHAKE_EYE_OPEN_TICKS);
        ModSounds.playAt(level, this.owner, ModSounds.THREE_HEAD_CHARGE, 1.0F, 0.78F);
        this.emitEyeOpenParticles(level);
    }

    private void enterState(BullEyeState next) {
        this.state = next;
        this.stateTicks = 0;
        this.owner.setBullEyeSkillState(next.ordinal());
        this.owner.setBullEyeStateTicks(0);
    }

    // ===== 仅清除负面效果，保留增益与自身技能增益；只在激活瞬间执行一次 =====
    private void cleanseNegativeEffects() {
        BullEyeSkillSupport.cleanseNegativeEffects(this.owner);
    }

    // ===== 原版伤害吸收：16 点（IV 级）封顶，不叠加、不降级覆盖其他来源更强的护盾 =====
    private void applyAbsorptionBuff() {
        BullEyeSkillSupport.applyAbsorptionBuff(this.owner);
    }

    // ===== 吸血：由实际有效伤害计算，供激光与残留增益期间近战共同调用，单间隔总治疗封顶 =====
    public void healFromLifesteal(float actualDamage) {
        if (actualDamage <= 0.0F || this.lifestealTicks <= 0) {
            return;
        }
        if (!this.owner.isAlive() || this.owner.isDeadOrDying()) {
            return;
        }
        float missing = this.owner.getMaxHealth() - this.owner.getHealth();
        if (missing <= 0.0F) {
            return;
        }
        int intervalKey = this.owner.tickCount / SeraphimStats.BULL_EYE_DAMAGE_INTERVAL_TICKS;
        if (intervalKey != this.lastHealIntervalKey) {
            this.lastHealIntervalKey = intervalKey;
            this.intervalHealed = 0.0D;
        }
        double heal = BullEyeSkillSupport.lifestealHealAmount(actualDamage, this.intervalHealed, missing);
        if (heal > 0.0D) {
            this.owner.heal((float) heal);
            this.intervalHealed += heal;
        }
    }

    private void resetLifestealIntervalForVolley() {
        this.intervalHealed = 0.0D;
        this.lastHealIntervalKey = -1;
    }

    private void refreshTarget(ServerLevel level, boolean search) {
        if (this.target != null && DarkGoldTargeting.isHostileTarget(this.owner, this.target)) {
            return;
        }
        this.target = null;
        this.owner.setTarget(null);
        if (search && (this.stateTicks <= 1 || this.stateTicks % 5 == 0)) {
            LivingEntity found = this.findNearestHostile(level, SeraphimStats.BULL_EYE_TARGET_SEARCH_RANGE);
            if (found != null) {
                this.target = found;
                this.owner.setTarget(found);
            }
        }
    }

    // ===== 睁眼：胸口牛眼缓慢张开，黑虹能量汇聚，实体保持静止 =====
    private void tickEyeOpen(ServerLevel level) {
        this.stopSkillMovement();
        this.refreshTarget(level, true);
        this.steerFacingTowards(this.target, SeraphimStats.BULL_EYE_MAX_TURN_DEGREES_PER_TICK);
        if (this.stateTicks % 2 == 0) {
            this.emitEyeOpenParticles(level);
        }
        if (this.stateTicks >= SeraphimStats.BULL_EYE_EYE_OPEN_TICKS) {
            this.enterState(BullEyeState.CHARGING);
            ModSounds.playAt(level, this.owner, ModSounds.DIVINE_CHARGE, 1.05F, 0.72F);
        }
    }

    // ===== 蓄力：多环旋转、前向聚能，平滑追踪目标并逐渐增强屏幕震动 =====
    private void tickCharging(ServerLevel level) {
        this.stopSkillMovement();
        this.refreshTarget(level, true);
        this.steerFacingTowards(this.target, SeraphimStats.BULL_EYE_MAX_TURN_DEGREES_PER_TICK);
        if (this.stateTicks % 2 == 0) {
            this.emitChargingParticles(level);
        }
        if ((this.stateTicks - 1) % SeraphimStats.BULL_EYE_SHAKE_CHARGE_INTERVAL_TICKS == 0) {
            float progress = Mth.clamp(this.stateTicks / (float) SeraphimStats.BULL_EYE_CHARGING_TICKS, 0.0F, 1.0F);
            float amplitude = Mth.lerp(progress, SeraphimStats.BULL_EYE_SHAKE_CHARGE_MIN_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_CHARGE_MAX_AMPLITUDE);
            this.broadcastShake(level, amplitude, SeraphimStats.BULL_EYE_SHAKE_CHARGE_DURATION_TICKS);
        }
        if (this.stateTicks >= SeraphimStats.BULL_EYE_CHARGING_TICKS) {
            this.enterState(BullEyeState.FIRING);
            this.owner.setBullEyeBeamLength(0.0F);
            this.broadcastShake(level, SeraphimStats.BULL_EYE_SHAKE_FIRE_BURST_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_FIRE_BURST_TICKS);
            ModSounds.playAt(level, this.owner, ModSounds.GOLDEN_BEAM, 1.35F, 0.68F);
        }
    }

    // ===== 射击：稳定黑核光束，逐刻方块射线遮挡与多目标贯穿伤害，慢速移动与平滑转向 =====
    private void tickFiring(ServerLevel level) {
        this.refreshTarget(level, true);
        this.steerFacingTowards(this.target, SeraphimStats.BULL_EYE_MAX_TURN_DEGREES_PER_TICK);
        Vec3 origin = this.eyeOrigin();
        Vec3 dir = Vec3.directionFromRotation(this.owner.getXRot(), this.owner.getYRot());
        Vec3 end = origin.add(dir.scale(SeraphimStats.BULL_EYE_BEAM_RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this.owner));
        boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
        double length = SeraphimStats.BULL_EYE_BEAM_RANGE;
        if (hitBlock) {
            length = Math.min(length, origin.distanceTo(blockHit.getLocation()));
        }
        this.beamLength = (float) length;
        this.owner.setBullEyeBeamLength(this.beamLength);
        this.applyFiringMovement();
        this.tickBlockBreaking(level, origin, dir, length);

        boolean damageTick = (this.stateTicks - 1) % SeraphimStats.BULL_EYE_DAMAGE_INTERVAL_TICKS == 0;
        boolean anyHit = false;
        if (damageTick) {
            this.hitThisInterval.clear();
            this.resetLifestealIntervalForVolley();
            anyHit = this.applyBeamDamage(level, origin, dir, length);
        }
        if ((this.stateTicks - 1) % SeraphimStats.BULL_EYE_SHAKE_FIRE_INTERVAL_TICKS == 0 && this.stateTicks > 1) {
            this.broadcastShake(level, SeraphimStats.BULL_EYE_SHAKE_FIRE_SUSTAIN_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_FIRE_SUSTAIN_TICKS);
        }
        if (damageTick && (anyHit || hitBlock)) {
            this.broadcastShake(level, SeraphimStats.BULL_EYE_SHAKE_HIT_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_HIT_TICKS);
        }
        if (this.stateTicks % 2 == 0) {
            Vec3 impactPoint = hitBlock ? blockHit.getLocation() : end;
            this.emitBeamMaintenanceParticles(level, origin, dir, length, impactPoint, hitBlock);
        }
        if (this.stateTicks >= SeraphimStats.BULL_EYE_FIRING_TICKS) {
            this.beginRecovery(level);
        }
    }

    // 沿当前光束实际照射路径逐刻累积方块硬度破坏：与玩家牛面头颅共用同一套规则
    private void tickBlockBreaking(ServerLevel level, Vec3 origin, Vec3 dir, double length) {
        BullEyeSkillSupport.tickBlockBreaking(level, this.owner, origin, dir, length, this.blockBreakProgress);
    }

    // 仅沿当前身体水平朝向以约 30% 移速缓慢推进；垂直方向交由 travel() 保留重力/飞行状态
    private void applyFiringMovement() {
        Vec3 forward = Vec3.directionFromRotation(0.0F, this.owner.getYRot());
        double vx = forward.x * SeraphimStats.BULL_EYE_SLOW_MOVE_SPEED;
        double vz = forward.z * SeraphimStats.BULL_EYE_SLOW_MOVE_SPEED;
        double vy = 0.0D;
        if (this.owner.isNoGravity()) {
            // 飞行中只做轻微缓慢的高度调整，不强制关闭重力也不瞬移
            if (this.target != null) {
                double targetY = this.target.getY() + this.target.getBbHeight() * 0.5D;
                double deltaY = targetY - this.eyeOrigin().y;
                if (Math.abs(deltaY) > 0.6D) {
                    vy = Mth.clamp(deltaY * 0.05D, -SeraphimStats.BULL_EYE_AIR_VERTICAL_ADJUST_SPEED,
                            SeraphimStats.BULL_EYE_AIR_VERTICAL_ADJUST_SPEED);
                }
            }
        }
        this.setSkillVelocity(vx, vy, vz);
    }

    private boolean applyBeamDamage(ServerLevel level, Vec3 origin, Vec3 dir, double length) {
        return BullEyeSkillSupport.applyBeamDamage(level, this.owner, origin, dir, length, this.hitThisInterval,
                e -> DarkGoldTargeting.isHostileTarget(this.owner, e), this::healFromLifesteal);
    }

    private void beginRecovery(ServerLevel level) {
        this.enterState(BullEyeState.RECOVERY);
        this.target = null;
        this.owner.setTarget(null);
        this.owner.setDeltaMovement(Vec3.ZERO);
        this.moveVelocity = Vec3.ZERO;
        this.owner.getNavigation().stop();
        ModSounds.playAt(level, this.owner, ModSounds.WING_SPREAD, 0.95F, 0.74F);
    }

    // ===== 收束：光束收束与几何消散由客户端读取状态/刻数播放，实体恢复正常移动与 AI =====
    private void tickRecovery(ServerLevel level) {
        this.moveVelocity = Vec3.ZERO;
        if (this.stateTicks % 2 == 0) {
            this.emitRecoveryParticles(level);
        }
        if (this.stateTicks >= SeraphimStats.BULL_EYE_RECOVERY_TICKS) {
            this.finishSkill();
        }
    }

    private void finishSkill() {
        this.cooldownTicks = SeraphimStats.BULL_EYE_SKILL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.clearRuntimeState();
    }

    public void abort(ServerLevel level) {
        this.cooldownTicks = SeraphimStats.BULL_EYE_SKILL_INITIAL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.lifestealTicks = 0;
        this.clearRuntimeState();
        this.sendShakeStop(level);
    }

    public void reset() {
        this.cooldownTicks = SeraphimStats.BULL_EYE_SKILL_INITIAL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.lifestealTicks = 0;
        this.clearRuntimeState();
    }

    public void resetAndStopShake(ServerLevel level) {
        this.reset();
        this.sendShakeStop(level);
    }

    private void clearRuntimeState() {
        this.active = false;
        this.state = BullEyeState.IDLE;
        this.stateTicks = 0;
        this.target = null;
        this.beamLength = 0.0F;
        this.hitThisInterval.clear();
        this.blockBreakProgress.clear();
        this.intervalHealed = 0.0D;
        this.lastHealIntervalKey = -1;
        this.moveVelocity = Vec3.ZERO;
        this.owner.setBullEyeSkillState(BullEyeState.IDLE.ordinal());
        this.owner.setBullEyeStateTicks(0);
        this.owner.setBullEyeBeamLength(0.0F);
        this.owner.setDeltaMovement(Vec3.ZERO);
        this.owner.getNavigation().stop();
    }

    // ===== 胸口牛眼世界坐标：模型局部点 (0,2.5,-1.125) 按身体朝向/俯仰变换，与客户端渲染坐标一致 =====
    public Vec3 eyeOrigin() {
        return BullEyeSkillSupport.eyeOrigin(this.owner, SeraphimStats.BULL_EYE_LOCAL_X,
                SeraphimStats.BULL_EYE_LOCAL_Y, SeraphimStats.BULL_EYE_LOCAL_Z);
    }

    // 平滑转向：在上一刻朝向基础上按最大角速度逼近目标方向，避免瞬间大角度跳转
    private void steerFacingTowards(@Nullable LivingEntity trackTarget, double maxTurnDegrees) {
        float newYaw = this.lastYaw;
        float newPitch = this.lastPitch;
        if (trackTarget != null) {
            Vec3 from = this.eyeOrigin();
            Vec3 delta = trackTarget.getBoundingBox().getCenter().subtract(from);
            if (delta.lengthSqr() > 1.0E-6D) {
                double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
                double desiredYaw = Math.toDegrees(Math.atan2(-delta.x, delta.z));
                double desiredPitch = -Math.toDegrees(Math.atan2(delta.y, Math.max(horizontal, 1.0E-6D)));
                double yawDelta = Mth.wrapDegrees((float) (desiredYaw - newYaw));
                double pitchDelta = Mth.wrapDegrees((float) (desiredPitch - newPitch));
                newYaw += (float) Mth.clamp(yawDelta, -maxTurnDegrees, maxTurnDegrees);
                newPitch += (float) Mth.clamp(pitchDelta, -maxTurnDegrees, maxTurnDegrees);
                newPitch = Mth.clamp(newPitch, -80.0F, 80.0F);
            }
        }
        this.applyFacing(newYaw, newPitch);
    }

    private void applyFacing(float newYaw, float newPitch) {
        float prevYaw = this.lastYaw;
        float prevPitch = this.lastPitch;
        this.lastYaw = newYaw;
        this.lastPitch = newPitch;
        this.owner.setYRot(newYaw);
        this.owner.setYBodyRot(newYaw);
        this.owner.setYHeadRot(newYaw);
        this.owner.setXRot(newPitch);
        this.owner.yRotO = prevYaw;
        this.owner.yBodyRotO = prevYaw;
        this.owner.yHeadRotO = prevYaw;
        this.owner.xRotO = prevPitch;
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

    // ===== 屏幕震动：距离衰减到 32 格内玩家，低频率脉冲发送，不在每刻全员广播 =====
    private void broadcastShake(ServerLevel level, float baseAmplitude, int durationTicks) {
        BullEyeSkillSupport.broadcastShake(level, this.owner, baseAmplitude, durationTicks);
    }

    private void sendShakeStop(ServerLevel level) {
        BullEyeSkillSupport.sendShakeStop(level, this.owner);
    }

    // ===== 服务端粒子（少量、有节制） =====
    private void emitEyeOpenParticles(ServerLevel level) {
        BullEyeSkillSupport.emitEyeOpenParticles(level, this.owner, this.eyeOrigin());
    }

    private void emitChargingParticles(ServerLevel level) {
        float progress = Mth.clamp(this.stateTicks / (float) SeraphimStats.BULL_EYE_CHARGING_TICKS, 0.0F, 1.0F);
        BullEyeSkillSupport.emitChargingParticles(level, this.owner, this.eyeOrigin(), progress, this.stateTicks);
    }

    private void emitBeamMaintenanceParticles(ServerLevel level, Vec3 origin, Vec3 dir, double length,
                                              Vec3 impactPoint, boolean hitBlock) {
        BullEyeSkillSupport.emitBeamMaintenanceParticles(level, this.owner, origin, dir, length, impactPoint, hitBlock);
    }

    private void emitEntityHitParticles(ServerLevel level, Vec3 hitPos) {
        BullEyeSkillSupport.emitEntityHitParticles(level, hitPos);
    }

    private void emitRecoveryParticles(ServerLevel level) {
        float progress = Mth.clamp(this.stateTicks / (float) SeraphimStats.BULL_EYE_RECOVERY_TICKS, 0.0F, 1.0F);
        BullEyeSkillSupport.emitRecoveryParticles(level, this.eyeOrigin(), progress, this.stateTicks);
    }
}
