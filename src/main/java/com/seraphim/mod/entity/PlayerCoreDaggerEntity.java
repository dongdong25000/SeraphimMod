package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 玩家投掷的鲜血核心匕首：独立于 BOSS 的 CoreDaggerEntity；保留附着跟随与每秒刀雨，
// 并新增飞行、停留、召回、取回状态与玩家所有权。引用渲染器复用 BloodDaggerGeometry。
public class PlayerCoreDaggerEntity extends Mob {
    private static final String OWNER_TAG = "Owner";
    private static final String STATE_TAG = "DaggerState";
    private static final String TARGET_TAG = "AttachTarget";
    private static final String OFFSET_TAG = "AttachOffset";
    private static final String RAIN_TICKS_TAG = "RainTicks";
    private static final String FLYING_TICKS_TAG = "FlyingTicks";
    private static final String STORED_TAG = "StoredDagger";
    private static final Component DISPLAY_NAME = Component.translatable("entity.seraphim.player_core_dagger");
    private static final double RECALL_SPEED = 1.1D;
    private static final double RECALL_FINISH_DISTANCE = 1.8D;

    public enum State {
        FLYING, ATTACHED, DEPLOYED, RECALLING, RETRIEVED
    }

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID attachedTargetUuid;
    private Vec3 attachOffset = Vec3.ZERO;
    private boolean attachmentDetached;
    private State state = State.FLYING;
    private int rainTicks;
    private int flyingTicks;
    private boolean retrieved;
    private ItemStack storedDagger = new ItemStack(ModItems.BLOOD_DAGGER.get());

    public PlayerCoreDaggerEntity(EntityType<? extends PlayerCoreDaggerEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.setInvulnerable(true);
        this.setCustomName(DISPLAY_NAME);
        this.setCustomNameVisible(true);
    }

    public PlayerCoreDaggerEntity(ServerLevel level, ServerPlayer owner, Vec3 spawnPos, Vec3 direction,
                                  ItemStack storedDagger) {
        this(ModEntities.PLAYER_CORE_DAGGER.get(), level);
        this.ownerUuid = owner.getUUID();
        this.storedDagger = storedDagger.copy();
        this.storedDagger.setCount(1);
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(direction.normalize().scale(SeraphimStats.THROWN_DAGGER_SPEED));
        this.state = State.FLYING;
    }

    // 由玩家投掷物命中/落地后实体化：默认停留在生成位置并开始自动刀雨
    public PlayerCoreDaggerEntity(ServerLevel level, ServerPlayer owner, Vec3 spawnPos, ItemStack storedDagger) {
        this(ModEntities.PLAYER_CORE_DAGGER.get(), level);
        this.ownerUuid = owner.getUUID();
        this.storedDagger = storedDagger.copy();
        this.storedDagger.setCount(1);
        this.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        this.setDeltaMovement(Vec3.ZERO);
        this.state = State.DEPLOYED;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void registerGoals() {
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    public boolean isOwnedBy(UUID uuid) {
        return this.ownerUuid != null && this.ownerUuid.equals(uuid);
    }

    public ItemStack getStoredDagger() {
        return this.storedDagger.copy();
    }

    public State getDaggerState() {
        return this.state;
    }

    public void startRecall(ServerPlayer owner) {
        if (this.retrieved || !this.isOwnedBy(owner.getUUID())) {
            return;
        }
        this.state = State.RECALLING;
        this.rainTicks = 0;
        this.attachmentDetached = true;
        this.attachedTargetUuid = null;
        this.setDeltaMovement(Vec3.ZERO);
        if (this.level() instanceof ServerLevel serverLevel) {
            ModSounds.playAt(serverLevel, this, ModSounds.BLOOD_RELEASE, 0.8F, 1.25F);
        }
    }

    public boolean markRetrieved() {
        if (this.retrieved) {
            return false;
        }
        this.retrieved = true;
        this.state = State.RETRIEVED;
        return true;
    }

    public boolean isRetrieved() {
        return this.retrieved;
    }

    public void stopRecall() {
        if (this.state == State.RECALLING) {
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            return;
        }
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.retrieved || this.state == State.RETRIEVED) {
            this.discard();
            return;
        }
        if (this.ownerUuid == null) {
            this.discard();
            return;
        }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(this.ownerUuid);
        if (owner != null && !PlayerCoreDaggerManager.isActive(owner, this.getUUID())) {
            // 玩家在线但当前绑定的核心匕首已不是这一把：过期实体清理
            this.discard();
            return;
        }
        if (owner == null && (this.state == State.FLYING || this.state == State.RECALLING)) {
            // 玩家离线时停止飞行/召回，留在世界等待上线召回
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
        }
        switch (this.state) {
            case FLYING -> this.tickFlying(level, owner);
            case ATTACHED -> this.tickAttached(level, owner);
            case DEPLOYED -> this.tickDeployed(level, owner);
            case RECALLING -> this.tickRecalling(level, owner);
            case RETRIEVED -> this.discard();
        }
    }

    private void tickFlying(ServerLevel level, @Nullable ServerPlayer owner) {
        if (owner == null) {
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (++this.flyingTicks >= SeraphimStats.THROWN_DAGGER_MAX_LIFETIME_TICKS) {
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 movement = this.getDeltaMovement();
        Vec3 next = this.position().add(movement);
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof LivingEntity living
                && this.canHitEntity(living)) {
            Vec3 hitPos = entityHit.getLocation();
            this.setPos(hitPos.x, hitPos.y, hitPos.z);
            this.bindAttachedTarget(living, hitPos);
            this.state = State.ATTACHED;
            this.setDeltaMovement(Vec3.ZERO);
            this.playImpact(level, hitPos);
            return;
        }
        if (hitResult.getType() == HitResult.Type.BLOCK) {
            Vec3 hitPos = hitResult.getLocation();
            this.setPos(hitPos.x, hitPos.y, hitPos.z);
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
            this.playImpact(level, hitPos);
            return;
        }
        if (next.y < level.getMinBuildHeight() - 16.0D) {
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        this.setPos(next.x, next.y, next.z);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                this.getX(), this.getY() + 0.65D, this.getZ(), 2, 0.05D, 0.05D, 0.05D, 0.0D);
    }

    private void tickAttached(ServerLevel level, @Nullable ServerPlayer owner) {
        this.setDeltaMovement(Vec3.ZERO);
        if (this.attachedTargetUuid == null || this.attachmentDetached) {
            this.state = State.DEPLOYED;
            this.tickRain(level, owner);
            return;
        }
        Entity target = level.getEntity(this.attachedTargetUuid);
        if (target == null) {
            // 目标卸载/跨维度：保持当前位置，等待目标重新加载
            this.tickRain(level, owner);
            return;
        }
        if (!(target instanceof LivingEntity living) || !living.isAlive()) {
            this.attachmentDetached = true;
            this.state = State.DEPLOYED;
            this.tickRain(level, owner);
            return;
        }
        Vec3 pos = living.position().add(this.attachOffset);
        this.setPos(pos.x, pos.y, pos.z);
        this.tickRain(level, owner);
    }

    private void tickDeployed(ServerLevel level, @Nullable ServerPlayer owner) {
        this.setDeltaMovement(Vec3.ZERO);
        this.tickRain(level, owner);
    }

    private void tickRecalling(ServerLevel level, @Nullable ServerPlayer owner) {
        if (owner == null || !owner.isAlive() || owner.level() != level) {
            this.state = State.DEPLOYED;
            this.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 target = owner.getEyePosition().add(0.0D, -0.25D, 0.0D);
        Vec3 delta = target.subtract(this.position());
        double distance = delta.length();
        if (distance <= RECALL_FINISH_DISTANCE) {
            PlayerCoreDaggerManager.finishReturn(owner, this);
            return;
        }
        Vec3 step = delta.normalize().scale(Math.min(RECALL_SPEED, distance));
        this.setPos(this.getX() + step.x, this.getY() + step.y, this.getZ() + step.z);
        this.setDeltaMovement(step);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                this.getX(), this.getY() + 0.65D, this.getZ(), 3, 0.08D, 0.08D, 0.08D, 0.0D);
    }

    private void tickRain(ServerLevel level, @Nullable ServerPlayer owner) {
        if (owner == null || !owner.isAlive()) {
            return;
        }
        if (++this.rainTicks >= SeraphimStats.BLOOD_SANCTUARY_RAIN_INTERVAL_TICKS) {
            this.rainTicks = 0;
            this.summonDaggerRain(level, owner);
        }
    }

    // 与 BOSS 核心匕首相同：以自身为中心、上方 10 格、10×10 区域随机 5～8 把，每把伤害 12
    private void summonDaggerRain(ServerLevel level, ServerPlayer owner) {
        int count = SeraphimStats.BLOOD_SANCTUARY_RAIN_MIN_COUNT
                + this.random.nextInt(SeraphimStats.BLOOD_SANCTUARY_RAIN_MAX_COUNT
                - SeraphimStats.BLOOD_SANCTUARY_RAIN_MIN_COUNT + 1);
        double halfExtent = SeraphimStats.BLOOD_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int i = 0; i < count; i++) {
            double offsetX = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            double offsetZ = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            Vec3 spawnPos = new Vec3(this.getX() + offsetX,
                    this.getY() + SeraphimStats.BLOOD_RAIN_HEIGHT_OFFSET,
                    this.getZ() + offsetZ);
            DaggerProjectionEntity projection = new DaggerProjectionEntity(level, owner, spawnPos,
                    new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D));
            level.addFreshEntity(projection);
        }
    }

    public void bindAttachedTarget(LivingEntity target, Vec3 materializePos) {
        this.attachedTargetUuid = target.getUUID();
        this.attachOffset = materializePos.subtract(target.position());
        this.attachmentDetached = false;
        this.rainTicks = 0;
        this.state = State.ATTACHED;
        this.setDeltaMovement(Vec3.ZERO);
    }

    private boolean canHitEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (living instanceof PlayerCoreDaggerEntity || living instanceof CoreDaggerEntity) {
            return false;
        }
        if (this.ownerUuid != null && this.ownerUuid.equals(living.getUUID())) {
            return false;
        }
        if (!living.isAlive() || living.isSpectator()) {
            return false;
        }
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return true;
    }

    private void playImpact(ServerLevel level, Vec3 pos) {
        ModSounds.playAt(level, pos, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST, pos.x, pos.y, pos.z,
                24, 0.3D, 0.3D, 0.3D, 0.05D);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(this.level() instanceof ServerLevel)) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.CONSUME;
        }
        if (!this.isOwnedBy(serverPlayer.getUUID())) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.not_owner"), true);
            return InteractionResult.CONSUME;
        }
        if (!serverPlayer.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (this.retrieved) {
            return InteractionResult.CONSUME;
        }
        PlayerCoreDaggerManager.retrieve(serverPlayer, this);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_TAG, this.ownerUuid);
        }
        tag.putInt(STATE_TAG, this.state.ordinal());
        tag.putInt(RAIN_TICKS_TAG, this.rainTicks);
        tag.putInt(FLYING_TICKS_TAG, this.flyingTicks);
        tag.putBoolean("Retrieved", this.retrieved);
        if (this.attachedTargetUuid != null) {
            tag.putUUID(TARGET_TAG, this.attachedTargetUuid);
            tag.putDouble(OFFSET_TAG + "X", this.attachOffset.x);
            tag.putDouble(OFFSET_TAG + "Y", this.attachOffset.y);
            tag.putDouble(OFFSET_TAG + "Z", this.attachOffset.z);
        }
        tag.putBoolean("AttachDetached", this.attachmentDetached);
        ItemStack stored = this.storedDagger.isEmpty()
                ? new ItemStack(ModItems.BLOOD_DAGGER.get()) : this.storedDagger;
        tag.put(STORED_TAG, stored.save(this.level().registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.ownerUuid = tag.hasUUID(OWNER_TAG) ? tag.getUUID(OWNER_TAG) : null;
        int stateId = tag.getInt(STATE_TAG);
        State[] states = State.values();
        this.state = stateId >= 0 && stateId < states.length ? states[stateId] : State.DEPLOYED;
        // 服务器保存/加载时不恢复飞行或召回，直接留在世界等待玩家再次召回
        if (this.state == State.FLYING || this.state == State.RECALLING) {
            this.state = State.DEPLOYED;
        }
        this.rainTicks = tag.getInt(RAIN_TICKS_TAG);
        this.flyingTicks = tag.getInt(FLYING_TICKS_TAG);
        this.retrieved = tag.getBoolean("Retrieved");
        if (tag.hasUUID(TARGET_TAG)) {
            this.attachedTargetUuid = tag.getUUID(TARGET_TAG);
            this.attachOffset = new Vec3(tag.getDouble(OFFSET_TAG + "X"),
                    tag.getDouble(OFFSET_TAG + "Y"), tag.getDouble(OFFSET_TAG + "Z"));
        } else {
            this.attachedTargetUuid = null;
            this.attachOffset = Vec3.ZERO;
        }
        this.attachmentDetached = tag.getBoolean("AttachDetached") || this.attachedTargetUuid == null;
        this.storedDagger = tag.contains(STORED_TAG)
                ? ItemStack.parseOptional(this.level().registryAccess(), tag.getCompound(STORED_TAG))
                : new ItemStack(ModItems.BLOOD_DAGGER.get());
        if (this.storedDagger.isEmpty()) {
            this.storedDagger = new ItemStack(ModItems.BLOOD_DAGGER.get());
        }
        this.setNoAi(true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
        this.setInvulnerable(true);
        this.setCustomName(DISPLAY_NAME);
        this.setCustomNameVisible(true);
        this.setDeltaMovement(Vec3.ZERO);
    }

    @Override
    public void restoreFrom(Entity entity) {
        super.restoreFrom(entity);
        if (entity instanceof PlayerCoreDaggerEntity other) {
            this.ownerUuid = other.ownerUuid;
            this.state = other.state;
            this.attachedTargetUuid = other.attachedTargetUuid;
            this.attachOffset = other.attachOffset;
            this.attachmentDetached = other.attachmentDetached;
            this.rainTicks = other.rainTicks;
            this.flyingTicks = other.flyingTicks;
            this.retrieved = other.retrieved;
            this.storedDagger = other.storedDagger.copy();
        }
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public void travel(Vec3 travelVector) {
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return true;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }
}
