package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// 三首协同审判的单道能量射线：延迟到点后在服务端从对应头颅发射，瞬时判定最近有效目标，命中后触发该射线的特殊效果与头颅反馈
// 通用于 BOSS 三首技能与玩家头颅道具：BOSS 施法者沿头颅位置/索敌方向发射，其他施法者（玩家）从眼睛位置沿当前视角方向发射，其余参数与特效完全一致
public class TriHeadBeamEntity extends Entity {
    public static final int TYPE_GOLD = 0;
    public static final int TYPE_WHITE = 1;
    public static final int TYPE_CRIMSON = 2;
    public static final int TYPE_DARK = 3;

    public static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.78F, 0.35F), 1.5F);
    public static final DustParticleOptions WHITE_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.97F, 0.9F), 1.4F);
    public static final DustParticleOptions CRIMSON_DUST =
            new DustParticleOptions(new Vector3f(0.9F, 0.15F, 0.2F), 1.5F);

    private static final EntityDataAccessor<Integer> DATA_TYPE =
            SynchedEntityData.defineId(TriHeadBeamEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_FIRED =
            SynchedEntityData.defineId(TriHeadBeamEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Vector3f> DATA_ORIGIN =
            SynchedEntityData.defineId(TriHeadBeamEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Vector3f> DATA_END =
            SynchedEntityData.defineId(TriHeadBeamEntity.class, EntityDataSerializers.VECTOR3);

    @Nullable
    private LivingEntity owner;
    @Nullable
    private UUID ownerUuid;
    @Nullable
    private LivingEntity fallbackTarget;
    private int delayTicks;
    private int firedTick = -1;
    private int clientFiredTick = -1;
    // ===== 黑暗终审（TYPE_DARK）服务端临时状态 =====
    @Nullable
    private UUID lockedTargetUuid;
    private Vec3 lockedDirection = Vec3.ZERO;
    private final Map<Integer, Integer> darkLastHitTicks = new HashMap<>();
    private boolean darkFinaleRegistered;

    public TriHeadBeamEntity(EntityType<? extends TriHeadBeamEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    public static TriHeadBeamEntity spawn(ServerLevel level, SeraphimEntity owner, int type, int delayTicks,
                                           @Nullable LivingEntity target) {
        TriHeadBeamEntity beam = new TriHeadBeamEntity(ModEntities.TRI_HEAD_BEAM.get(), level);
        beam.owner = owner;
        beam.ownerUuid = owner.getUUID();
        beam.fallbackTarget = target;
        beam.delayTicks = delayTicks;
        beam.setBeamType(type);
        Vec3 origin = SeraphimHeadPositions.get(owner, headForType(type));
        beam.setPos(origin.x, origin.y, origin.z);
        beam.setOrigin(origin);
        beam.setEnd(origin);
        level.addFreshEntity(beam);
        return beam;
    }

    // 玩家头颅道具入口：与三首协同审判共用同一光束实体与全部伤害/特效参数，无延迟，由施法者眼睛位置沿当前视角方向发射
    public static TriHeadBeamEntity spawnFromCaster(ServerLevel level, LivingEntity caster, int type) {
        TriHeadBeamEntity beam = new TriHeadBeamEntity(ModEntities.TRI_HEAD_BEAM.get(), level);
        beam.owner = caster;
        beam.ownerUuid = caster.getUUID();
        beam.fallbackTarget = null;
        beam.delayTicks = 0;
        beam.setBeamType(type);
        Vec3 origin = caster.getEyePosition();
        beam.setPos(origin.x, origin.y, origin.z);
        beam.setOrigin(origin);
        beam.setEnd(origin);
        level.addFreshEntity(beam);
        return beam;
    }

    // 黑暗终审：从胸口黑金眼睛发射的巨型追踪激光，延迟到三束头部激光全部结束后启动
    public static TriHeadBeamEntity spawnDarkFinale(ServerLevel level, SeraphimEntity owner, int delayTicks,
                                                    @Nullable LivingEntity target) {
        TriHeadBeamEntity beam = new TriHeadBeamEntity(ModEntities.TRI_HEAD_BEAM.get(), level);
        beam.owner = owner;
        beam.ownerUuid = owner.getUUID();
        beam.fallbackTarget = target;
        beam.delayTicks = delayTicks;
        beam.setBeamType(TYPE_DARK);
        Vec3 origin = SeraphimHeadPositions.getChestEye(owner);
        beam.setPos(origin.x, origin.y, origin.z);
        beam.setOrigin(origin);
        beam.setEnd(origin);
        if (level.addFreshEntity(beam)) {
            beam.darkFinaleRegistered = true;
            owner.beginDarkFinale(beam);
        }
        return beam;
    }

    // 光束移除（正常结束/提前清理）时释放占用标记，恢复炽天使其他技能
    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (this.darkFinaleRegistered) {
            this.darkFinaleRegistered = false;
            if (this.owner instanceof SeraphimEntity seraphim) {
                seraphim.endDarkFinale(this);
            }
        }
    }

    public static int headForType(int type) {
        return switch (type) {
            case TYPE_GOLD -> SeraphimHeadPositions.HEAD_LEFT;
            case TYPE_CRIMSON -> SeraphimHeadPositions.HEAD_RIGHT;
            default -> SeraphimHeadPositions.HEAD_CENTER;
        };
    }

    public int getBeamType() {
        return this.entityData.get(DATA_TYPE);
    }

    private void setBeamType(int type) {
        this.entityData.set(DATA_TYPE, type);
    }

    public boolean isFired() {
        return this.entityData.get(DATA_FIRED);
    }

    private void setFired(boolean fired) {
        this.entityData.set(DATA_FIRED, fired);
    }

    public Vec3 getOrigin() {
        Vector3f v = this.entityData.get(DATA_ORIGIN);
        return new Vec3(v.x, v.y, v.z);
    }

    private void setOrigin(Vec3 origin) {
        this.entityData.set(DATA_ORIGIN, new Vector3f((float) origin.x, (float) origin.y, (float) origin.z));
    }

    public Vec3 getEnd() {
        Vector3f v = this.entityData.get(DATA_END);
        return new Vec3(v.x, v.y, v.z);
    }

    private void setEnd(Vec3 end) {
        this.entityData.set(DATA_END, new Vector3f((float) end.x, (float) end.y, (float) end.z));
    }

    // 客户端用于计算光束视觉年龄（相对同步到 FIRED 的那一帧）
    public int getClientFiredTick() {
        return this.clientFiredTick;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_TYPE, TYPE_GOLD);
        builder.define(DATA_FIRED, false);
        builder.define(DATA_ORIGIN, new Vector3f());
        builder.define(DATA_END, new Vector3f());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            if (this.isFired() && this.clientFiredTick < 0) {
                this.clientFiredTick = this.tickCount;
            }
            return;
        }
        boolean darkFinale = this.getBeamType() == TYPE_DARK;
        if (!this.isFired()) {
            LivingEntity owner = this.resolveOwner(serverLevel);
            if (owner == null || !owner.isAlive() || owner.isDeadOrDying()) {
                this.discard();
                return;
            }
            this.owner = owner;
            SeraphimEntity seraphimOwner = owner instanceof SeraphimEntity seraphim ? seraphim : null;
            if (darkFinale) {
                if (seraphimOwner == null) {
                    this.discard();
                    return;
                }
                Vec3 origin = SeraphimHeadPositions.getChestEye(seraphimOwner);
                this.setPos(origin.x, origin.y, origin.z);
                this.setOrigin(origin);
                this.setEnd(origin);
                if (this.tickCount <= this.delayTicks) {
                    this.spawnDarkChargeParticles(serverLevel, origin);
                    return;
                }
                this.fireDark(serverLevel, seraphimOwner, origin);
                return;
            }
            int type = this.getBeamType();
            // BOSS 光束从对应头颅发出；玩家头颅道具的光束从施法者眼睛位置发出
            Vec3 origin = seraphimOwner != null
                    ? SeraphimHeadPositions.get(seraphimOwner, headForType(type))
                    : owner.getEyePosition();
            if (this.tickCount <= this.delayTicks) {
                // 汇聚粒子仅用于 BOSS 蓄力阶段，玩家侧由物品的弓蓄力动画/姿势表现
                if (seraphimOwner != null) {
                    this.spawnGatherParticles(serverLevel, origin, type);
                }
                return;
            }
            this.fire(serverLevel, owner, origin);
            return;
        }
        if (this.firedTick < 0) {
            this.firedTick = this.tickCount;
        }
        if (darkFinale) {
            this.tickDarkFinale(serverLevel);
        }
        int lifetime = darkFinale
                ? SeraphimStats.TRI_HEAD_DARK_LIFETIME_TICKS : SeraphimStats.TRI_HEAD_BEAM_LIFETIME_TICKS;
        if (this.tickCount - this.firedTick >= lifetime) {
            this.darkLastHitTicks.clear();
            this.lockedTargetUuid = null;
            this.lockedDirection = Vec3.ZERO;
            this.discard();
        }
    }

    @Nullable
    private LivingEntity resolveOwner(ServerLevel level) {
        if (this.owner != null && this.owner.isAlive()) {
            return this.owner;
        }
        if (this.ownerUuid != null) {
            Entity entity = level.getEntity(this.ownerUuid);
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    // 延迟等待期间：对应颜色粒子向头颅汇聚
    private void spawnGatherParticles(ServerLevel level, Vec3 origin, int type) {
        DustParticleOptions dust = dustFor(type);
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 0.5D + this.random.nextDouble() * 0.7D;
        double x = origin.x + Math.cos(angle) * radius;
        double y = origin.y + (this.random.nextDouble() - 0.5D) * 0.8D;
        double z = origin.z + Math.sin(angle) * radius;
        level.sendParticles(dust, x, y, z, 2, 0.05D, 0.05D, 0.05D, 0.0D);
        if (type == TYPE_WHITE && this.tickCount % 2 == 0) {
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.05D, 0.05D, 0.05D, 0.01D);
        }
    }

    private void fire(ServerLevel level, LivingEntity owner, Vec3 origin) {
        int type = this.getBeamType();
        // 只有 BOSS 施法者才走索敌/备用目标逻辑；玩家头颅道具严格沿当前视角方向发射
        LivingEntity target = null;
        if (owner instanceof SeraphimEntity seraphimOwner) {
            target = seraphimOwner.getTarget();
            if (target != null && !isValidBeamTarget(owner, target)) {
                target = null;
            }
            if (target == null) {
                target = this.fallbackTarget;
            }
            if (target != null && !isValidBeamTarget(owner, target)) {
                target = null;
            }
        }
        Vec3 direction;
        if (target != null) {
            direction = target.getBoundingBox().getCenter().subtract(origin);
        } else {
            direction = owner.getLookAngle();
        }
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = owner.getLookAngle();
        }
        direction = direction.normalize();

        double maxDist = SeraphimStats.TRI_HEAD_BEAM_MAX_DISTANCE;
        Vec3 end = origin.add(direction.scale(maxDist));
        BlockHitResult blockHit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }

        double bestDist = end.distanceTo(origin);
        LivingEntity hitTarget = null;
        Vec3 hitPos = null;
        AABB searchBox = new AABB(origin, end).inflate(0.5D);
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, searchBox,
                candidate -> isValidBeamTarget(owner, candidate))) {
            Optional<Vec3> clip = candidate.getBoundingBox().inflate(0.25D).clip(origin, end);
            if (clip.isPresent()) {
                double dist = clip.get().distanceTo(origin);
                if (dist <= bestDist) {
                    bestDist = dist;
                    hitTarget = candidate;
                    hitPos = clip.get();
                }
            }
        }

        ModSounds.playAt(level, origin, beamSoundFor(type), 1.0F, 1.0F);
        if (hitTarget != null) {
            end = hitPos;
            boolean hurt = hitTarget.hurt(this.damageSources().indirectMagic(this, owner),
                    (float) SeraphimStats.TRI_HEAD_BEAM_DAMAGE);
            if (hurt) {
                applyHitEffect(owner, type);
                // 头颅受击反馈是 BOSS 头部模型专属动画，玩家施法时没有对应头颅部件，跳过
                if (owner instanceof SeraphimEntity seraphimOwner) {
                    HeadFeedbackEntity.spawn(level, seraphimOwner, type);
                }
                spawnHitBurst(level, hitPos, type);
                ModSounds.playAt(level, hitPos, beamImpactSoundFor(type), 1.0F, 1.0F);
            }
        }

        this.setOrigin(origin);
        this.setEnd(end);
        this.setFired(true);
        this.setPos(origin.x, origin.y, origin.z);
        this.firedTick = this.tickCount;
        this.spawnFireBurst(level, origin, type);
    }

    // 特殊效果全部在服务端结算，且只在射线成功命中有效目标后触发；BOSS 作用于自身，玩家头颅作用于玩家自身
    private static void applyHitEffect(LivingEntity owner, int type) {
        switch (type) {
            case TYPE_GOLD -> owner.addEffect(new MobEffectInstance(MobEffects.ABSORPTION,
                    SeraphimStats.TRI_HEAD_GOLD_ABSORPTION_TICKS, SeraphimStats.TRI_HEAD_GOLD_ABSORPTION_AMPLIFIER));
            case TYPE_WHITE -> {
                List<MobEffectInstance> active = new ArrayList<>(owner.getActiveEffects());
                for (MobEffectInstance instance : active) {
                    if (!instance.getEffect().value().isBeneficial()) {
                        owner.removeEffect(instance.getEffect());
                    }
                }
            }
            case TYPE_CRIMSON -> owner.heal((float) SeraphimStats.TRI_HEAD_RED_HEAL);
            default -> {
            }
        }
    }

    private static boolean isValidBeamTarget(@Nullable LivingEntity owner, LivingEntity candidate) {
        if (candidate == owner) {
            return false;
        }
        // BOSS 光束保持原有规则不命中任何炽天使；玩家施法（owner 为 Player）可命中炽天使，仍不能命中自己
        if (!(owner instanceof Player) && candidate instanceof SeraphimEntity) {
            return false;
        }
        if (!candidate.isAlive() || candidate.isSpectator()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return true;
    }

    // ===== 第二阶段「三重圣相·黑暗终审」 =====

    private void spawnDarkChargeParticles(ServerLevel level, Vec3 origin) {
        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        double radius = 0.6D + this.random.nextDouble() * 0.5D;
        double x = origin.x + Math.cos(angle) * radius;
        double y = origin.y + (this.random.nextDouble() - 0.5D) * 0.6D;
        double z = origin.z + Math.sin(angle) * radius;
        level.sendParticles(GOLD_DUST, x, y, z, 2, 0.04D, 0.04D, 0.04D, 0.0D);
    }

    // 发射瞬间锁定有效目标并瞄准其当前所在位置；无有效目标时沿炽天使朝向发射
    private void fireDark(ServerLevel level, SeraphimEntity owner, Vec3 origin) {
        LivingEntity target = owner.getTarget();
        if (target != null && !isValidBeamTarget(owner, target)) {
            target = null;
        }
        if (target == null) {
            target = this.fallbackTarget;
        }
        if (target != null && !isValidBeamTarget(owner, target)) {
            target = null;
        }
        Vec3 direction;
        if (target != null) {
            this.lockedTargetUuid = target.getUUID();
            direction = target.getBoundingBox().getCenter().subtract(origin);
        } else {
            this.lockedTargetUuid = null;
            direction = Vec3.ZERO;
        }
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = owner.getLookAngle();
        }
        if (direction.lengthSqr() < 1.0E-4D) {
            double yaw = Math.toRadians(owner.getYRot());
            direction = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        direction = direction.normalize();
        this.lockedDirection = direction;
        this.darkLastHitTicks.clear();
        Vec3 end = this.clipDarkEnd(level, origin, direction);
        this.setPos(origin.x, origin.y, origin.z);
        this.setOrigin(origin);
        this.setEnd(end);
        this.firedTick = this.tickCount;
        this.setFired(true);
        // 发射当刻结算第 1 次伤害，随后 age = 10/20/30/40/50 再结算，共最多 6 次
        this.applyDarkDamage(level, owner, origin, end, 0);
    }

    // 每刻刷新胸口起点，按受限角速度（同时约束水平与俯仰）平滑逼近锁定目标当前方向
    private void tickDarkFinale(ServerLevel level) {
        LivingEntity resolved = this.resolveOwner(level);
        this.owner = resolved;
        SeraphimEntity owner = resolved instanceof SeraphimEntity seraphim ? seraphim : null;
        Vec3 origin = owner != null && owner.isAlive() && !owner.isDeadOrDying()
                ? SeraphimHeadPositions.getChestEye(owner)
                : this.getOrigin();
        Vec3 direction = this.lockedDirection;
        if (direction.lengthSqr() < 1.0E-8D) {
            direction = this.getEnd().subtract(origin);
        }
        if (direction.lengthSqr() < 1.0E-8D) {
            double yaw = Math.toRadians(owner != null ? owner.getYRot() : 0.0D);
            direction = new Vec3(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        }
        direction = direction.normalize();
        LivingEntity locked = this.resolveLockedTarget(level, owner);
        if (locked != null) {
            Vec3 desired = locked.getBoundingBox().getCenter().subtract(origin);
            if (desired.lengthSqr() > 1.0E-6D) {
                direction = rotateTowards(direction, desired.normalize(),
                        Math.toRadians(SeraphimStats.TRI_HEAD_DARK_TURN_DEGREES_PER_TICK));
            }
        }
        this.lockedDirection = direction;
        Vec3 end = this.clipDarkEnd(level, origin, direction);
        this.setPos(origin.x, origin.y, origin.z);
        this.setOrigin(origin);
        this.setEnd(end);
        int age = this.tickCount - this.firedTick;
        if (age > 0 && age % SeraphimStats.TRI_HEAD_DARK_DAMAGE_INTERVAL_TICKS == 0
                && age / SeraphimStats.TRI_HEAD_DARK_DAMAGE_INTERVAL_TICKS < SeraphimStats.TRI_HEAD_DARK_MAX_HITS) {
            this.applyDarkDamage(level, owner, origin, end, age);
        }
    }

    @Nullable
    private LivingEntity resolveLockedTarget(ServerLevel level, @Nullable SeraphimEntity owner) {
        if (this.lockedTargetUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.lockedTargetUuid);
        if (entity instanceof LivingEntity living && !living.isRemoved()
                && isValidBeamTarget(owner, living)) {
            return living;
        }
        return null;
    }

    // 沿当前方向延伸并在方块碰撞处截断，视觉终点与伤害判定段共用同一终点
    private Vec3 clipDarkEnd(ServerLevel level, Vec3 origin, Vec3 direction) {
        Vec3 end = origin.add(direction.scale(SeraphimStats.TRI_HEAD_DARK_MAX_DISTANCE));
        BlockHitResult blockHit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        return blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;
    }

    // 伤害按光束实际覆盖区域（碰撞半径 = 主光束视觉半宽）判定；同一目标 0.5 秒内不重复结算
    private void applyDarkDamage(ServerLevel level, @Nullable SeraphimEntity owner, Vec3 origin, Vec3 end, int age) {
        double radius = SeraphimStats.TRI_HEAD_DARK_COLLISION_RADIUS;
        AABB searchBox = new AABB(origin, end).inflate(radius + 0.5D);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                candidate -> isValidBeamTarget(owner, candidate));
        for (LivingEntity candidate : candidates) {
            if (candidate.getBoundingBox().inflate(radius).clip(origin, end).isEmpty()) {
                continue;
            }
            Integer last = this.darkLastHitTicks.get(candidate.getId());
            if (last != null && age - last < SeraphimStats.TRI_HEAD_DARK_DAMAGE_INTERVAL_TICKS) {
                continue;
            }
            Entity causing = owner != null ? owner : this;
            Vec3 motionBeforeHit = candidate.getDeltaMovement();
            if (candidate.hurt(this.damageSources().indirectMagic(this, causing),
                    (float) SeraphimStats.TRI_HEAD_DARK_DAMAGE)) {
                this.darkLastHitTicks.put(candidate.getId(), age);
                // 取消此次伤害附带的击退/击飞：恢复受击前速度并阻止速度包覆盖客户端移动
                candidate.setDeltaMovement(motionBeforeHit);
                candidate.hurtMarked = false;
            }
        }
    }

    // 以最短旋转轴将 current 向 desired 旋转至多 maxRadians，避免 ±180° 跳变且同时覆盖水平与俯仰
    private static Vec3 rotateTowards(Vec3 current, Vec3 desired, double maxRadians) {
        double dot = Mth.clamp(current.dot(desired), -1.0D, 1.0D);
        double angle = Math.acos(dot);
        if (angle <= 1.0E-5D || angle <= maxRadians) {
            return desired;
        }
        Vec3 axis = current.cross(desired);
        if (axis.lengthSqr() < 1.0E-12D) {
            return desired;
        }
        axis = axis.normalize();
        double cos = Math.cos(maxRadians);
        double sin = Math.sin(maxRadians);
        return current.scale(cos)
                .add(axis.cross(current).scale(sin))
                .add(axis.scale(axis.dot(current) * (1.0D - cos)))
                .normalize();
    }

    private void spawnFireBurst(ServerLevel level, Vec3 origin, int type) {
        level.sendParticles(dustFor(type), origin.x, origin.y, origin.z, 12, 0.25D, 0.25D, 0.25D, 0.05D);
        level.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 5, 0.15D, 0.15D, 0.15D, 0.02D);
    }

    private void spawnHitBurst(ServerLevel level, Vec3 pos, int type) {
        level.sendParticles(dustFor(type), pos.x, pos.y, pos.z, 20, 0.4D, 0.4D, 0.4D, 0.06D);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 8, 0.3D, 0.3D, 0.3D, 0.03D);
    }

    public static DustParticleOptions dustFor(int type) {
        return switch (type) {
            case TYPE_GOLD -> GOLD_DUST;
            case TYPE_CRIMSON -> CRIMSON_DUST;
            default -> WHITE_DUST;
        };
    }

    private static Holder<SoundEvent> beamSoundFor(int type) {
        return switch (type) {
            case TYPE_GOLD -> ModSounds.GOLDEN_BEAM;
            case TYPE_CRIMSON -> ModSounds.CRIMSON_BEAM;
            default -> ModSounds.HOLY_BEAM;
        };
    }

    private static Holder<SoundEvent> beamImpactSoundFor(int type) {
        return switch (type) {
            case TYPE_GOLD -> ModSounds.GOLDEN_IMPACT;
            case TYPE_CRIMSON -> ModSounds.CRIMSON_IMPACT;
            default -> ModSounds.HOLY_IMPACT;
        };
    }
}
