package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimPhase3BullEyeSkillController.BullEyeState;
import com.seraphim.mod.item.BullFaceHeadItem;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 玩家「牛面头颅」技能实体：服务端权威驱动 45 刻合并蓄力→100 刻射击→20 刻收束→520 刻冷却，
// 伤害、方块破坏、震动、粒子与渲染几何复用牛眼技能公共逻辑；客户端只读取同步状态绘制
public class PlayerBullEyeCastEntity extends Entity {
    public static final int CHARGE_TICKS = 45;
    public static final int FIRING_TICKS = SeraphimStats.BULL_EYE_FIRING_TICKS;
    public static final int RECOVERY_TICKS = SeraphimStats.BULL_EYE_RECOVERY_TICKS;
    public static final int COOLDOWN_TICKS = SeraphimStats.BULL_EYE_SKILL_COOLDOWN_TICKS;
    // 玩家版胸眼光束局部偏移：锚点在玩家眼睛下方 0.80 格（胸口再下移半格），沿当前朝向再前移 0.45 格
    public static final double PLAYER_EYE_LOCAL_X = 0.0D;
    public static final double PLAYER_EYE_LOCAL_Y = 0.0D;
    public static final double PLAYER_EYE_LOCAL_Z = -0.45D;
    public static final double CHEST_ANCHOR_Y_OFFSET = -0.80D;
    // 方向以玩家视角为主；仅当目标落在视线小锥角内时允许吸附到目标中心，避免强行拉走视角
    private static final double AIM_ASSIST_CONE_DEGREES = 10.0D;

    private static final ResourceLocation MOVE_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "player_bull_eye_move_speed");
    // ADD_MULTIPLIED_TOTAL：-1.0 使总移速为 0，-0.70 使总移速为原本的 30%
    private static final double CHARGE_MOVE_MULTIPLIER = -1.0D;
    private static final double FIRING_MOVE_MULTIPLIER = -0.70D;
    private static final double FIRING_FLYING_SPEED_RATIO = 0.30D;

    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(PlayerBullEyeCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(PlayerBullEyeCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_BEAM_LENGTH =
            SynchedEntityData.defineId(PlayerBullEyeCastEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> DATA_CASTER_UUID =
            SynchedEntityData.defineId(PlayerBullEyeCastEntity.class, EntityDataSerializers.STRING);

    private static final Map<UUID, PlayerBullEyeCastEntity> ACTIVE_BY_CASTER = new HashMap<>();

    @Nullable
    private UUID casterUuid;
    @Nullable
    private ServerPlayer caster;
    private BullEyeState state = BullEyeState.IDLE;
    private int stateTicks;
    private float beamLength;
    private int lifestealTicks;
    private double intervalHealed;
    private int lastHealIntervalKey = -1;
    private final Set<UUID> hitThisInterval = new HashSet<>();
    private final Map<BlockPos, Float> blockBreakProgress = new HashMap<>();
    private boolean blockBreakEnabled = true;
    @Nullable
    private LivingEntity target;
    private float lastYaw;
    private float lastPitch;
    private boolean activated;
    private boolean cooldownApplied;
    private boolean movementRestricted;
    private float originalFlyingSpeed;

    public PlayerBullEyeCastEntity(EntityType<? extends PlayerBullEyeCastEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    // 玩家开始按住使用牛面头颅：立即清理负面效果、补吸收护盾并启动 205 刻吸血窗口，进入 45 刻蓄力
    public static PlayerBullEyeCastEntity startCharge(ServerLevel level, ServerPlayer caster) {
        PlayerBullEyeCastEntity existing = ACTIVE_BY_CASTER.get(caster.getUUID());
        if (existing != null && !existing.isRemoved()) {
            return existing;
        }
        PlayerBullEyeCastEntity entity = new PlayerBullEyeCastEntity(ModEntities.PLAYER_BULL_EYE_CAST.get(), level);
        entity.caster = caster;
        entity.casterUuid = caster.getUUID();
        entity.entityData.set(DATA_CASTER_UUID, caster.getUUID().toString());
        entity.lastYaw = caster.getYRot();
        entity.lastPitch = Mth.clamp(caster.getXRot(), -80.0F, 80.0F);
        entity.setYRot(entity.lastYaw);
        entity.setXRot(entity.lastPitch);
        entity.yRotO = entity.lastYaw;
        entity.xRotO = entity.lastPitch;
        entity.blockBreakEnabled = BullFaceHeadItem.isBlockBreakEnabled(heldBullHeadStack(caster));
        entity.lifestealTicks = SeraphimStats.BULL_EYE_BUFF_DURATION_TICKS;
        entity.state = BullEyeState.CHARGING;
        entity.stateTicks = 0;
        entity.syncAnchor(caster);
        entity.syncData();
        level.addFreshEntity(entity);
        ACTIVE_BY_CASTER.put(caster.getUUID(), entity);

        BullEyeSkillSupport.cleanseNegativeEffects(caster);
        BullEyeSkillSupport.applyAbsorptionBuff(caster);
        entity.applyMovementControl(caster, true);
        BullEyeSkillSupport.broadcastShake(level, caster, SeraphimStats.BULL_EYE_SHAKE_EYE_OPEN_AMPLITUDE,
                SeraphimStats.BULL_EYE_SHAKE_EYE_OPEN_TICKS);
        ModSounds.playAt(level, caster, ModSounds.THREE_HEAD_CHARGE, 1.0F, 0.78F);
        BullEyeSkillSupport.emitEyeOpenParticles(level, caster, entity.eyeOrigin());
        return entity;
    }

    @Nullable
    public static PlayerBullEyeCastEntity findActive(Player player) {
        for (PlayerBullEyeCastEntity cast : player.level().getEntitiesOfClass(PlayerBullEyeCastEntity.class,
                player.getBoundingBox().inflate(24.0D), e -> e.isOwnedBy(player.getUUID()))) {
            if (!cast.isRemoved()) {
                return cast;
            }
        }
        return null;
    }

    @Nullable
    public static PlayerBullEyeCastEntity getActiveOnServer(ServerPlayer player) {
        PlayerBullEyeCastEntity entity = ACTIVE_BY_CASTER.get(player.getUUID());
        if (entity == null || entity.isRemoved() || entity.level() != player.level()) {
            return null;
        }
        return entity;
    }

    // 死亡/登出/维度切换等生命周期入口：清理移动限制、临时状态与方块破坏进度
    public static void abortPlayer(UUID casterUuid) {
        PlayerBullEyeCastEntity entity = ACTIVE_BY_CASTER.get(casterUuid);
        if (entity != null) {
            entity.abort(true);
        }
    }

    public static void clearAll() {
        for (PlayerBullEyeCastEntity entity : new ArrayList<>(ACTIVE_BY_CASTER.values())) {
            if (entity != null && !entity.isRemoved()) {
                entity.lifestealTicks = 0;
                entity.releaseMovementControl();
                entity.state = BullEyeState.IDLE;
                entity.discard();
            }
        }
        ACTIVE_BY_CASTER.clear();
    }

    // 激光本体伤害已由光束结算直接吸血，事件入口只处理剩余增益期间的近战实际伤害
    public static void healPlayerFromLifesteal(ServerPlayer player, float actualDamage) {
        PlayerBullEyeCastEntity active = getActiveOnServer(player);
        if (active != null) {
            active.healFromLifesteal(actualDamage);
        }
    }

    public boolean isOwnedBy(UUID uuid) {
        return uuid != null && uuid.equals(this.getCasterUuid());
    }

    @Nullable
    public UUID getCasterUuid() {
        String synced = this.entityData.get(DATA_CASTER_UUID);
        if (!synced.isEmpty()) {
            try {
                return UUID.fromString(synced);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return this.casterUuid;
    }

    public BullEyeState getBullEyeState() {
        return BullEyeState.byId(this.entityData.get(DATA_STATE));
    }

    public int getBullEyeStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public float getBullEyeBeamLength() {
        return this.entityData.get(DATA_BEAM_LENGTH);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, BullEyeState.IDLE.ordinal());
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_BEAM_LENGTH, 0.0F);
        builder.define(DATA_CASTER_UUID, "");
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160.0D * 160.0D;
    }

    private void syncAnchor(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        this.setPos(eye.x, eye.y + CHEST_ANCHOR_Y_OFFSET, eye.z);
    }

    private void syncData() {
        this.entityData.set(DATA_STATE, this.state.ordinal());
        this.entityData.set(DATA_STATE_TICKS, this.stateTicks);
        this.entityData.set(DATA_BEAM_LENGTH, this.beamLength);
        if (this.casterUuid != null) {
            this.entityData.set(DATA_CASTER_UUID, this.casterUuid.toString());
        }
    }

    @Nullable
    private ServerPlayer resolveCaster(ServerLevel level) {
        if (this.casterUuid == null) {
            return null;
        }
        if (this.caster != null && this.caster.getUUID().equals(this.casterUuid)
                && this.caster.level() == level && !this.caster.isRemoved()) {
            return this.caster;
        }
        return level.getEntity(this.casterUuid) instanceof ServerPlayer player ? player : null;
    }

    private static ItemStack heldBullHeadStack(Player player) {
        if (player.getMainHandItem().is(ModItems.BULL_FACE_HEAD.get())) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().is(ModItems.BULL_FACE_HEAD.get())) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    private static boolean isHoldingBullHead(Player player) {
        return !heldBullHeadStack(player).isEmpty();
    }

    private static boolean isUsingBullHead(Player player) {
        return player.isUsingItem() && player.getUseItem().is(ModItems.BULL_FACE_HEAD.get());
    }

    // 方块破坏开关：物品在任意阶段均可切换并实时同步到当前技能实体
    public void setBlockBreakEnabled(boolean enabled) {
        this.blockBreakEnabled = enabled;
    }

    // 收束阶段开始即恢复玩家移动；若此时玩家已松开/切换物品，completeCharge 由实体 tick 负责继续
    public void completeCharge(ServerLevel level) {
        if (this.state != BullEyeState.CHARGING) {
            return;
        }
        ServerPlayer player = this.resolveCaster(level);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            this.abort(false);
            return;
        }
        this.beginFiring(level, player);
    }

    // 蓄力未满 45 刻提前松开或切换物品：仅取消蓄力，不进入冷却、不误发射
    public void cancelCharge(ServerLevel level) {
        if (this.state == BullEyeState.CHARGING) {
            this.abort(false);
        }
    }

    private void beginFiring(ServerLevel level, ServerPlayer player) {
        this.activated = true;
        this.state = BullEyeState.FIRING;
        this.stateTicks = 0;
        this.beamLength = 0.0F;
        this.entityData.set(DATA_STATE, this.state.ordinal());
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.entityData.set(DATA_BEAM_LENGTH, 0.0F);
        // 蓄满 45 刻由服务端自动释放，主动停止弓使用姿势；物品 releaseUsing 只负责提前取消
        player.stopUsingItem();
        this.applyMovementControl(player, false);
        BullEyeSkillSupport.broadcastShake(level, player, SeraphimStats.BULL_EYE_SHAKE_FIRE_BURST_AMPLITUDE,
                SeraphimStats.BULL_EYE_SHAKE_FIRE_BURST_TICKS);
        ModSounds.playAt(level, player, ModSounds.GOLDEN_BEAM, 1.35F, 0.68F);
    }

    private void beginRecovery(ServerLevel level, ServerPlayer player) {
        this.state = BullEyeState.RECOVERY;
        this.stateTicks = 0;
        this.target = null;
        this.hitThisInterval.clear();
        this.blockBreakProgress.clear();
        this.releaseMovementControl();
        this.entityData.set(DATA_STATE, this.state.ordinal());
        this.entityData.set(DATA_STATE_TICKS, 0);
        ModSounds.playAt(level, player, ModSounds.WING_SPREAD, 0.95F, 0.74F);
        this.syncData();
    }

    // 正常结束：恢复移动、进入 520 刻冷却、清空临时数据；实体保留到 205 刻吸血窗口结束
    private void finishSkill(ServerPlayer player) {
        this.state = BullEyeState.IDLE;
        this.stateTicks = 0;
        this.beamLength = 0.0F;
        this.target = null;
        this.hitThisInterval.clear();
        this.blockBreakProgress.clear();
        this.intervalHealed = 0.0D;
        this.lastHealIntervalKey = -1;
        this.releaseMovementControl();
        if (!this.cooldownApplied) {
            this.cooldownApplied = true;
            player.getCooldowns().addCooldown(ModItems.BULL_FACE_HEAD.get(), COOLDOWN_TICKS);
        }
        this.syncData();
        if (this.lifestealTicks <= 0) {
            this.discard();
        }
    }

    // 异常中断/取消：统一清理移动限制、临时数据与方块破坏进度；已进入射击后中断补冷却
    private void abort(boolean applyCooldown) {
        if (this.isRemoved()) {
            return;
        }
        ServerPlayer player = this.caster;
        if (player == null && this.level() instanceof ServerLevel serverLevel) {
            player = this.resolveCaster(serverLevel);
        }
        if (player != null && player.isUsingItem() && player.getUseItem().is(ModItems.BULL_FACE_HEAD.get())) {
            player.stopUsingItem();
        }
        this.releaseMovementControl();
        if (applyCooldown && this.activated && !this.cooldownApplied && player != null) {
            this.cooldownApplied = true;
            player.getCooldowns().addCooldown(ModItems.BULL_FACE_HEAD.get(), COOLDOWN_TICKS);
        }
        if (player != null && this.level() instanceof ServerLevel serverLevel) {
            BullEyeSkillSupport.sendShakeStop(serverLevel, player);
        }
        this.lifestealTicks = 0;
        this.state = BullEyeState.IDLE;
        this.stateTicks = 0;
        this.beamLength = 0.0F;
        this.target = null;
        this.hitThisInterval.clear();
        this.blockBreakProgress.clear();
        this.intervalHealed = 0.0D;
        this.lastHealIntervalKey = -1;
        this.entityData.set(DATA_STATE, BullEyeState.IDLE.ordinal());
        this.entityData.set(DATA_STATE_TICKS, 0);
        this.entityData.set(DATA_BEAM_LENGTH, 0.0F);
        this.discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        this.releaseMovementControl();
        if (this.casterUuid != null && ACTIVE_BY_CASTER.get(this.casterUuid) == this) {
            ACTIVE_BY_CASTER.remove(this.casterUuid);
        }
    }

    private void applyMovementControl(ServerPlayer player, boolean charging) {
        if (!this.movementRestricted) {
            this.originalFlyingSpeed = player.getAbilities().getFlyingSpeed();
            this.movementRestricted = true;
        }
        AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) {
            attribute.removeModifier(MOVE_MODIFIER_ID);
            attribute.addTransientModifier(new AttributeModifier(MOVE_MODIFIER_ID,
                    charging ? CHARGE_MOVE_MULTIPLIER : FIRING_MOVE_MULTIPLIER,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        player.getAbilities().setFlyingSpeed(charging ? 0.0F : this.originalFlyingSpeed * (float) FIRING_FLYING_SPEED_RATIO);
        player.onUpdateAbilities();
    }

    private void releaseMovementControl() {
        ServerPlayer player = this.caster;
        if (player == null && this.level() instanceof ServerLevel serverLevel) {
            player = this.resolveCaster(serverLevel);
        }
        if (player == null) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute != null) {
            attribute.removeModifier(MOVE_MODIFIER_ID);
        }
        if (this.movementRestricted) {
            this.movementRestricted = false;
            player.getAbilities().setFlyingSpeed(this.originalFlyingSpeed);
            player.onUpdateAbilities();
        }
    }

    // 激光与残留增益期间近战共用：实际伤害 20% 治疗，同一 10 刻窗口总治疗封顶 12 且不超过最大生命
    public void healFromLifesteal(float actualDamage) {
        if (actualDamage <= 0.0F || this.lifestealTicks <= 0) {
            return;
        }
        ServerPlayer player = this.caster;
        if (player == null || !player.isAlive() || player.isDeadOrDying()) {
            return;
        }
        float missing = player.getMaxHealth() - player.getHealth();
        if (missing <= 0.0F) {
            return;
        }
        int intervalKey = player.tickCount / SeraphimStats.BULL_EYE_DAMAGE_INTERVAL_TICKS;
        if (intervalKey != this.lastHealIntervalKey) {
            this.lastHealIntervalKey = intervalKey;
            this.intervalHealed = 0.0D;
        }
        double heal = BullEyeSkillSupport.lifestealHealAmount(actualDamage, this.intervalHealed, missing);
        if (heal > 0.0D) {
            player.heal((float) heal);
            this.intervalHealed += heal;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (this.lifestealTicks > 0) {
            --this.lifestealTicks;
        }
        ServerPlayer player = this.resolveCaster(serverLevel);
        if (player == null || !player.isAlive() || player.isSpectator() || player.isRemoved()) {
            if (this.state == BullEyeState.IDLE && this.lifestealTicks <= 0) {
                this.discard();
            } else {
                this.abort(this.activated);
            }
            return;
        }
        this.caster = player;
        if (this.state == BullEyeState.IDLE) {
            if (this.lifestealTicks <= 0) {
                this.discard();
            }
            return;
        }
        this.syncAnchor(player);

        if (this.state != BullEyeState.CHARGING && !isHoldingBullHead(player)) {
            this.abort(this.activated);
            return;
        }

        ++this.stateTicks;
        this.entityData.set(DATA_STATE_TICKS, this.stateTicks);
        switch (this.state) {
            case CHARGING -> this.tickCharging(serverLevel, player);
            case FIRING -> this.tickFiring(serverLevel, player);
            case RECOVERY -> this.tickRecovery(serverLevel, player);
            default -> this.abort(this.activated);
        }
    }

    // 45 刻合并蓄力：前 15 刻对应睁眼，全程聚能；蓄满自动转入射击，无需松开右键
    private void tickCharging(ServerLevel level, ServerPlayer player) {
        if (!isUsingBullHead(player) || !isHoldingBullHead(player)) {
            this.abort(false);
            return;
        }
        Vec3 movement = player.getDeltaMovement();
        if (movement.x != 0.0D || movement.z != 0.0D) {
            player.setDeltaMovement(0.0D, movement.y, 0.0D);
            player.hurtMarked = true;
        }
        this.refreshTarget(level, player);
        this.steerFacingTowards(player, SeraphimStats.BULL_EYE_MAX_TURN_DEGREES_PER_TICK);
        if (this.stateTicks % 2 == 0) {
            if (this.stateTicks <= SeraphimStats.BULL_EYE_EYE_OPEN_TICKS) {
                BullEyeSkillSupport.emitEyeOpenParticles(level, player, this.eyeOrigin());
            } else {
                float progress = Mth.clamp(this.stateTicks / (float) CHARGE_TICKS, 0.0F, 1.0F);
                BullEyeSkillSupport.emitChargingParticles(level, player, this.eyeOrigin(), progress, this.stateTicks);
            }
        }
        if (this.stateTicks == SeraphimStats.BULL_EYE_EYE_OPEN_TICKS) {
            ModSounds.playAt(level, player, ModSounds.DIVINE_CHARGE, 1.05F, 0.72F);
        }
        if ((this.stateTicks - 1) % SeraphimStats.BULL_EYE_SHAKE_CHARGE_INTERVAL_TICKS == 0) {
            float progress = Mth.clamp(this.stateTicks / (float) CHARGE_TICKS, 0.0F, 1.0F);
            float amplitude = Mth.lerp(progress, SeraphimStats.BULL_EYE_SHAKE_CHARGE_MIN_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_CHARGE_MAX_AMPLITUDE);
            BullEyeSkillSupport.broadcastShake(level, player, amplitude,
                    SeraphimStats.BULL_EYE_SHAKE_CHARGE_DURATION_TICKS);
        }
        if (this.stateTicks >= CHARGE_TICKS) {
            this.beginFiring(level, player);
            return;
        }
        this.syncData();
    }

    private void tickFiring(ServerLevel level, ServerPlayer player) {
        this.refreshTarget(level, player);
        this.steerFacingTowards(player, SeraphimStats.BULL_EYE_MAX_TURN_DEGREES_PER_TICK);
        Vec3 origin = this.eyeOrigin();
        Vec3 dir = Vec3.directionFromRotation(this.getXRot(), this.getYRot());
        Vec3 end = origin.add(dir.scale(SeraphimStats.BULL_EYE_BEAM_RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
        double length = SeraphimStats.BULL_EYE_BEAM_RANGE;
        if (hitBlock) {
            length = Math.min(length, origin.distanceTo(blockHit.getLocation()));
        }
        this.beamLength = (float) length;
        this.entityData.set(DATA_BEAM_LENGTH, this.beamLength);
        if (this.blockBreakEnabled) {
            BullEyeSkillSupport.tickBlockBreaking(level, player, origin, dir, length, this.blockBreakProgress);
        }

        boolean damageTick = (this.stateTicks - 1) % SeraphimStats.BULL_EYE_DAMAGE_INTERVAL_TICKS == 0;
        boolean anyHit = false;
        if (damageTick) {
            this.hitThisInterval.clear();
            anyHit = BullEyeSkillSupport.applyBeamDamage(level, player, origin, dir, length,
                    this.hitThisInterval, e -> isValidPlayerBullTarget(player, e), this::healFromLifesteal);
        }
        if ((this.stateTicks - 1) % SeraphimStats.BULL_EYE_SHAKE_FIRE_INTERVAL_TICKS == 0 && this.stateTicks > 1) {
            BullEyeSkillSupport.broadcastShake(level, player, SeraphimStats.BULL_EYE_SHAKE_FIRE_SUSTAIN_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_FIRE_SUSTAIN_TICKS);
        }
        if (damageTick && (anyHit || hitBlock)) {
            BullEyeSkillSupport.broadcastShake(level, player, SeraphimStats.BULL_EYE_SHAKE_HIT_AMPLITUDE,
                    SeraphimStats.BULL_EYE_SHAKE_HIT_TICKS);
        }
        if (this.stateTicks % 2 == 0) {
            Vec3 impactPoint = hitBlock ? blockHit.getLocation() : end;
            BullEyeSkillSupport.emitBeamMaintenanceParticles(level, player, origin, dir, length, impactPoint, hitBlock);
        }
        if (this.stateTicks >= FIRING_TICKS) {
            this.beginRecovery(level, player);
            return;
        }
        this.syncData();
    }

    private void tickRecovery(ServerLevel level, ServerPlayer player) {
        if (this.stateTicks % 2 == 0) {
            float progress = Mth.clamp(this.stateTicks / (float) RECOVERY_TICKS, 0.0F, 1.0F);
            BullEyeSkillSupport.emitRecoveryParticles(level, this.eyeOrigin(), progress, this.stateTicks);
        }
        if (this.stateTicks >= RECOVERY_TICKS) {
            this.finishSkill(player);
            return;
        }
        this.syncData();
    }

    private void refreshTarget(ServerLevel level, ServerPlayer player) {
        double range = SeraphimStats.BULL_EYE_TARGET_SEARCH_RANGE;
        if (this.target != null && (!isValidPlayerBullTarget(player, this.target)
                || this.target.distanceToSqr(player) > range * range)) {
            this.target = null;
        }
        if (this.target == null && (this.stateTicks <= 1 || this.stateTicks % 5 == 0)) {
            this.target = this.findTarget(level, player, range);
        }
    }

    // 玩家版目标过滤：允许其他玩家与模组 BOSS，仅排除施法者自身、创造/旁观玩家与玩家方召唤物
    private static boolean isValidPlayerBullTarget(ServerPlayer caster, LivingEntity candidate) {
        if (candidate == null || candidate == caster || candidate.isRemoved() || !candidate.isAlive()
                || candidate.isSpectator()) {
            return false;
        }
        if (candidate instanceof Player other && (other.isCreative() || other.isSpectator())) {
            return false;
        }
        return !(candidate instanceof SolarSpiritEntity) && !(candidate instanceof PlayerCoreDaggerEntity)
                && !(candidate instanceof CoreDaggerEntity);
    }

    @Nullable
    private LivingEntity findTarget(ServerLevel level, ServerPlayer player, double range) {
        AABB box = player.getBoundingBox().inflate(range);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> isValidPlayerBullTarget(player, e));
        Vec3 origin = this.eyeOrigin();
        Vec3 view = Vec3.directionFromRotation(Mth.clamp(player.getXRot(), -80.0F, 80.0F), player.getYRot());
        LivingEntity best = null;
        double bestAlign = -Double.MAX_VALUE;
        double bestDistance = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distSqr = candidate.distanceToSqr(player);
            if (distSqr > range * range) {
                continue;
            }
            Vec3 delta = candidate.getBoundingBox().getCenter().subtract(origin);
            if (delta.lengthSqr() < 1.0E-6D) {
                continue;
            }
            // 优先保留玩家视线附近的目标，供小锥角辅助吸附；同对齐度取更近者
            double align = view.dot(delta.normalize());
            if (align > bestAlign + 1.0E-4D || (Math.abs(align - bestAlign) <= 1.0E-4D && distSqr < bestDistance)) {
                bestAlign = align;
                bestDistance = distSqr;
                best = candidate;
            }
        }
        return best;
    }

    // 平滑转向：默认跟踪玩家当前视角；仅当目标在视线小锥角内时吸附目标方向，每轴最多转 1.1°/刻
    private void steerFacingTowards(ServerPlayer player, double maxTurnDegrees) {
        float desiredYaw = player.getYRot();
        float desiredPitch = Mth.clamp(player.getXRot(), -80.0F, 80.0F);
        if (this.target != null) {
            Vec3 from = this.eyeOrigin();
            Vec3 delta = this.target.getBoundingBox().getCenter().subtract(from);
            if (delta.lengthSqr() > 1.0E-6D) {
                Vec3 viewDir = Vec3.directionFromRotation(desiredPitch, desiredYaw);
                Vec3 targetDir = delta.normalize();
                double dot = Mth.clamp(viewDir.dot(targetDir), -1.0D, 1.0D);
                double angle = Math.toDegrees(Math.acos(dot));
                if (angle <= AIM_ASSIST_CONE_DEGREES) {
                    double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
                    desiredYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
                    desiredPitch = Mth.clamp((float) -Math.toDegrees(
                            Math.atan2(delta.y, Math.max(horizontal, 1.0E-6D))), -80.0F, 80.0F);
                }
            }
        }
        float newYaw = this.lastYaw;
        float newPitch = this.lastPitch;
        float yawDelta = Mth.wrapDegrees(desiredYaw - newYaw);
        float pitchDelta = Mth.wrapDegrees(desiredPitch - newPitch);
        newYaw += (float) Mth.clamp(yawDelta, -maxTurnDegrees, maxTurnDegrees);
        newPitch += (float) Mth.clamp(pitchDelta, -maxTurnDegrees, maxTurnDegrees);
        newPitch = Mth.clamp(newPitch, -80.0F, 80.0F);
        this.applyFacing(newYaw, newPitch);
    }

    private void applyFacing(float newYaw, float newPitch) {
        float prevYaw = this.lastYaw;
        float prevPitch = this.lastPitch;
        this.lastYaw = newYaw;
        this.lastPitch = newPitch;
        this.setYRot(newYaw);
        this.setXRot(newPitch);
        this.yRotO = prevYaw;
        this.xRotO = prevPitch;
    }

    public Vec3 eyeOrigin() {
        return BullEyeSkillSupport.eyeOrigin(this, PLAYER_EYE_LOCAL_X, PLAYER_EYE_LOCAL_Y, PLAYER_EYE_LOCAL_Z);
    }
}
