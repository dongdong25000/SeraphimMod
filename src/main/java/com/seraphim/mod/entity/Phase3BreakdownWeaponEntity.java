package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

// 形态崩解演出中脱落的武器独立实体：复用二阶段原始模型/贴图，仅显示对应武器骨骼；匕首与权杖各自按服务端物理自然坠落、反弹、落地停留并沉入地面消失
public class Phase3BreakdownWeaponEntity extends Entity implements GeoEntity {
    public static final int KIND_DAGGER = 0;
    public static final int KIND_STAFF = 1;
    public static final int STATE_FALLING = 0;
    public static final int STATE_RESTING = 1;
    public static final int STATE_SINKING = 2;

    public static final DustParticleOptions GOLD_DUST =
            new DustParticleOptions(new Vector3f(0.85F, 0.65F, 0.22F), 1.15F);
    public static final DustParticleOptions DARK_DUST =
            new DustParticleOptions(new Vector3f(0.10F, 0.08F, 0.06F), 1.35F);

    private static final EntityDataAccessor<Integer> DATA_KIND =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SYNC_YAW =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SYNC_PITCH =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_SYNC_ROLL =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ALPHA =
            SynchedEntityData.defineId(Phase3BreakdownWeaponEntity.class, EntityDataSerializers.FLOAT);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private double spinYaw;
    private double spinPitch;
    private double spinRoll;
    private int bounces;
    private int fallTicks;
    private int restTicks;
    private int restDuration;
    private int sinkTicks;

    private boolean renderInterpInit;
    private float yawO;
    private float pitchO;
    private float rollO;
    private float yaw;
    private float pitch;
    private float roll;

    private float prevRenderYaw;
    private float renderYaw;
    private float prevRenderPitch;
    private float renderPitch;
    private float prevRenderRoll;
    private float renderRoll;

    public Phase3BreakdownWeaponEntity(EntityType<? extends Phase3BreakdownWeaponEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = false;
    }

    // 由第二阶段崩解时间线在指定时刻调用；加入失败返回 null，调用方保留未生成标记以便下一 tick 重试，不会重复生成
    public static Phase3BreakdownWeaponEntity spawn(ServerLevel level, int kind, Vec3 pos, float yaw,
                                                      double vx, double vy, double vz) {
        Phase3BreakdownWeaponEntity weapon =
                new Phase3BreakdownWeaponEntity(ModEntities.PHASE3_BREAKDOWN_WEAPON.get(), level);
        weapon.setKind(kind);
        weapon.setPos(pos.x, pos.y, pos.z);
        weapon.setDeltaMovement(new Vec3(vx, vy, vz));
        weapon.setYRot(yaw);
        weapon.setXRot(0.0F);
        weapon.yRotO = yaw;
        weapon.xRotO = 0.0F;
        weapon.restDuration = kind == KIND_DAGGER
                ? SeraphimStats.BREAKDOWN_DAGGER_REST_TICKS
                : SeraphimStats.BREAKDOWN_STAFF_REST_TICKS;
        weapon.initSpin(level);
        weapon.setSyncedRotations(yaw, 0.0F, 0.0F);
        weapon.setSyncedAlpha(1.0F);
        weapon.setSyncedState(STATE_FALLING);
        if (!level.addFreshEntity(weapon)) {
            weapon.discard();
            return null;
        }
        return weapon;
    }

    private void initSpin(ServerLevel level) {
        if (this.getKind() == KIND_DAGGER) {
            this.spinYaw = 8.0D + level.random.nextDouble() * 4.0D;
            this.spinPitch = -14.0D + level.random.nextDouble() * 4.0D;
            this.spinRoll = 6.0D + level.random.nextDouble() * 4.0D;
        } else {
            this.spinYaw = 1.2D + level.random.nextDouble() * 1.2D;
            this.spinPitch = -3.6D - level.random.nextDouble() * 1.4D;
            this.spinRoll = 1.8D + level.random.nextDouble() * 1.2D;
        }
    }

    public Vec3 getLocalCenterBlocks() {
        if (this.getKind() == KIND_STAFF) {
            return new Vec3(SeraphimStats.BREAKDOWN_STAFF_CENTER_X / 16.0D,
                    SeraphimStats.BREAKDOWN_STAFF_CENTER_Y / 16.0D,
                    SeraphimStats.BREAKDOWN_STAFF_CENTER_Z / 16.0D);
        }
        return new Vec3(SeraphimStats.BREAKDOWN_DAGGER_CENTER_X / 16.0D,
                SeraphimStats.BREAKDOWN_DAGGER_CENTER_Y / 16.0D,
                SeraphimStats.BREAKDOWN_DAGGER_CENTER_Z / 16.0D);
    }

    public int getKind() {
        return this.entityData.get(DATA_KIND);
    }

    private void setKind(int kind) {
        this.entityData.set(DATA_KIND, kind);
    }

    public int getWeaponState() {
        return this.entityData.get(DATA_STATE);
    }

    private void setSyncedState(int state) {
        this.entityData.set(DATA_STATE, state);
    }

    public float getSyncedAlpha() {
        return this.entityData.get(DATA_ALPHA);
    }

    private void setSyncedAlpha(float alpha) {
        this.entityData.set(DATA_ALPHA, Mth.clamp(alpha, 0.0F, 1.0F));
    }

    private void setSyncedRotations(float yaw, float pitch, float roll) {
        float wrappedYaw = Mth.wrapDegrees(yaw);
        float clampedPitch = Mth.wrapDegrees(pitch);
        float wrappedRoll = Mth.wrapDegrees(roll);
        this.entityData.set(DATA_SYNC_YAW, wrappedYaw);
        this.entityData.set(DATA_SYNC_PITCH, clampedPitch);
        this.entityData.set(DATA_SYNC_ROLL, wrappedRoll);
        this.yaw = wrappedYaw;
        this.pitch = clampedPitch;
        this.roll = wrappedRoll;
        this.setYRot(wrappedYaw);
        this.setXRot(clampedPitch);
    }

    private float getSyncedYaw() {
        return this.entityData.get(DATA_SYNC_YAW);
    }

    private float getSyncedPitch() {
        return this.entityData.get(DATA_SYNC_PITCH);
    }

    private float getSyncedRoll() {
        return this.entityData.get(DATA_SYNC_ROLL);
    }

    public float getRenderYaw(float partialTick) {
        return Mth.lerp(partialTick, this.prevRenderYaw, this.renderYaw);
    }

    public float getRenderPitch(float partialTick) {
        return Mth.lerp(partialTick, this.prevRenderPitch, this.renderPitch);
    }

    public float getRenderRoll(float partialTick) {
        return Mth.lerp(partialTick, this.prevRenderRoll, this.renderRoll);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_KIND, KIND_DAGGER);
        builder.define(DATA_STATE, STATE_FALLING);
        builder.define(DATA_SYNC_YAW, 0.0F);
        builder.define(DATA_SYNC_PITCH, 0.0F);
        builder.define(DATA_SYNC_ROLL, 0.0F);
        builder.define(DATA_ALPHA, 1.0F);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.setKind(tag.getInt("WeaponKind"));
        this.setSyncedState(tag.getInt("WeaponState"));
        this.spinYaw = tag.getDouble("SpinYaw");
        this.spinPitch = tag.getDouble("SpinPitch");
        this.spinRoll = tag.getDouble("SpinRoll");
        this.bounces = tag.getInt("Bounces");
        this.fallTicks = tag.getInt("FallTicks");
        this.restTicks = tag.getInt("RestTicks");
        this.sinkTicks = tag.getInt("SinkTicks");
        this.restDuration = tag.contains("RestDuration") ? tag.getInt("RestDuration")
                : (this.getKind() == KIND_DAGGER
                ? SeraphimStats.BREAKDOWN_DAGGER_REST_TICKS
                : SeraphimStats.BREAKDOWN_STAFF_REST_TICKS);
        this.setSyncedRotations(tag.getFloat("WeaponYaw"), tag.getFloat("WeaponPitch"), tag.getFloat("WeaponRoll"));
        this.setSyncedAlpha(tag.getFloat("WeaponAlpha"));
        this.renderInterpInit = false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("WeaponKind", this.getKind());
        tag.putInt("WeaponState", this.getWeaponState());
        tag.putDouble("SpinYaw", this.spinYaw);
        tag.putDouble("SpinPitch", this.spinPitch);
        tag.putDouble("SpinRoll", this.spinRoll);
        tag.putInt("Bounces", this.bounces);
        tag.putInt("FallTicks", this.fallTicks);
        tag.putInt("RestTicks", this.restTicks);
        tag.putInt("SinkTicks", this.sinkTicks);
        tag.putInt("RestDuration", this.restDuration);
        tag.putFloat("WeaponYaw", this.yaw);
        tag.putFloat("WeaponPitch", this.pitch);
        tag.putFloat("WeaponRoll", this.roll);
        tag.putFloat("WeaponAlpha", this.getSyncedAlpha());
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            this.tickClientInterpolation();
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        int state = this.getWeaponState();
        if (state == STATE_FALLING) {
            this.tickFalling(serverLevel);
        } else if (state == STATE_RESTING) {
            this.tickResting(serverLevel);
        } else if (state == STATE_SINKING) {
            this.tickSinking(serverLevel);
        }
    }

    private void tickClientInterpolation() {
        if (!this.renderInterpInit) {
            this.renderInterpInit = true;
            this.prevRenderYaw = this.renderYaw = this.getSyncedYaw();
            this.prevRenderPitch = this.renderPitch = this.getSyncedPitch();
            this.prevRenderRoll = this.renderRoll = this.getSyncedRoll();
            return;
        }
        this.prevRenderYaw = this.renderYaw;
        this.prevRenderPitch = this.renderPitch;
        this.prevRenderRoll = this.renderRoll;
        this.renderYaw = this.getSyncedYaw();
        this.renderPitch = this.getSyncedPitch();
        this.renderRoll = this.getSyncedRoll();
    }

    private void tickFalling(ServerLevel level) {
        ++this.fallTicks;
        Vec3 motion = this.getDeltaMovement();
        double nextVy = motion.y - SeraphimStats.BREAKDOWN_WEAPON_GRAVITY;
        Vec3 step = new Vec3(motion.x, nextVy, motion.z);
        this.move(MoverType.SELF, step);
        boolean stop = false;
        if (this.verticalCollision && nextVy < 0.0D) {
            if (this.bounces < 1 && Math.abs(nextVy) > 0.09D) {
                ++this.bounces;
                this.setDeltaMovement(motion.x * 0.5D,
                        Math.min(-nextVy * SeraphimStats.BREAKDOWN_WEAPON_BOUNCE, 0.16D),
                        motion.z * 0.5D);
                this.spinYaw *= 0.65D;
                this.spinPitch *= 0.55D;
                this.spinRoll *= 0.55D;
                this.spawnDust(level, 4, 0.2D);
            } else {
                stop = true;
            }
        } else if (this.horizontalCollision) {
            this.setDeltaMovement(motion.x * 0.4D, nextVy, motion.z * 0.4D);
            this.spinYaw *= 0.5D;
            this.spinPitch *= 0.6D;
            this.spinRoll *= 0.6D;
        } else {
            this.setDeltaMovement(motion.x, nextVy, motion.z);
        }

        float nextYaw = this.yaw + (float) this.spinYaw;
        float nextPitch = this.pitch + (float) this.spinPitch;
        float nextRoll = this.roll + (float) this.spinRoll;
        this.setSyncedRotations(nextYaw, nextPitch, nextRoll);
        if (this.random.nextFloat() < 0.55F) {
            this.spawnDust(level, 1, 0.12D);
        }

        if (stop) {
            this.beginResting();
            return;
        }
        if (this.fallTicks >= SeraphimStats.BREAKDOWN_WEAPON_MAX_FALL_TICKS
                || this.getY() < level.getMinBuildHeight() - 8) {
            this.discard();
        }
    }

    private void beginResting() {
        this.setDeltaMovement(Vec3.ZERO);
        this.setSyncedState(STATE_RESTING);
        this.restTicks = 0;
        this.spinYaw = 0.0D;
        this.spinPitch = 0.0D;
        this.spinRoll = 0.0D;
    }

    private void tickResting(ServerLevel level) {
        ++this.restTicks;
        // 落地后逐渐倒平：俯仰趋向 90°，翻滚归零，偏航保持
        float targetPitch = 90.0F;
        float targetRoll = 0.0F;
        float nextPitch = Mth.approach(this.pitch, targetPitch, 14.0F);
        float nextRoll = Mth.approach(this.roll, targetRoll, 16.0F);
        this.setSyncedRotations(this.yaw, nextPitch, nextRoll);
        if (this.restTicks >= this.restDuration) {
            this.setSyncedState(STATE_SINKING);
            this.sinkTicks = 0;
        }
    }

    private void tickSinking(ServerLevel level) {
        ++this.sinkTicks;
        this.setPos(this.getX(), this.getY() - SeraphimStats.BREAKDOWN_WEAPON_SINK_SPEED, this.getZ());
        float alpha = 1.0F - (float) this.sinkTicks / SeraphimStats.BREAKDOWN_WEAPON_SINK_TICKS;
        this.setSyncedAlpha(alpha);
        if (this.sinkTicks % 3 == 0) {
            this.spawnDust(level, 1, 0.1D);
        }
        if (this.sinkTicks >= SeraphimStats.BREAKDOWN_WEAPON_SINK_TICKS) {
            this.discard();
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    private void spawnDust(ServerLevel level, int count, double spread) {
        double x = this.getX();
        double y = this.getY() + 0.15D;
        double z = this.getZ();
        level.sendParticles(DARK_DUST, x, y, z, count, spread, spread, spread, 0.0D);
        if (this.random.nextFloat() < 0.7F) {
            level.sendParticles(GOLD_DUST, x, y + 0.1D, z, Math.max(1, count / 2), spread, spread, spread, 0.0D);
        }
    }
}
