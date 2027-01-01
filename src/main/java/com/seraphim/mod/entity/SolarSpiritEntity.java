package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 太阳精灵：第三阶段炽天使的辅助实体，也可由玩家召唤为友方跟随单位；
// BOSS 模式执行拦截/反击调度，玩家模式跟随主人并拦截威胁主人的弹射物后反击；免疫伤害、无碰撞/重力，服务端逻辑同步状态给客户端渲染
public class SolarSpiritEntity extends Mob {
    public static final int STATE_IDLE = 0;
    public static final int STATE_INTERCEPT = 1;
    public static final int STATE_COUNTER = 2;
    public static final int PLAYER_LIFETIME_TICKS = 12000;
    // 玩家精灵离主人更近，确保能及时拦截射向玩家的弹射物
    public static final double PLAYER_HOVER_SIDE = 2.0D;
    public static final double PLAYER_HOVER_HEIGHT = 2.2D;

    private static final String OWNER_TAG = "Owner";
    private static final String PLAYER_SUMMONED_TAG = "PlayerSummoned";
    private static final String EXPIRE_GAME_TIME_TAG = "ExpireGameTime";
    private static final double PROJECTILE_MIN_SPEED_SQR = 0.0025D;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(SolarSpiritEntity.class, EntityDataSerializers.INT);

    @Nullable
    private SeraphimPhase3Entity owner;
    @Nullable
    private ServerPlayer playerOwner;
    @Nullable
    private UUID ownerUuid;
    private boolean playerSummoned;
    private long expireGameTime;
    private int dimensionRetryTicks;
    private int scanTicks;
    private int interceptTargetId = -1;
    @Nullable
    private UUID interceptAttackerUuid;
    private int counterTicks;
    private final Map<Integer, Long> processedProjectileIds = new HashMap<>();

    public SolarSpiritEntity(EntityType<? extends SolarSpiritEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0D)
                .add(Attributes.ARMOR, 100.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    public void bindOwner(SeraphimPhase3Entity phase3) {
        this.owner = phase3;
        this.ownerUuid = phase3.getUUID();
        this.playerSummoned = false;
        this.playerOwner = null;
        this.expireGameTime = 0L;
    }

    public boolean isOwnedBy(SeraphimPhase3Entity phase3) {
        return this.ownerUuid != null && this.ownerUuid.equals(phase3.getUUID());
    }

    // 玩家召唤模式：记录玩家 UUID，设置 12000 tick 生命周期；不启用 BOSS 的拦截/反击逻辑
    public void bindPlayerOwner(ServerPlayer player) {
        this.owner = null;
        this.playerOwner = player;
        this.ownerUuid = player.getUUID();
        this.playerSummoned = true;
        this.dimensionRetryTicks = 0;
        this.expireGameTime = this.level().getGameTime() + PLAYER_LIFETIME_TICKS;
    }

    public boolean isPlayerSummoned() {
        return this.playerSummoned;
    }

    public boolean isOwnedBy(Player player) {
        return this.playerSummoned && this.ownerUuid != null && this.ownerUuid.equals(player.getUUID());
    }

    public boolean isOwnedBy(UUID uuid) {
        return this.ownerUuid != null && this.ownerUuid.equals(uuid);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public long getExpireGameTime() {
        return this.expireGameTime;
    }

    public boolean isExpired(long gameTime) {
        return this.playerSummoned && this.expireGameTime > 0L && gameTime >= this.expireGameTime;
    }

    // 供玩家太阳精灵反击时定位 BOSS 本体；玩家精灵没有 BOSS 主人，返回 null
    @Nullable
    public LivingEntity getBossOwner() {
        if (this.playerSummoned) {
            return null;
        }
        if (this.owner != null && !this.owner.isRemoved()) {
            return this.owner;
        }
        if (this.ownerUuid != null && this.level() instanceof ServerLevel serverLevel
                && serverLevel.getEntity(this.ownerUuid) instanceof SeraphimPhase3Entity phase3) {
            this.owner = phase3;
            return phase3;
        }
        return null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_IDLE);
    }

    public int getSpiritState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setSpiritState(int state) {
        this.entityData.set(DATA_STATE, state);
    }

    public boolean isIntercepting() {
        return this.getSpiritState() == STATE_INTERCEPT;
    }

    @Override
    protected void registerGoals() {
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        tag.putBoolean(PLAYER_SUMMONED_TAG, this.playerSummoned);
        tag.putLong(EXPIRE_GAME_TIME_TAG, this.expireGameTime);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(OWNER_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_TAG);
            this.owner = null;
            this.playerOwner = null;
        }
        this.playerSummoned = tag.getBoolean(PLAYER_SUMMONED_TAG);
        this.expireGameTime = tag.getLong(EXPIRE_GAME_TIME_TAG);
        if (this.playerSummoned && this.expireGameTime <= 0L) {
            // 兼容缺失到期字段的旧存档：按完整 10 分钟重新计时
            this.expireGameTime = this.level().getGameTime() + PLAYER_LIFETIME_TICKS;
        }
        this.dimensionRetryTicks = 0;
        this.scanTicks = 0;
        this.interceptTargetId = -1;
        this.interceptAttackerUuid = null;
        this.counterTicks = 0;
        this.processedProjectileIds.clear();
        this.setSpiritState(STATE_IDLE);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setPersistenceRequired();
    }

    @Override
    public void restoreFrom(Entity entity) {
        super.restoreFrom(entity);
        if (entity instanceof SolarSpiritEntity other) {
            this.ownerUuid = other.ownerUuid;
            this.playerSummoned = other.playerSummoned;
            this.expireGameTime = other.expireGameTime;
            this.owner = null;
            this.playerOwner = null;
            this.dimensionRetryTicks = 0;
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        // 区块卸载、世界保存和跨维度传送不是“精灵被移除”，不能清掉唯一性记录
        if (!this.level().isClientSide && this.playerSummoned
                && reason != Entity.RemovalReason.UNLOADED_TO_CHUNK
                && reason != Entity.RemovalReason.UNLOADED_WITH_PLAYER
                && reason != Entity.RemovalReason.CHANGED_DIMENSION) {
            PlayerSolarSpiritManager.onSpiritRemoved(this);
        }
        super.remove(reason);
    }

    // ===== 绝对免疫与无碰撞 =====

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    // ===== 服务端逻辑 =====

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.setAirSupply(this.getMaxAirSupply());
        if (this.playerSummoned) {
            this.tickPlayerSummon(serverLevel);
            return;
        }
        SeraphimPhase3Entity resolvedOwner = this.resolveOwner(serverLevel);
        if (resolvedOwner == null || resolvedOwner.isRemoved() || !resolvedOwner.isAlive()
                || resolvedOwner.isPhase3DeathActive() || !resolvedOwner.isCanonicalSolarSpirit(this)) {
            this.discard();
            return;
        }
        this.owner = resolvedOwner;
        // 和平模式：BOSS 的太阳精灵只保留悬浮跟随，不扫描拦截、不反击，避免技能攻击玩家
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            if (this.getSpiritState() != STATE_IDLE) {
                this.abortIntercept();
            }
            this.tickHover(resolvedOwner);
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }

        if (this.tickCount % 40 == 0 && !this.processedProjectileIds.isEmpty()) {
            long now = serverLevel.getGameTime();
            this.processedProjectileIds.entrySet().removeIf(entry ->
                    now - entry.getValue() > SeraphimStats.SOLAR_SPIRIT_PROCESSED_EXPIRE_TICKS);
        }

        int state = this.getSpiritState();
        if (state == STATE_COUNTER) {
            if (--this.counterTicks <= 0) {
                this.setSpiritState(STATE_IDLE);
            }
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (state == STATE_INTERCEPT) {
            this.tickIntercept(serverLevel, resolvedOwner);
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        this.tickHover(resolvedOwner);
        this.tickScan(serverLevel, resolvedOwner);
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Nullable
    private SeraphimPhase3Entity resolveOwner(ServerLevel level) {
        if (this.owner != null && !this.owner.isRemoved()) {
            return this.owner;
        }
        if (this.ownerUuid != null && level.getEntity(this.ownerUuid) instanceof SeraphimPhase3Entity phase3) {
            this.owner = phase3;
            return phase3;
        }
        return null;
    }

    // ===== 玩家召唤模式：跟随主人并计时；复用威胁判定，只拦截射向主人的弹射物，消除后进行反击 =====

    private void tickPlayerSummon(ServerLevel level) {
        this.setDeltaMovement(Vec3.ZERO);
        // 只允许唯一性记录指向的实体存活；崩溃导致记录丢失或已被新精灵替换时自动清理
        if (!PlayerSolarSpiritManager.isActive(this)) {
            this.discard();
            return;
        }
        if (this.isExpired(level.getGameTime())) {
            this.discard();
            return;
        }
        ServerPlayer owner = this.resolvePlayerOwner(level);
        if (owner == null) {
            // 主人离线：原地保留，生命周期继续按游戏刻计算
            this.abortInterceptIfActive();
            return;
        }
        if (owner.level() != level) {
            this.abortInterceptIfActive();
            this.followOwnerDimension(owner);
            return;
        }
        if (!owner.isAlive()) {
            this.abortInterceptIfActive();
            return;
        }
        if (this.tickCount % 40 == 0 && !this.processedProjectileIds.isEmpty()) {
            long now = level.getGameTime();
            this.processedProjectileIds.entrySet().removeIf(entry ->
                    now - entry.getValue() > SeraphimStats.SOLAR_SPIRIT_PROCESSED_EXPIRE_TICKS);
        }
        int state = this.getSpiritState();
        if (state == STATE_COUNTER) {
            if (--this.counterTicks <= 0) {
                this.setSpiritState(STATE_IDLE);
            }
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (state == STATE_INTERCEPT) {
            this.tickPlayerIntercept(level, owner);
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 anchor = computeHoverAnchor(owner);
        double maxCatchUp = SeraphimStats.SOLAR_SPIRIT_ADOPT_RADIUS;
        if (this.position().distanceToSqr(anchor) > maxCatchUp * maxCatchUp) {
            this.setPos(anchor.x, anchor.y, anchor.z);
        } else {
            this.tickPlayerHover(anchor);
        }
        this.tickPlayerScan(level, owner);
        this.setDeltaMovement(Vec3.ZERO);
    }

    private void abortInterceptIfActive() {
        if (this.getSpiritState() == STATE_INTERCEPT) {
            this.abortPlayerIntercept();
        }
    }

    // 玩家模式中断拦截时释放该弹射物的“已处理”标记，允许其再次成为威胁时被重新锁定
    private void abortPlayerIntercept() {
        if (this.interceptTargetId != -1) {
            this.processedProjectileIds.remove(this.interceptTargetId);
        }
        this.abortIntercept();
    }

    // 玩家模式拦截：只处理威胁主人的弹射物；消除后由 interceptProjectileForPlayer 负责反击
    private void tickPlayerScan(ServerLevel level, ServerPlayer owner) {
        if (++this.scanTicks < SeraphimStats.SOLAR_SPIRIT_SCAN_INTERVAL_TICKS) {
            return;
        }
        this.scanTicks = 0;
        AABB area = owner.getBoundingBox().inflate(SeraphimStats.SOLAR_SPIRIT_SCAN_RANGE);
        Vec3 ownerCenter = owner.getBoundingBox().getCenter();
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity candidate : level.getEntities(this, area, entity -> this.isPlayerThreat(owner, entity))) {
            double score = candidate.getBoundingBox().getCenter().distanceToSqr(ownerCenter);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null) {
            this.beginIntercept(level, best);
        }
    }

    private boolean isPlayerThreat(Player owner, Entity entity) {
        if (entity.isRemoved() || !entity.isAlive() || entity == this || entity == owner) {
            return false;
        }
        if (!isPlayerInterceptable(entity)) {
            return false;
        }
        Entity projectileOwner = resolveProjectileOwner(entity);
        if (projectileOwner == owner || projectileOwner == this) {
            return false;
        }
        // 不拦截主人自己的宠物/队伍成员的弹射物
        if (projectileOwner instanceof OwnableEntity ownable
                && owner.getUUID().equals(ownable.getOwnerUUID())) {
            return false;
        }
        if (projectileOwner instanceof LivingEntity living && living.isAlliedTo(owner)) {
            return false;
        }
        if (this.processedProjectileIds.containsKey(entity.getId())) {
            return false;
        }
        return isProjectileThreatening(owner, entity);
    }

    // 玩家精灵可拦截原版 Projectile、圣光弹，以及 BOSS 专属的暗金弹射物/投掷鲜血匕首
    private static boolean isPlayerInterceptable(Entity entity) {
        return entity instanceof Projectile || entity instanceof SolarOrbEntity
                || entity instanceof DarkGoldProjectileEntity
                || entity instanceof ThrownBloodDaggerEntity;
    }

    private void tickPlayerIntercept(ServerLevel level, ServerPlayer owner) {
        Entity target = level.getEntity(this.interceptTargetId);
        if (target == null || target.isRemoved() || !target.isAlive()
                || !isPlayerInterceptable(target)) {
            this.abortPlayerIntercept();
            return;
        }
        if (!isProjectileThreatening(owner, target)) {
            this.abortPlayerIntercept();
            return;
        }
        Vec3 beforeCenter = this.getSpiritCenter();
        if (this.isTouchingProjectile(target, beforeCenter)) {
            this.interceptProjectileForPlayer(level, owner, target);
            return;
        }
        Vec3 interceptPoint = this.computeInterceptPoint(owner, target);
        Vec3 delta = interceptPoint.subtract(beforeCenter);
        double dist = delta.length();
        if (dist > 1.0E-4D) {
            double step = Math.min(dist, SeraphimStats.SOLAR_SPIRIT_INTERCEPT_SPEED);
            Vec3 nextCenter = beforeCenter.add(delta.scale(step / dist));
            this.setPos(nextCenter.x, nextCenter.y - this.getBbHeight() * 0.5D, nextCenter.z);
        }
        Vec3 afterCenter = this.getSpiritCenter();
        if (this.isTouchingProjectile(target, afterCenter)) {
            this.interceptProjectileForPlayer(level, owner, target);
        }
    }

    private void interceptProjectileForPlayer(ServerLevel level, ServerPlayer owner, Entity projectile) {
        Vec3 contact = projectile.getBoundingBox().getCenter();
        UUID attackerUuid = this.interceptAttackerUuid;
        if (!projectile.isRemoved()) {
            projectile.discard();
        }
        this.interceptTargetId = -1;
        this.interceptAttackerUuid = null;
        // 玩家精灵消除弹射物的音效减半（BOSS 精灵仍使用原音量）
        this.spawnInterceptBurst(level, contact, 0.4F);

        LivingEntity counterTarget = this.resolvePlayerCounterTarget(level, attackerUuid, owner);
        boolean countered = false;
        if (counterTarget != null) {
            this.faceToward(counterTarget.getBoundingBox().getCenter());
            countered = this.fireCounterOrbs(level, counterTarget, owner);
        }
        if (countered) {
            this.counterTicks = SeraphimStats.SOLAR_SPIRIT_COUNTER_POSE_TICKS;
            this.setSpiritState(STATE_COUNTER);
        } else {
            this.setSpiritState(STATE_IDLE);
        }
    }

    @Nullable
    private LivingEntity resolvePlayerCounterTarget(ServerLevel level, @Nullable UUID attackerUuid, ServerPlayer owner) {
        if (attackerUuid == null) {
            return null;
        }
        Entity attacker = level.getEntity(attackerUuid);
        // 若攻击者本身是 BOSS 的太阳精灵，把反击目标指向其 BOSS 本体
        if (attacker instanceof SolarSpiritEntity spirit && !spirit.isPlayerSummoned()) {
            LivingEntity bossOwner = spirit.getBossOwner();
            if (bossOwner == null) {
                return null;
            }
            attacker = bossOwner;
        }
        if (!(attacker instanceof LivingEntity living)) {
            return null;
        }
        if (living == this || living == owner || living.isRemoved() || !living.isAlive()
                || living.isSpectator() || living.isInvulnerable()) {
            return null;
        }
        if (living instanceof CoreDaggerEntity || living instanceof PlayerCoreDaggerEntity
                || living instanceof SolarSpiritEntity) {
            return null;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return null;
        }
        return living;
    }

    @Nullable
    private ServerPlayer resolvePlayerOwner(ServerLevel level) {
        if (this.playerOwner != null && !this.playerOwner.isRemoved()
                && this.ownerUuid != null && this.ownerUuid.equals(this.playerOwner.getUUID())) {
            return this.playerOwner;
        }
        if (this.ownerUuid != null && level.getServer() != null) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(this.ownerUuid);
            if (player != null) {
                this.playerOwner = player;
                return player;
            }
        }
        this.playerOwner = null;
        return null;
    }

    private void followOwnerDimension(ServerPlayer owner) {
        if (this.dimensionRetryTicks > 0) {
            --this.dimensionRetryTicks;
            return;
        }
        ServerLevel targetLevel = owner.serverLevel();
        Vec3 spawnPos = computeHoverAnchor(owner);
        DimensionTransition transition = new DimensionTransition(targetLevel, spawnPos, Vec3.ZERO,
                owner.getYRot(), 0.0F, DimensionTransition.DO_NOTHING);
        Entity moved = this.changeDimension(transition);
        if (moved instanceof SolarSpiritEntity movedSpirit) {
            PlayerSolarSpiritManager.updateActiveUuid(owner, movedSpirit);
        } else {
            this.dimensionRetryTicks = 20;
        }
    }

    public static Vec3 computeHoverAnchor(Player owner) {
        double yaw = Math.toRadians(owner.getYRot());
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        return new Vec3(
                owner.getX() + rightX * PLAYER_HOVER_SIDE,
                owner.getY() + PLAYER_HOVER_HEIGHT,
                owner.getZ() + rightZ * PLAYER_HOVER_SIDE);
    }

    private void tickPlayerHover(Vec3 anchor) {
        Vec3 pos = this.position();
        Vec3 delta = anchor.subtract(pos);
        double dist = delta.length();
        if (dist <= 1.0E-4D) {
            return;
        }
        double step = Math.min(dist, Math.min(SeraphimStats.SOLAR_SPIRIT_HOVER_MAX_SPEED,
                Math.max(0.015D, dist * SeraphimStats.SOLAR_SPIRIT_HOVER_BLEND)));
        Vec3 next = pos.add(delta.scale(step / dist));
        this.setPos(next.x, next.y, next.z);
    }

    public Vec3 getSpiritCenter() {
        return this.position().add(0.0D, this.getBbHeight() * 0.5D, 0.0D);
    }

    public static Vec3 computeHoverAnchor(SeraphimPhase3Entity owner) {
        double yaw = Math.toRadians(owner.getYRot());
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        return new Vec3(
                owner.getX() + rightX * SeraphimStats.SOLAR_SPIRIT_HOVER_SIDE,
                owner.getY() + SeraphimStats.SOLAR_SPIRIT_HOVER_HEIGHT,
                owner.getZ() + rightZ * SeraphimStats.SOLAR_SPIRIT_HOVER_SIDE);
    }

    private void tickHover(SeraphimPhase3Entity owner) {
        Vec3 anchor = computeHoverAnchor(owner);
        Vec3 pos = this.position();
        Vec3 delta = anchor.subtract(pos);
        double dist = delta.length();
        if (dist <= 1.0E-4D) {
            return;
        }
        double step = Math.min(dist, Math.min(SeraphimStats.SOLAR_SPIRIT_HOVER_MAX_SPEED,
                Math.max(0.015D, dist * SeraphimStats.SOLAR_SPIRIT_HOVER_BLEND)));
        Vec3 next = pos.add(delta.scale(step / dist));
        this.setPos(next.x, next.y, next.z);
    }

    private void tickScan(ServerLevel level, SeraphimPhase3Entity owner) {
        if (++this.scanTicks < SeraphimStats.SOLAR_SPIRIT_SCAN_INTERVAL_TICKS) {
            return;
        }
        this.scanTicks = 0;
        AABB area = owner.getBoundingBox().inflate(SeraphimStats.SOLAR_SPIRIT_SCAN_RANGE);
        Vec3 ownerCenter = owner.getBoundingBox().getCenter();
        Entity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity candidate : level.getEntities(this, area, entity -> this.isThreatTo(owner, entity))) {
            double score = candidate.getBoundingBox().getCenter().distanceToSqr(ownerCenter);
            if (score < bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null) {
            this.beginIntercept(level, best);
        }
    }

    private void beginIntercept(ServerLevel level, Entity projectile) {
        this.interceptTargetId = projectile.getId();
        this.processedProjectileIds.put(projectile.getId(), level.getGameTime());
        Entity attacker = resolveProjectileOwner(projectile);
        this.interceptAttackerUuid = attacker instanceof LivingEntity living ? living.getUUID() : null;
        this.scanTicks = 0;
        this.setSpiritState(STATE_INTERCEPT);
    }

    private boolean isThreatTo(SeraphimPhase3Entity owner, Entity entity) {
        if (entity.isRemoved() || !entity.isAlive() || entity == this || entity == owner) {
            return false;
        }
        if (entity instanceof SeraphimEntity || entity instanceof SeraphimPhase3Entity
                || entity instanceof SolarSpiritEntity || entity instanceof CoreDaggerEntity) {
            return false;
        }
        if (!(entity instanceof Projectile) && !(entity instanceof SolarOrbEntity)) {
            return false;
        }
        Entity projectileOwner = resolveProjectileOwner(entity);
        if (projectileOwner != null && isFriendlyOwner(projectileOwner, owner)) {
            return false;
        }
        if (this.processedProjectileIds.containsKey(entity.getId())) {
            return false;
        }
        return isProjectileThreatening(owner, entity);
    }

    private static boolean isFriendlyOwner(Entity projectileOwner, SeraphimPhase3Entity owner) {
        return projectileOwner == owner
                || projectileOwner instanceof SeraphimEntity
                || projectileOwner instanceof SeraphimPhase3Entity
                || projectileOwner instanceof SolarSpiritEntity
                || projectileOwner instanceof CoreDaggerEntity;
    }

    // 解析弹射物真实攻击者；暗金弹射物/投掷鲜血匕首需要按 owner UUID 在维度实体表中回查
    @Nullable
    private static Entity resolveProjectileOwner(Entity projectile) {
        if (projectile instanceof Projectile vanillaProjectile) {
            return vanillaProjectile.getOwner();
        }
        if (projectile instanceof SolarOrbEntity solarOrb) {
            return solarOrb.getOwnerEntity();
        }
        if (projectile instanceof DarkGoldProjectileEntity darkGold) {
            SeraphimPhase3Entity owner = darkGold.getOwnerPhase3();
            if (owner != null && !owner.isRemoved()) {
                return owner;
            }
            if (darkGold.getOwnerUuid() != null && projectile.level() instanceof ServerLevel serverLevel) {
                return serverLevel.getEntity(darkGold.getOwnerUuid());
            }
            return null;
        }
        if (projectile instanceof ThrownBloodDaggerEntity thrownDagger) {
            if (thrownDagger.getOwnerEntity() != null && !thrownDagger.getOwnerEntity().isRemoved()) {
                return thrownDagger.getOwnerEntity();
            }
            if (thrownDagger.getOwnerUuid() != null && projectile.level() instanceof ServerLevel serverLevel) {
                return serverLevel.getEntity(thrownDagger.getOwnerUuid());
            }
            return null;
        }
        return null;
    }

    // 轨迹威胁判定：弹射物必须正朝炽天使运动，并且未来若干刻的直线轨迹穿过炽天使扩张判定盒
    private static boolean isProjectileThreatening(Entity owner, Entity projectile) {
        Vec3 velocity = projectile.getDeltaMovement();
        double speedSq = velocity.lengthSqr();
        if (speedSq < PROJECTILE_MIN_SPEED_SQR) {
            return false;
        }
        Vec3 center = projectile.getBoundingBox().getCenter();
        Vec3 ownerCenter = owner.getBoundingBox().getCenter();
        if (ownerCenter.subtract(center).dot(velocity) <= 0.0D) {
            return false;
        }
        AABB threatBox = owner.getBoundingBox().inflate(SeraphimStats.SOLAR_SPIRIT_THREAT_MARGIN);
        if (threatBox.contains(center)) {
            return true;
        }
        double speed = Math.sqrt(speedSq);
        double predictTicks = Math.min(SeraphimStats.SOLAR_SPIRIT_THREAT_PREDICT_TICKS,
                Math.max(1.0D, center.distanceTo(ownerCenter) / speed + 2.0D));
        return threatBox.clip(center, center.add(velocity.scale(predictTicks))).isPresent();
    }

    private void tickIntercept(ServerLevel level, SeraphimPhase3Entity owner) {
        Entity target = level.getEntity(this.interceptTargetId);
        if (target == null || target.isRemoved() || !target.isAlive()
                || (!(target instanceof Projectile) && !(target instanceof SolarOrbEntity))) {
            this.abortIntercept();
            return;
        }
        if (!isProjectileThreatening(owner, target)) {
            this.abortIntercept();
            return;
        }
        Vec3 beforeCenter = this.getSpiritCenter();
        if (this.isTouchingProjectile(target, beforeCenter)) {
            this.interceptProjectile(level, owner, target);
            return;
        }
        Vec3 interceptPoint = this.computeInterceptPoint(owner, target);
        Vec3 delta = interceptPoint.subtract(beforeCenter);
        double dist = delta.length();
        if (dist > 1.0E-4D) {
            double step = Math.min(dist, SeraphimStats.SOLAR_SPIRIT_INTERCEPT_SPEED);
            Vec3 nextCenter = beforeCenter.add(delta.scale(step / dist));
            this.setPos(nextCenter.x, nextCenter.y - this.getBbHeight() * 0.5D, nextCenter.z);
        }
        Vec3 afterCenter = this.getSpiritCenter();
        if (this.isTouchingProjectile(target, afterCenter)) {
            this.interceptProjectile(level, owner, target);
        }
    }

    private Vec3 computeInterceptPoint(Entity owner, Entity projectile) {
        Vec3 center = projectile.getBoundingBox().getCenter();
        Vec3 velocity = projectile.getDeltaMovement();
        Vec3 ownerCenter = owner.getBoundingBox().getCenter();
        AABB interceptBox = owner.getBoundingBox().inflate(SeraphimStats.SOLAR_SPIRIT_THREAT_MARGIN + 0.45D);
        if (interceptBox.contains(center)) {
            return center.add(velocity);
        }
        double speed = Math.max(0.1D, velocity.length());
        double predictTicks = Math.min(SeraphimStats.SOLAR_SPIRIT_THREAT_PREDICT_TICKS,
                Math.max(1.0D, center.distanceTo(ownerCenter) / speed + 2.0D));
        Vec3 end = center.add(velocity.scale(predictTicks));
        var entry = interceptBox.clip(center, end);
        if (entry.isPresent()) {
            return entry.get();
        }
        Vec3 toOwner = ownerCenter.subtract(center);
        double t = Mth.clamp(toOwner.dot(velocity) / Math.max(1.0E-6D, velocity.lengthSqr()),
                0.0D, predictTicks);
        return center.add(velocity.scale(t));
    }

    private boolean isTouchingProjectile(Entity projectile, Vec3 spiritCenter) {
        Vec3 velocity = projectile.getDeltaMovement();
        Vec3 center = projectile.getBoundingBox().getCenter();
        double radius = SeraphimStats.SOLAR_SPIRIT_CONTACT_RADIUS + projectile.getBbWidth() * 0.5D;
        double radiusSq = radius * radius;
        if (center.distanceToSqr(spiritCenter) <= radiusSq) {
            return true;
        }
        // 同时检查弹射物下一步与上一步的移动线段，避免高速弹射物在两实体 tick 顺序间穿过而漏判
        Vec3 future = center.add(velocity);
        if (closestPointOnSegment(spiritCenter, center, future).distanceToSqr(spiritCenter) <= radiusSq) {
            return true;
        }
        Vec3 past = center.subtract(velocity);
        return closestPointOnSegment(spiritCenter, past, center).distanceToSqr(spiritCenter) <= radiusSq;
    }

    private static Vec3 closestPointOnSegment(Vec3 point, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lengthSq = ab.lengthSqr();
        if (lengthSq < 1.0E-8D) {
            return a;
        }
        double t = Mth.clamp(point.subtract(a).dot(ab) / lengthSq, 0.0D, 1.0D);
        return a.add(ab.scale(t));
    }

    private void abortIntercept() {
        this.interceptTargetId = -1;
        this.interceptAttackerUuid = null;
        this.setSpiritState(STATE_IDLE);
    }

    private void interceptProjectile(ServerLevel level, SeraphimPhase3Entity owner, Entity projectile) {
        Vec3 contact = projectile.getBoundingBox().getCenter();
        UUID attackerUuid = this.interceptAttackerUuid;
        if (!projectile.isRemoved()) {
            projectile.discard();
        }
        this.interceptTargetId = -1;
        this.interceptAttackerUuid = null;
        this.spawnInterceptBurst(level, contact);

        boolean countered = false;
        if (attackerUuid != null) {
            Entity attacker = level.getEntity(attackerUuid);
            if (isValidAttacker(attacker, owner)) {
                LivingEntity livingAttacker = (LivingEntity) attacker;
                this.faceToward(livingAttacker.getBoundingBox().getCenter());
                countered = this.fireCounterOrbs(level, livingAttacker);
            }
        }
        if (countered) {
            this.counterTicks = SeraphimStats.SOLAR_SPIRIT_COUNTER_POSE_TICKS;
            this.setSpiritState(STATE_COUNTER);
        } else {
            this.setSpiritState(STATE_IDLE);
        }
    }

    private boolean isValidAttacker(@Nullable Entity attacker, SeraphimPhase3Entity owner) {
        if (!(attacker instanceof LivingEntity living)) {
            return false;
        }
        if (living.isRemoved() || !living.isAlive() || living.isSpectator() || living.isInvulnerable()) {
            return false;
        }
        if (living == this || living == owner || living instanceof SeraphimEntity
                || living instanceof SeraphimPhase3Entity || living instanceof SolarSpiritEntity
                || living instanceof CoreDaggerEntity) {
            return false;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return true;
    }

    // 每次成功拦截固定发射两发圣光制裁（复用第二阶段 SolarOrbEntity），两发都以原攻击者为目标
    private boolean fireCounterOrbs(ServerLevel level, LivingEntity attacker) {
        return this.fireCounterOrbs(level, attacker, this);
    }

    // orbOwner 决定光弹归属：BOSS 精灵使用自身；玩家精灵使用召唤者，以便命中炽天使并排除主人
    private boolean fireCounterOrbs(ServerLevel level, LivingEntity attacker, LivingEntity orbOwner) {
        Vec3 origin = this.getSpiritCenter();
        Vec3 target = attacker.getBoundingBox().getCenter();
        Vec3 aim = target.subtract(origin);
        if (aim.lengthSqr() < 1.0E-6D) {
            return false;
        }
        Vec3 forward = aim.normalize();
        Vec3 right = forward.cross(new Vec3(0.0D, 1.0D, 0.0D));
        if (right.lengthSqr() < 1.0E-6D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        int fired = 0;
        for (int i = 0; i < SeraphimStats.SOLAR_SPIRIT_COUNTER_ORB_COUNT; i++) {
            double side = (i == 0 ? -1.0D : 1.0D) * SeraphimStats.SOLAR_SPIRIT_COUNTER_ORB_SPREAD;
            Vec3 spawnPos = origin.add(right.scale(side)).add(forward.scale(0.16D));
            Vec3 direction = target.subtract(spawnPos);
            direction = direction.lengthSqr() < 1.0E-6D ? forward : direction.normalize();
            SolarOrbEntity orb = new SolarOrbEntity(level, orbOwner, spawnPos,
                    direction.scale(SeraphimStats.SOLAR_ORB_SPEED));
            if (level.addFreshEntity(orb)) {
                fired++;
            } else {
                orb.discard();
            }
        }
        if (fired > 0) {
            // 玩家太阳精灵的反击发射音效也减半；BOSS 精灵保持原 0.8 音量
            float releaseVolume = orbOwner instanceof Player ? 0.4F : 0.8F;
            ModSounds.playAt(level, origin, ModSounds.SOLAR_RELEASE, releaseVolume, 1.35F);
            return true;
        }
        return false;
    }

    private void faceToward(Vec3 target) {
        Vec3 delta = target.subtract(this.getEyePosition());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        float yaw = (float) (Mth.atan2(delta.z, delta.x) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(delta.y, horizontal) * (180.0D / Math.PI)));
        this.setYRot(yaw);
        this.setXRot(pitch);
        this.setYHeadRot(yaw);
        this.yBodyRot = yaw;
        this.yBodyRotO = yaw;
        this.yHeadRotO = yaw;
    }

    private void spawnInterceptBurst(ServerLevel level, Vec3 pos) {
        this.spawnInterceptBurst(level, pos, 0.8F);
    }

    private void spawnInterceptBurst(ServerLevel level, Vec3 pos, float volume) {
        ModSounds.playAt(level, pos, ModSounds.SOLAR_IMPACT, volume, 1.3F);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 8, 0.12D, 0.12D, 0.12D, 0.03D);
        level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y, pos.z, 5, 0.16D, 0.16D, 0.16D, 0.01D);
    }
}
