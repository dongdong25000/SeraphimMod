package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimPhase3RoarSkillController.RoarState;
import com.seraphim.mod.item.LionFaceHeadItem;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 玩家「狮面首头颅」技能实体：服务端驱动蓄力→持续激活→主动冲锋/方块破坏开关→结束/冷却，
// 伤害、碰撞、方块破坏与狮首粒子全部复用 RoarSkillSupport（与 BOSS 第三阶段同源），客户端只负责按同步状态渲染
public class PlayerRoarCastEntity extends Entity {
    public static final int CHARGE_TICKS = 24;
    public static final int DURATION_TICKS = 320;
    public static final int COOLDOWN_TICKS = 320;
    public static final int MAX_MANUAL_CHARGES = 3;
    // 激活期间持续移动速度加成（乘算总速度）
    public static final double SPEED_BONUS = 0.50D;
    // 手动冲锋：在现有水平速度基础上叠加视角方向动量并封顶，避免连续触发无限叠速或异常飞行
    public static final double MANUAL_BOOST = 2.20D;
    public static final double MANUAL_SPEED_CAP = 2.50D;
    public static final double MANUAL_VERTICAL_CAP = 0.40D;
    // 玩家版狮首中心相对玩家脚底更靠前下方，贴近玩家；渲染器与碰撞中心共用同一偏移
    public static final double LION_CENTER_Y = 2.10D;
    public static final double LION_CENTER_Z = -1.70D;
    // 低于该实际位移视为静止：不结算碰撞伤害、不破坏方块，避免站立时持续生效
    public static final double MOVE_EPSILON = 0.06D;

    private static final ResourceLocation SPEED_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "player_lion_roar_speed");

    private static final EntityDataAccessor<Integer> DATA_ROAR_STATE =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICKS =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DURATION_LEFT =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHARGES_LEFT =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_BLOCK_BREAK =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.BOOLEAN);
    // 施法者 UUID 必须同步到客户端：客户端屏幕光晕、六翼复用层与物品查找都依赖它识别所属实体
    private static final EntityDataAccessor<String> DATA_CASTER_UUID =
            SynchedEntityData.defineId(PlayerRoarCastEntity.class, EntityDataSerializers.STRING);

    // 每名玩家独立：服务端以施法者 UUID 索引，用于物品查找与死亡/登出/维度切换等生命周期清理
    private static final Map<UUID, PlayerRoarCastEntity> ACTIVE_BY_CASTER = new HashMap<>();

    @Nullable
    private UUID casterUuid;
    @Nullable
    private ServerPlayer caster;
    private boolean activated;
    private boolean cooldownApplied;
    private RoarState state = RoarState.IDLE;
    private int stateTicks;
    private int activeTicksLeft;
    private int manualChargesLeft = MAX_MANUAL_CHARGES;
    private boolean blockBreakEnabled = true;
    // 连续移动段内已命中目标去重；仅在技能激活与每次主动冲锋时清空，从而允许冲锋重新命中旧目标
    private final Set<UUID> hitThisSegment = new HashSet<>();
    private Vec3 lastLionCenter = Vec3.ZERO;
    private Vec3 lastPlayerPos = Vec3.ZERO;
    private Vec3 chargeDir = Vec3.ZERO;

    public PlayerRoarCastEntity(EntityType<? extends PlayerRoarCastEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
    }

    // 玩家开始使用狮面首头颅（蓄力第 0 刻）：生成狮首蓄力实体并立即播报狮吼与六翼展开
    public static PlayerRoarCastEntity startCharge(ServerLevel level, ServerPlayer caster) {
        PlayerRoarCastEntity entity = new PlayerRoarCastEntity(ModEntities.PLAYER_ROAR_CAST.get(), level);
        entity.caster = caster;
        entity.casterUuid = caster.getUUID();
        entity.entityData.set(DATA_CASTER_UUID, caster.getUUID().toString());
        entity.state = RoarState.ROAR;
        entity.syncAnchor(caster);
        entity.syncData();
        level.addFreshEntity(entity);
        ACTIVE_BY_CASTER.put(caster.getUUID(), entity);
        DivineShockwaveEntity.spawnVisualHalo(level, caster);
        ModSounds.playAt(level, caster, ModSounds.LION_ROAR, 0.55F, 1.0F);
        ModSounds.playAt(level, caster, ModSounds.WING_SPREAD, 0.75F, 1.0F);
        return entity;
    }

    // 物品与客户端共用：按玩家附近扫描自身施法实体，避免客户端缺少服务端索引表
    @Nullable
    public static PlayerRoarCastEntity findActive(Player player) {
        for (PlayerRoarCastEntity cast : player.level().getEntitiesOfClass(PlayerRoarCastEntity.class,
                player.getBoundingBox().inflate(24.0D), e -> e.isOwnedBy(player.getUUID()))) {
            if (!cast.isRemoved()) {
                return cast;
            }
        }
        return null;
    }

    @Nullable
    public static PlayerRoarCastEntity getActiveOnServer(ServerPlayer player) {
        PlayerRoarCastEntity entity = ACTIVE_BY_CASTER.get(player.getUUID());
        if (entity == null || entity.isRemoved() || entity.level() != player.level()) {
            return null;
        }
        return entity;
    }

    // 死亡/登出/维度切换等服务端生命周期事件入口：清理临时效果并结束技能
    public static void abortPlayer(UUID casterUuid) {
        PlayerRoarCastEntity entity = ACTIVE_BY_CASTER.get(casterUuid);
        if (entity != null) {
            entity.abort(true);
        }
    }

    public static void clearAll() {
        for (PlayerRoarCastEntity entity : new ArrayList<>(ACTIVE_BY_CASTER.values())) {
            if (entity != null && !entity.isRemoved()) {
                entity.cleanupSpeedModifier();
                entity.state = RoarState.IDLE;
                entity.discard();
            }
        }
        ACTIVE_BY_CASTER.clear();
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

    // 已正式激活（非蓄力中）：物品依据同步状态判断当前右键应触发冲锋/切换而非重新蓄力
    public boolean isSkillActive() {
        RoarState current = this.getRoarState();
        return current != RoarState.IDLE && current != RoarState.ROAR;
    }

    public RoarState getRoarState() {
        return RoarState.byId(this.entityData.get(DATA_ROAR_STATE));
    }

    public int getRoarStateTicks() {
        return this.entityData.get(DATA_STATE_TICKS);
    }

    public int getDurationTicksLeft() {
        return this.entityData.get(DATA_DURATION_LEFT);
    }

    public int getManualChargesLeft() {
        return this.entityData.get(DATA_CHARGES_LEFT);
    }

    public boolean isBlockBreakEnabled() {
        return this.entityData.get(DATA_BLOCK_BREAK);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ROAR_STATE, RoarState.IDLE.ordinal());
        builder.define(DATA_STATE_TICKS, 0);
        builder.define(DATA_DURATION_LEFT, 0);
        builder.define(DATA_CHARGES_LEFT, MAX_MANUAL_CHARGES);
        builder.define(DATA_BLOCK_BREAK, true);
        builder.define(DATA_CASTER_UUID, "");
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160.0D * 160.0D;
    }

    private void syncAnchor(ServerPlayer player) {
        this.setPos(player.getX(), player.getY(), player.getZ());
        this.setYRot(player.getYRot());
        this.setXRot(player.getXRot());
    }

    private void syncData() {
        this.entityData.set(DATA_ROAR_STATE, this.state.ordinal());
        this.entityData.set(DATA_STATE_TICKS, this.stateTicks);
        this.entityData.set(DATA_DURATION_LEFT, Math.max(0, this.activeTicksLeft));
        this.entityData.set(DATA_CHARGES_LEFT, this.manualChargesLeft);
        this.entityData.set(DATA_BLOCK_BREAK, this.blockBreakEnabled);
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

    private static boolean isHoldingLionHead(Player player) {
        return !heldLionHeadStack(player).isEmpty();
    }

    private static ItemStack heldLionHeadStack(Player player) {
        if (player.getMainHandItem().is(ModItems.LION_FACE_HEAD.get())) {
            return player.getMainHandItem();
        }
        if (player.getOffhandItem().is(ModItems.LION_FACE_HEAD.get())) {
            return player.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    // 与 BOSS 相同公式，但玩家版使用更贴近玩家的狮首中心偏移
    private static Vec3 lionCenterOf(Entity entity) {
        double localY = LION_CENTER_Y;
        double localZ = LION_CENTER_Z;
        double pitchRad = Math.toRadians(-entity.getXRot());
        double y1 = localY * Math.cos(pitchRad) - localZ * Math.sin(pitchRad);
        double z1 = localY * Math.sin(pitchRad) + localZ * Math.cos(pitchRad);
        double yawRad = Math.toRadians(entity.getYRot());
        double xOff = z1 * Math.sin(yawRad);
        double zOff = -z1 * Math.cos(yawRad);
        return new Vec3(entity.getX() + xOff, entity.getY() + y1, entity.getZ() + zOff);
    }

    private static boolean isUsingLionHead(Player player) {
        return player.isUsingItem() && player.getUseItem().is(ModItems.LION_FACE_HEAD.get());
    }

    // 蓄力完成：物品 releaseUsing 在蓄满 24 刻后松开右键时调用；开始计算 320 刻持续时间并施加移速加成
    public void activate(ServerLevel level) {
        if (this.activated || this.state == RoarState.IDLE || this.state == RoarState.END) {
            return;
        }
        ServerPlayer player = this.resolveCaster(level);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            this.abort(false);
            return;
        }
        this.activated = true;
        this.state = RoarState.ACTIVE;
        this.stateTicks = 0;
        this.activeTicksLeft = DURATION_TICKS;
        this.manualChargesLeft = MAX_MANUAL_CHARGES;
        // 方块破坏开关沿用物品自身保存的当前设置（默认开启），不因每次激活重置
        this.blockBreakEnabled = LionFaceHeadItem.isBlockBreakEnabled(heldLionHeadStack(player));
        this.hitThisSegment.clear();
        this.lastPlayerPos = player.position();
        this.lastLionCenter = lionCenterOf(player);
        this.addSpeedModifier(player);
        Vec3 center = this.lastLionCenter;
        RoarSkillSupport.emitImpactEffects(level, player, center);
        ModSounds.playAt(level, player, ModSounds.LION_ROAR, 0.6F, 1.05F);
        this.syncData();
    }

    private void addSpeedModifier(ServerPlayer player) {
        AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attribute == null) {
            return;
        }
        attribute.removeModifier(SPEED_MODIFIER_ID);
        attribute.addTransientModifier(new AttributeModifier(SPEED_MODIFIER_ID, SPEED_BONUS,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private void cleanupSpeedModifier() {
        if (this.caster != null) {
            AttributeInstance attribute = this.caster.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attribute != null) {
                attribute.removeModifier(SPEED_MODIFIER_ID);
            }
        }
    }

    // 方块破坏开关：物品在非激活/激活期间均可切换并同步到当前技能实体
    public void setBlockBreakEnabled(boolean enabled) {
        this.blockBreakEnabled = enabled;
        this.syncData();
    }

    // 普通右键主动冲锋：消耗一次独立次数，给予视角方向向前动量并清空命中去重，允许重新命中旧目标
    public boolean triggerManualCharge(ServerPlayer player) {
        if (!this.activated || this.state == RoarState.IDLE || this.state == RoarState.END
                || this.manualChargesLeft <= 0 || !this.isOwnedBy(player.getUUID())
                || player.level() != this.level()) {
            return false;
        }
        --this.manualChargesLeft;
        int usedIndex = MAX_MANUAL_CHARGES - this.manualChargesLeft;
        this.state = usedIndex == 1 ? RoarState.CHARGE_1
                : usedIndex == 2 ? RoarState.CHARGE_2 : RoarState.CHARGE_3;
        this.stateTicks = 0;
        this.hitThisSegment.clear();

        Vec3 look = player.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() < 1.0E-6D) {
            horizontal = Vec3.directionFromRotation(0.0F, player.getYRot());
        }
        Vec3 dir = horizontal.normalize();
        this.chargeDir = dir;
        Vec3 current = player.getDeltaMovement();
        Vec3 horizontalVel = new Vec3(current.x, 0.0D, current.z).add(dir.scale(MANUAL_BOOST));
        double horizontalLen = horizontalVel.length();
        if (horizontalLen > MANUAL_SPEED_CAP) {
            horizontalVel = horizontalVel.scale(MANUAL_SPEED_CAP / horizontalLen);
        }
        // 保留原有纵向动量但封顶，避免叠加跳跃/飞行时出现异常飞行
        double vertical = Mth.clamp(current.y, -MANUAL_VERTICAL_CAP, MANUAL_VERTICAL_CAP);
        player.setDeltaMovement(horizontalVel.x, vertical, horizontalVel.z);
        player.hurtMarked = true;
        player.hasImpulse = true;

        player.displayClientMessage(Component.translatable(
                "message.seraphim.lion_face_head.charge_used", usedIndex), true);
        this.lastPlayerPos = player.position();
        this.lastLionCenter = lionCenterOf(player);
        Vec3 center = this.lastLionCenter;
        RoarSkillSupport.emitImpactEffects((ServerLevel) this.level(), player, center);
        ModSounds.playAt((ServerLevel) this.level(), player, ModSounds.DIVINE_SHOCKWAVE, 0.55F, 1.0F);
        ModSounds.playAt((ServerLevel) this.level(), player, ModSounds.DIVINE_IMPACT, 0.6F, 0.95F);
        this.syncData();
        return true;
    }

    private void beginEnd(ServerLevel level, ServerPlayer player) {
        this.state = RoarState.END;
        this.stateTicks = 0;
        this.cleanupSpeedModifier();
        if (!this.cooldownApplied) {
            this.cooldownApplied = true;
            player.getCooldowns().addCooldown(ModItems.LION_FACE_HEAD.get(), COOLDOWN_TICKS);
        }
        ModSounds.playAt(level, player, ModSounds.WING_SPREAD, 0.7F, 0.75F);
        this.syncData();
    }

    // 异常中断/取消：统一清理速度加成与碰撞状态；已激活技能中断时同样进入冷却，蓄力中途取消不触发冷却
    private void abort(boolean applyCooldown) {
        if (this.isRemoved()) {
            return;
        }
        this.cleanupSpeedModifier();
        if (applyCooldown && this.activated && !this.cooldownApplied && this.caster != null) {
            this.cooldownApplied = true;
            this.caster.getCooldowns().addCooldown(ModItems.LION_FACE_HEAD.get(), COOLDOWN_TICKS);
        }
        this.state = RoarState.IDLE;
        this.entityData.set(DATA_ROAR_STATE, RoarState.IDLE.ordinal());
        this.discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        this.cleanupSpeedModifier();
        if (this.casterUuid != null && ACTIVE_BY_CASTER.get(this.casterUuid) == this) {
            ACTIVE_BY_CASTER.remove(this.casterUuid);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ServerPlayer player = this.resolveCaster(serverLevel);
        if (player == null || !player.isAlive() || player.isSpectator() || player.isRemoved()) {
            this.abort(this.activated);
            return;
        }
        if (this.state == RoarState.IDLE || this.state == RoarState.END) {
            if (this.state == RoarState.END) {
                this.tickEnd(serverLevel, player);
            }
            return;
        }
        this.caster = player;
        this.syncAnchor(player);

        if (!this.activated) {
            // 蓄力阶段：需持续按住使用并在满 24 刻后松开才激活；切换物品/提前松开都会取消本次蓄力（不进入冷却）
            if (!isUsingLionHead(player)) {
                this.abort(false);
                return;
            }
            // 超过 24 刻后保持蓄满姿态等待松开，状态刻数封顶用于稳定渲染
            this.stateTicks = Math.min(this.stateTicks + 1, SeraphimStats.ROAR_ROAR_TICKS);
            RoarSkillSupport.emitRoarParticles(serverLevel, lionCenterOf(player), this.stateTicks);
            this.syncData();
            return;
        }

        if (!isHoldingLionHead(player)) {
            this.abort(true);
            return;
        }
        this.tickActiveMovement(serverLevel, player);
        --this.activeTicksLeft;
        if (this.activeTicksLeft <= 0) {
            this.beginEnd(serverLevel, player);
            return;
        }
        ++this.stateTicks;
        if (this.state.isCharge() && this.stateTicks >= SeraphimStats.ROAR_CHARGE_TICKS) {
            this.state = RoarState.ACTIVE;
            this.stateTicks = 0;
        }
        this.syncData();
    }

    private void tickEnd(ServerLevel level, ServerPlayer player) {
        ++this.stateTicks;
        RoarSkillSupport.emitEndParticles(level, lionCenterOf(player), this.stateTicks);
        this.syncData();
        if (this.stateTicks >= SeraphimStats.ROAR_END_TICKS) {
            this.discard();
        }
    }

    // 服务端每刻以玩家实际位移作为速度计算伤害；静止时不触发碰撞伤害与方块破坏
    private void tickActiveMovement(ServerLevel level, ServerPlayer player) {
        Vec3 currentPos = player.position();
        Vec3 currentCenter = lionCenterOf(player);
        double actualSpeed = currentPos.distanceTo(this.lastPlayerPos);
        Vec3 centerDelta = currentCenter.subtract(this.lastLionCenter);
        if (actualSpeed >= MOVE_EPSILON) {
            RoarSkillSupport.applyPathDamage(level, player, this.lastLionCenter, currentCenter, actualSpeed,
                    target -> isValidPlayerTarget(player, target), this.hitThisSegment);
            if (this.blockBreakEnabled) {
                RoarSkillSupport.breakBlocksAlongPath(level, player, player, this.lastLionCenter, currentCenter);
            }
            if (centerDelta.lengthSqr() > 1.0E-6D && this.tickCount % 2 == 0) {
                Vec3 dir = this.state.isCharge() && this.chargeDir.lengthSqr() > 1.0E-6D
                        ? this.chargeDir : centerDelta.normalize();
                RoarSkillSupport.emitChargeTrailParticles(level, currentCenter, dir, this.tickCount);
            }
        }
        if (this.tickCount % 3 == 0) {
            RoarSkillSupport.emitPauseParticles(level, currentCenter, this.tickCount);
        }
        this.lastLionCenter = currentCenter;
        this.lastPlayerPos = currentPos;
    }

    // 玩家版沿用 BOSS 原技能目标判定（存活、非无敌、非旁观，允许其他玩家与模组 BOSS），
    // 仅排除施法者自身与玩家方友方召唤物，避免玩家技能完全打不到第三阶段 BOSS 或其他测试目标
    private static boolean isValidPlayerTarget(ServerPlayer caster, LivingEntity candidate) {
        if (candidate == null || candidate == caster || candidate.isRemoved() || !candidate.isAlive()
                || candidate.isSpectator()) {
            return false;
        }
        if (candidate instanceof Player other && (other.isCreative() || other.isSpectator())) {
            return false;
        }
        return !(candidate instanceof SolarSpiritEntity) && !(candidate instanceof PlayerCoreDaggerEntity);
    }
}
