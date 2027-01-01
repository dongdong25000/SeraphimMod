package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 「鹰首·万目天视」服务端控制器：独立于 AI Goal，不占用移动/近战/匕首雨/太阳精灵
// 负责冷却、目标扫描与锁定、鹰眼印记、每眼注视方向同步、齐射射线命中与伤害、结束清理
// 通过 EagleEyeCaster 适配器同时服务 BOSS 第三阶段与玩家鹰面头颅，两者共用全部数值与结算逻辑
public class EagleEyeSkillController {
    private static final class LockState {
        final UUID uuid;
        final LivingEntity target;
        int lockTicks;
        boolean locked;

        LockState(LivingEntity target) {
            this.uuid = target.getUUID();
            this.target = target;
        }
    }

    private final EagleEyeCaster caster;
    // BOSS 在空闲时自动扫描并开始技能；玩家鹰面头颅由物品主动触发，不参与空闲自动施法
    private final boolean autoScan;
    private final List<LockState> locks = new ArrayList<>();
    private final EagleEyeLayout.EyeGaze[] gazeScratch = new EagleEyeLayout.EyeGaze[EagleEyeLayout.TOTAL_EYES];
    private int cooldownTicks = SeraphimStats.EAGLE_EYE_SKILL_COOLDOWN_TICKS;
    private int idleScanCooldown;
    private boolean active;
    private int skillTick;
    private int nextScanTick;
    private int nextGazeSyncTick;
    private int nextVoilleyIndex;
    private boolean gazeEmpty = true;

    // BOSS 第三阶段入口：保持原有构造与全部行为不变
    public EagleEyeSkillController(SeraphimPhase3Entity owner) {
        this(new BossCaster(owner), true);
    }

    // 玩家鹰面头颅等主动施法入口：autoScan=false 时仅由 startCast 显式启动
    public EagleEyeSkillController(EagleEyeCaster caster, boolean autoScan) {
        this.caster = caster;
        this.autoScan = autoScan;
        for (int i = 0; i < this.gazeScratch.length; ++i) {
            this.gazeScratch[i] = new EagleEyeLayout.EyeGaze();
        }
    }

    public boolean isActive() {
        return this.active;
    }

    // 主动施法：无论当前是否有目标都进入技能流程（无目标时眼轮仍会扫描并在后续锁定进入范围的目标）
    public void startCast(ServerLevel level) {
        if (!this.active && this.caster.isValidCaster()) {
            this.start(level);
        }
    }

    public void tick(ServerLevel level) {
        if (!this.caster.isValidCaster()) {
            if (this.active) {
                this.abort();
            }
            return;
        }
        if (!this.autoScan) {
            if (this.active) {
                this.tickActive(level);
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
            this.idleScanCooldown = 10;
            if (this.caster instanceof BossCaster bossCaster
                    && (bossCaster.owner.isBullEyeSkillActive() || bossCaster.owner.isRoarSkillActive())) {
                return;
            }
            if (this.findInitialTarget(level)) {
                this.start(level);
            }
            return;
        }
        this.tickActive(level);
    }

    // 目标死亡/区块卸载/世界切换/苏醒/死亡/读档/移除时清理全部临时状态
    public void reset() {
        this.active = false;
        this.skillTick = 0;
        this.cooldownTicks = SeraphimStats.EAGLE_EYE_SKILL_COOLDOWN_TICKS;
        this.idleScanCooldown = 0;
        this.nextScanTick = 0;
        this.nextGazeSyncTick = 0;
        this.nextVoilleyIndex = 0;
        this.locks.clear();
        this.gazeEmpty = true;
        this.locksDirty = false;
        this.caster.setSkillTicks(0);
        this.caster.setGaze("");
        this.caster.setRays("");
    }

    // 技能进行中被打断（死亡/苏醒/移除）：立即清空视觉同步并取消锁定关系，不触碰目标身上的原版发光
    public void abort() {
        this.reset();
    }

    private boolean findInitialTarget(ServerLevel level) {
        return !this.collectCandidates(level).isEmpty();
    }

    private void start(ServerLevel level) {
        this.active = true;
        this.skillTick = 0;
        this.nextScanTick = SeraphimStats.EAGLE_EYE_SCAN_START_TICK;
        this.nextGazeSyncTick = SeraphimStats.EAGLE_EYE_SCAN_START_TICK;
        this.nextVoilleyIndex = 0;
        this.locks.clear();
        this.gazeEmpty = true;
        this.caster.setGaze("");
        this.caster.setRays("");
        this.caster.setSkillTicks(1);
        ModSounds.playAt(level, this.caster.entity(), ModSounds.THREE_HEAD_CHARGE, 0.9F, 1.3F);
    }

    private void tickActive(ServerLevel level) {
        ++this.skillTick;
        if (this.skillTick > SeraphimStats.EAGLE_EYE_SKILL_TOTAL_TICKS) {
            this.finish(level);
            return;
        }
        this.caster.setSkillTicks(Math.min(this.skillTick, SeraphimStats.EAGLE_EYE_SKILL_TOTAL_TICKS));
        if (this.skillTick >= SeraphimStats.EAGLE_EYE_SKILL_TOTAL_TICKS) {
            return;
        }

        if (this.locksDirty) {
            this.locksDirty = false;
            this.syncGaze(level);
        }
        if (this.skillTick >= SeraphimStats.EAGLE_EYE_SCAN_START_TICK
                && this.skillTick <= this.minCloseStartTick()) {
            if (this.skillTick >= this.nextScanTick) {
                this.nextScanTick = this.skillTick + SeraphimStats.EAGLE_EYE_SCAN_INTERVAL_TICKS;
                this.updateScan(level);
            }
            this.tickLocks(level);
            if (this.locks.isEmpty()) {
                if (!this.gazeEmpty) {
                    this.gazeEmpty = true;
                    this.caster.setGaze("");
                }
            } else if (this.skillTick >= this.nextGazeSyncTick) {
                this.nextGazeSyncTick = this.skillTick + SeraphimStats.EAGLE_EYE_GAZE_SYNC_INTERVAL_TICKS;
                this.syncGaze(level);
            }
        }
        while (this.nextVoilleyIndex < SeraphimStats.EAGLE_EYE_VOLLEY_TICKS.length
                && this.skillTick >= SeraphimStats.EAGLE_EYE_VOLLEY_TICKS[this.nextVoilleyIndex]) {
            this.fireVolley(level, this.nextVoilleyIndex);
            ++this.nextVoilleyIndex;
        }
    }

    private static int minCloseStartTick() {
        int min = Integer.MAX_VALUE;
        for (int start : SeraphimStats.EAGLE_EYE_RING_CLOSE_START) {
            min = Math.min(min, start);
        }
        return min;
    }

    private void finish(ServerLevel level) {
        this.active = false;
        this.skillTick = 0;
        this.cooldownTicks = SeraphimStats.EAGLE_EYE_SKILL_COOLDOWN_TICKS;
        this.locks.clear();
        this.gazeEmpty = true;
        this.caster.setSkillTicks(0);
        this.caster.setGaze("");
        this.caster.setRays("");
        this.locksDirty = false;
        ModSounds.playAt(level, this.caster.entity(), ModSounds.WING_SPREAD, 0.7F, 1.35F);
    }

    private boolean locksDirty;

    private List<LivingEntity> collectCandidates(ServerLevel level) {
        Entity center = this.caster.entity();
        double range = SeraphimStats.EAGLE_EYE_SCAN_RANGE;
        double rangeSq = range * range;
        AABB area = center.getBoundingBox().inflate(range, range, range);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> this.caster.isValidTarget(entity)
                        && entity.distanceToSqr(center) <= rangeSq);
        candidates.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)));
        return candidates;
    }

    private void updateScan(ServerLevel level) {
        List<LivingEntity> candidates = this.collectCandidates(level);
        int limit = Math.min(candidates.size(), SeraphimStats.EAGLE_EYE_MAX_TARGETS);
        List<LockState> next = new ArrayList<>(limit);
        for (int i = 0; i < limit; ++i) {
            LivingEntity candidate = candidates.get(i);
            LockState existing = this.findLock(candidate.getUUID());
            if (existing != null && existing.target == candidate) {
                next.add(existing);
            } else {
                next.add(new LockState(candidate));
            }
        }
        if (!this.sameLocks(next)) {
            this.locks.clear();
            this.locks.addAll(next);
            this.locksDirty = true;
        }
    }

    private boolean sameLocks(List<LockState> next) {
        if (next.size() != this.locks.size()) {
            return false;
        }
        for (int i = 0; i < next.size(); ++i) {
            if (next.get(i).target != this.locks.get(i).target) {
                return false;
            }
        }
        return true;
    }

    @Nullable
    private LockState findLock(UUID uuid) {
        for (LockState lock : this.locks) {
            if (lock.uuid.equals(uuid)) {
                return lock;
            }
        }
        return null;
    }

    private void tickLocks(ServerLevel level) {
        for (int i = this.locks.size() - 1; i >= 0; --i) {
            LockState lock = this.locks.get(i);
            if (!this.isLockValid(level, lock)) {
                this.locks.remove(i);
                this.locksDirty = true;
                continue;
            }
            if (lock.lockTicks < SeraphimStats.EAGLE_EYE_LOCK_TICKS) {
                ++lock.lockTicks;
            }
            if (!lock.locked && lock.lockTicks >= SeraphimStats.EAGLE_EYE_LOCK_TICKS) {
                lock.locked = true;
                this.applyEagleMark(lock.target);
                this.locksDirty = true;
            } else if (lock.locked && this.skillTick % SeraphimStats.EAGLE_EYE_MARK_REFRESH_TICKS == 0) {
                this.refreshEagleMark(lock.target);
            }
        }
    }

    private boolean isLockValid(ServerLevel level, LockState lock) {
        LivingEntity target = lock.target;
        if (target == null || target.isRemoved() || !target.isAlive() || target.level() != level) {
            return false;
        }
        if (!this.caster.isValidTarget(target)) {
            return false;
        }
        double range = SeraphimStats.EAGLE_EYE_SCAN_RANGE;
        return target.distanceToSqr(this.caster.entity()) <= range * range;
    }

    // 只追加/刷新本技能施加的原版发光，不缩短其他来源更长的发光，也永不主动移除发光
    private void applyEagleMark(LivingEntity target) {
        MobEffectInstance existing = target.getEffect(MobEffects.GLOWING);
        if (existing != null && existing.getDuration() >= SeraphimStats.EAGLE_EYE_MARK_GLOWING_TICKS) {
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                SeraphimStats.EAGLE_EYE_MARK_GLOWING_TICKS, 0, true, true), this.caster.entity());
    }

    private void refreshEagleMark(LivingEntity target) {
        MobEffectInstance existing = target.getEffect(MobEffects.GLOWING);
        if (existing != null) {
            return;
        }
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING,
                SeraphimStats.EAGLE_EYE_MARK_GLOWING_TICKS, 0, true, true), this.caster.entity());
    }

    // 每只眼睛按轮询归属到不同目标；同一目标可被多眼共同注视，方向由服务端实际选定目标计算
    private void syncGaze(ServerLevel level) {
        if (this.locks.isEmpty()) {
            if (!this.gazeEmpty) {
                this.gazeEmpty = true;
                this.caster.setGaze("");
            }
            return;
        }
        boolean anyValid = false;
        for (int eye = 0; eye < EagleEyeLayout.TOTAL_EYES; ++eye) {
            LockState lock = this.locks.get(eye % this.locks.size());
            if (!this.isLockValid(level, lock)) {
                this.gazeScratch[eye].set(0, 0.0F, 0.0F);
                continue;
            }
            LivingEntity target = lock.target;
            Vec3 eyePos = this.caster.eyeCenterWorld(eye);
            Vec3 targetPoint = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ());
            Vec3 worldDir = targetPoint.subtract(eyePos);
            if (worldDir.lengthSqr() < 1.0E-5D) {
                this.gazeScratch[eye].set(0, 0.0F, 0.0F);
                continue;
            }
            Vec3 localDir = EagleEyeLayout.worldToModelDirection(this.caster.yawDegrees(), worldDir);
            this.gazeScratch[eye].set(lock.locked ? 2 : 1,
                    EagleEyeLayout.gazeYawDegrees(localDir),
                    EagleEyeLayout.gazePitchDegrees(localDir));
            anyValid = true;
        }
        if (!anyValid) {
            if (!this.gazeEmpty) {
                this.gazeEmpty = true;
                this.caster.setGaze("");
            }
            return;
        }
        this.gazeEmpty = false;
        this.caster.setGaze(EagleEyeLayout.encodeGaze(this.gazeScratch));
    }

    // 一次齐射：仅指定环及以内的眼睛参与（内环→内环+中环→全部三环）；
    // 所有有效光束都生成视觉射线，伤害按目标聚合命中数后每目标只结算一次，避免无敌帧吞伤害
    private void fireVolley(ServerLevel level, int volleyIndex) {
        if (this.locks.isEmpty()) {
            return;
        }
        int maxRing = SeraphimStats.EAGLE_EYE_VOLLEY_MAX_RING[
                Math.min(volleyIndex, SeraphimStats.EAGLE_EYE_VOLLEY_MAX_RING.length - 1)];
        List<EagleEyeLayout.RayVisual> rays = new ArrayList<>(EagleEyeLayout.TOTAL_EYES);
        Map<UUID, Integer> hitCounts = new HashMap<>();
        Map<UUID, LockState> hitLocks = new HashMap<>();
        Map<UUID, Vec3> impactPoints = new HashMap<>();
        double maxRayDistance = SeraphimStats.EAGLE_EYE_SCAN_RANGE + SeraphimStats.EAGLE_EYE_RAY_RANGE_PADDING;
        double maxRayDistanceSq = maxRayDistance * maxRayDistance;
        Entity source = this.caster.entity();

        for (int eye = 0; eye < EagleEyeLayout.TOTAL_EYES; ++eye) {
            if (EagleEyeLayout.EYE_RING[eye] > maxRing) {
                continue;
            }
            LockState lock = this.locks.get(eye % this.locks.size());
            if (lock == null || !lock.locked || !this.isLockValid(level, lock)) {
                continue;
            }
            LivingEntity target = lock.target;
            Vec3 origin = this.caster.eyeCenterWorld(eye);
            Vec3 targetPoint = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ());
            double distanceSq = origin.distanceToSqr(targetPoint);
            if (distanceSq > maxRayDistanceSq || distanceSq < 1.0E-4D) {
                continue;
            }
            ClipContext clip = new ClipContext(origin, targetPoint,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, source);
            BlockHitResult blockHit = level.clip(clip);
            boolean blocked = blockHit.getType() != HitResult.Type.MISS;
            Vec3 endpoint = blocked ? blockHit.getLocation() : targetPoint;
            rays.add(new EagleEyeLayout.RayVisual(this.skillTick, eye, endpoint.x, endpoint.y, endpoint.z));

            if (blocked) {
                continue;
            }
            hitCounts.merge(lock.uuid, 1, Integer::sum);
            hitLocks.putIfAbsent(lock.uuid, lock);
            impactPoints.putIfAbsent(lock.uuid, endpoint);
        }
        this.caster.setRays(rays.isEmpty() ? "" : EagleEyeLayout.encodeRays(this.skillTick, rays));
        // 齐射结束后按目标命中数聚合结算：5 + (实际命中光束数 - 1) × 1，不设上限
        for (Map.Entry<UUID, Integer> entry : hitCounts.entrySet()) {
            LockState lock = hitLocks.get(entry.getKey());
            if (lock == null || !this.isLockValid(level, lock)) {
                continue;
            }
            int hits = entry.getValue();
            double totalDamage = SeraphimStats.EAGLE_EYE_RAY_DAMAGE
                    + (hits - 1) * SeraphimStats.EAGLE_EYE_RAY_EXTRA_DAMAGE_PER_HIT;
            // 施法者归属：BOSS 沿用 indirectMagic(boss, boss)，玩家头颅为 indirectMagic(player, player)
            lock.target.hurt(source.damageSources().indirectMagic(source, source), (float) totalDamage);
        }
        for (Vec3 point : impactPoints.values()) {
            spawnImpactParticles(level, point);
        }
        ModSounds.playAt(level, source, ModSounds.GOLDEN_BEAM, 1.0F, 1.25F);
    }

    private static void spawnImpactParticles(ServerLevel level, Vec3 point) {
        DustParticleOptions gold = Phase3BreakdownWeaponEntity.GOLD_DUST;
        DustParticleOptions dark = Phase3BreakdownWeaponEntity.DARK_DUST;
        level.sendParticles(dark, point.x, point.y, point.z, 4, 0.14D, 0.14D, 0.14D, 0.02D);
        level.sendParticles(gold, point.x, point.y, point.z, 4, 0.11D, 0.11D, 0.11D, 0.02D);
    }

    // BOSS 第三阶段施法者适配：所有调用均保持原控制器对 SeraphimPhase3Entity 的直接行为
    private static final class BossCaster implements EagleEyeCaster {
        private final SeraphimPhase3Entity owner;

        BossCaster(SeraphimPhase3Entity owner) {
            this.owner = owner;
        }

        @Override
        public Entity entity() {
            return this.owner;
        }

        @Override
        public boolean isValidCaster() {
            return this.owner.isAlive() && !this.owner.isPhase3Awakening()
                    && !this.owner.isPhase3DeathActive() && !this.owner.isNoAi();
        }

        @Override
        public Vec3 eyeCenterWorld(int eye) {
            return EagleEyeLayout.eyeCenterWorld(this.owner, eye);
        }

        @Override
        public float yawDegrees() {
            return this.owner.getYRot();
        }

        @Override
        public boolean isValidTarget(LivingEntity candidate) {
            return candidate != this.owner && DarkGoldTargeting.isHostileTarget(this.owner, candidate);
        }

        @Override
        public void setSkillTicks(int ticks) {
            this.owner.setEagleEyeSkillTicks(ticks);
        }

        @Override
        public void setGaze(String encoded) {
            this.owner.setEagleEyeGaze(encoded);
        }

        @Override
        public void setRays(String encoded) {
            this.owner.setEagleEyeRays(encoded);
        }
    }
}
