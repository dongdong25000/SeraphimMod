package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.ai.DarkGoldFeathersSkillGoal;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.UUID;

// 第三阶段「三重圣相·炽天使」独立实体：苏醒演出（六翼分层展开/光环/三头抬起）结束后进入待机动画与基础敌对近战 AI
public class SeraphimPhase3Entity extends PathfinderMob implements GeoEntity, SeraphimFlyer, EagleEyeVisualSource {
    public enum Phase3Stage {
        PHASE3_IDLE, PHASE3_AWAKENING, PHASE3_DEATH;

        public static Phase3Stage byId(int id) {
            Phase3Stage[] values = values();
            return id >= 0 && id < values.length ? values[id] : PHASE3_IDLE;
        }
    }

    // 独立属性配置：高生命、重击、护甲与抗性，移速略高于前两阶段
    public static final double MAX_HEALTH = 300.0D;
    public static final double ATTACK_DAMAGE = 16.0D;
    public static final double ARMOR = 10.0D;
    public static final double ARMOR_TOUGHNESS = 10.0D;
    public static final double KNOCKBACK_RESISTANCE = 1.0D;
    public static final double MOVEMENT_SPEED = 0.27D;
    public static final double FOLLOW_RANGE = 40.0D;
    public static final double ATTACK_REACH = 4.5D;
    public static final double STROLL_SPEED_MODIFIER = 0.6D;
    private static final int TARGET_UNSEEN_MEMORY_TICKS = 100;

    private static final EntityDataAccessor<Integer> DATA_PHASE3_STAGE =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_AWAKENING_TICKS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DEATH_TICKS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EAGLE_EYE_SKILL_TICKS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_EAGLE_EYE_GAZE =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_EAGLE_EYE_RAYS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_FLIGHT_STATE =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ROAR_SKILL_STATE =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ROAR_STATE_TICKS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BULL_EYE_SKILL_STATE =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BULL_EYE_STATE_TICKS =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_BULL_EYE_BEAM_LENGTH =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(SeraphimPhase3Entity.class, EntityDataSerializers.BOOLEAN);
    private static final String TAG_PHASE3_STAGE = "Phase3Stage";
    private static final String TAG_AWAKENING_TICKS = "Phase3AwakeningTicks";
    private static final String TAG_DEATH_TICKS = "Phase3DeathTicks";
    private static final String TAG_DAGGER_RAIN_TICKS = "Phase3DaggerRainTicks";
    private static final String TAG_SOLAR_SPIRIT = "SolarSpirit";
    private static final ResourceLocation GLOWING_BONUS_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "phase3_glowing_damage_bonus");
    private static final ResourceLocation ENRAGE_SPEED_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "phase3_enrage_speed");
    private static final AttributeModifier ENRAGE_SPEED_MODIFIER = new AttributeModifier(
            ENRAGE_SPEED_MODIFIER_ID, SeraphimStats.PHASE3_ENRAGE_SPEED_BONUS,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private int awakeningTicks;
    private boolean awakeningAnimPending;
    private double awakeningAnchorX;
    private double awakeningAnchorY;
    private double awakeningAnchorZ;
    private float awakeningAnchorYRot;
    private int deathTicks;
    private boolean deathAnimPending;
    private double deathAnchorX;
    private double deathAnchorY;
    private double deathAnchorZ;
    private float deathAnchorYRot;
    private int daggerRainTicks;
    @Nullable
    private SolarSpiritEntity solarSpirit;
    @Nullable
    private UUID solarSpiritUuid;
    private int solarSpiritRetryTicks;
    private final EagleEyeSkillController eagleEyeSkill;
    private final SeraphimFlightController flightController;
    private final SeraphimPhase3RoarSkillController roarSkill;
    private final SeraphimPhase3BullEyeSkillController bullEyeSkill;
    private boolean darkGoldFeathersCasting;

    public SeraphimPhase3Entity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.eagleEyeSkill = new EagleEyeSkillController(this);
        this.flightController = new SeraphimFlightController(this, this);
        this.roarSkill = new SeraphimPhase3RoarSkillController(this);
        this.bullEyeSkill = new SeraphimPhase3BullEyeSkillController(this);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
                .add(Attributes.ARMOR, ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, ARMOR_TOUGHNESS)
                .add(Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_RESISTANCE)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE)
                .add(Attributes.STEP_HEIGHT, 2.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE3_STAGE, Phase3Stage.PHASE3_IDLE.ordinal());
        builder.define(DATA_AWAKENING_TICKS, 0);
        builder.define(DATA_DEATH_TICKS, 0);
        builder.define(DATA_EAGLE_EYE_SKILL_TICKS, 0);
        builder.define(DATA_EAGLE_EYE_GAZE, "");
        builder.define(DATA_EAGLE_EYE_RAYS, "");
        builder.define(DATA_FLIGHT_STATE, SeraphimFlightController.STATE_GROUND);
        builder.define(DATA_ROAR_SKILL_STATE, SeraphimPhase3RoarSkillController.RoarState.IDLE.ordinal());
        builder.define(DATA_ROAR_STATE_TICKS, 0);
        builder.define(DATA_BULL_EYE_SKILL_STATE, SeraphimPhase3BullEyeSkillController.BullEyeState.IDLE.ordinal());
        builder.define(DATA_BULL_EYE_STATE_TICKS, 0);
        builder.define(DATA_BULL_EYE_BEAM_LENGTH, 0.0F);
        builder.define(DATA_ENRAGED, false);
    }

    // ===== 智能飞行状态同步与接口实现 =====
    @Override
    public int getFlightState() {
        return this.entityData.get(DATA_FLIGHT_STATE);
    }

    @Override
    public void setFlightState(int state) {
        if (this.entityData.get(DATA_FLIGHT_STATE) != state) {
            this.entityData.set(DATA_FLIGHT_STATE, state);
        }
    }

    @Override
    public boolean isFlightAllowed() {
        return this.isAlive() && !this.isNoAi() && !this.isDeadOrDying()
                && !this.isPhase3Awakening() && !this.isPhase3DeathActive();
    }

    @Override
    public boolean isFlightCasting() {
        return this.darkGoldFeathersCasting || this.isRoarSkillActive()
                || (this.bullEyeSkill != null && this.bullEyeSkill.isMovementControlling());
    }

    @Override
    public boolean isMovementLockedBySkill() {
        return (this.roarSkill != null && this.roarSkill.isActive())
                || (this.bullEyeSkill != null && this.bullEyeSkill.isMovementControlling());
    }

    @Override
    public double getFlightSpeedMultiplier() {
        return this.isEnraged() ? 1.0D + SeraphimStats.PHASE3_ENRAGE_SPEED_BONUS : 1.0D;
    }

    // ===== 第三阶段低血量狂暴（<50% 生命）：移速 +40%、残影视觉 =====
    public boolean isPhase3Enraged() {
        return this.isAlive() && !this.isPhase3Awakening() && !this.isPhase3DeathActive()
                && this.getHealth() < this.getMaxHealth() * SeraphimStats.PHASE3_ENRAGE_HEALTH_RATIO;
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }

    private void tickPhase3EnrageState() {
        boolean enraged = this.isPhase3Enraged();
        if (this.entityData.get(DATA_ENRAGED) != enraged) {
            this.entityData.set(DATA_ENRAGED, enraged);
        }
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean has = speed.getModifier(ENRAGE_SPEED_MODIFIER_ID) != null;
            if (enraged && !has) {
                speed.addTransientModifier(ENRAGE_SPEED_MODIFIER);
            } else if (!enraged && has) {
                speed.removeModifier(ENRAGE_SPEED_MODIFIER_ID);
            }
        }
    }

    private void resetPhase3Enrage() {
        this.entityData.set(DATA_ENRAGED, false);
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(ENRAGE_SPEED_MODIFIER_ID);
        }
    }

    public int getBullEyeSkillState() {
        return this.entityData.get(DATA_BULL_EYE_SKILL_STATE);
    }

    public void setBullEyeSkillState(int state) {
        if (this.entityData.get(DATA_BULL_EYE_SKILL_STATE) != state) {
            this.entityData.set(DATA_BULL_EYE_SKILL_STATE, state);
        }
    }

    public int getBullEyeStateTicks() {
        return this.entityData.get(DATA_BULL_EYE_STATE_TICKS);
    }

    public void setBullEyeStateTicks(int ticks) {
        if (this.entityData.get(DATA_BULL_EYE_STATE_TICKS) != ticks) {
            this.entityData.set(DATA_BULL_EYE_STATE_TICKS, ticks);
        }
    }

    public float getBullEyeBeamLength() {
        return this.entityData.get(DATA_BULL_EYE_BEAM_LENGTH);
    }

    public void setBullEyeBeamLength(float length) {
        if (Math.abs(this.entityData.get(DATA_BULL_EYE_BEAM_LENGTH) - length) > 0.001F) {
            this.entityData.set(DATA_BULL_EYE_BEAM_LENGTH, length);
        }
    }

    public boolean isBullEyeSkillActive() {
        return this.bullEyeSkill != null && this.bullEyeSkill.isActive();
    }

    public boolean isBullEyeSkillControlling() {
        return this.bullEyeSkill != null && this.bullEyeSkill.isMovementControlling();
    }

    public SeraphimPhase3BullEyeSkillController.BullEyeState getBullEyeState() {
        return SeraphimPhase3BullEyeSkillController.BullEyeState.byId(this.getBullEyeSkillState());
    }

    public int getRoarSkillState() {
        return this.entityData.get(DATA_ROAR_SKILL_STATE);
    }

    public void setRoarSkillState(int state) {
        if (this.entityData.get(DATA_ROAR_SKILL_STATE) != state) {
            this.entityData.set(DATA_ROAR_SKILL_STATE, state);
        }
    }

    public int getRoarSkillStateTicks() {
        return this.entityData.get(DATA_ROAR_STATE_TICKS);
    }

    public void setRoarSkillStateTicks(int ticks) {
        if (this.entityData.get(DATA_ROAR_STATE_TICKS) != ticks) {
            this.entityData.set(DATA_ROAR_STATE_TICKS, ticks);
        }
    }

    public boolean isRoarSkillActive() {
        return this.roarSkill != null && this.roarSkill.isActive();
    }

    public SeraphimPhase3RoarSkillController.RoarState getRoarState() {
        return SeraphimPhase3RoarSkillController.RoarState.byId(this.getRoarSkillState());
    }

    public void setDarkGoldFeathersCasting(boolean casting) {
        this.darkGoldFeathersCasting = casting;
    }

    public boolean isDarkGoldFeathersCasting() {
        return this.darkGoldFeathersCasting;
    }

    @Override
    public boolean isValidFlightTarget(LivingEntity target) {
        return isValidTarget(target) && this.canAttack(target);
    }

    @Override
    public double getFlightAttackReach() {
        return ATTACK_REACH;
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new SeraphimGroundNavigation(this, level);
    }

    @Override
    public void travel(Vec3 travelVector) {
        // 狮首·神威战吼期间由技能控制器独占移动权：直接按已设定的高速三维速度移动，不叠加 AI/寻路/飞行指令
        if (this.roarSkill != null && this.roarSkill.isActive()) {
            Vec3 skillVelocity = this.roarSkill.getMoveVelocity();
            if (this.level() instanceof ServerLevel) {
                this.move(MoverType.SELF, skillVelocity);
            }
            this.setDeltaMovement(skillVelocity);
            this.fallDistance = 0.0F;
            return;
        }
        if (this.level().isClientSide && this.getRoarSkillState() != 0) {
            this.fallDistance = 0.0F;
            return;
        }
        // 牛眼·混沌虹蚀期间：睁眼/蓄力/射击由技能控制器独占水平移动，保留重力与飞行状态且照常执行碰撞
        if (this.bullEyeSkill != null && this.bullEyeSkill.isMovementControlling()) {
            if (this.level() instanceof ServerLevel) {
                Vec3 requested = this.bullEyeSkill.getMoveVelocity();
                double vertical;
                if (this.isNoGravity()) {
                    vertical = requested.y;
                } else {
                    vertical = Math.max(-1.5D, this.getDeltaMovement().y - 0.08D);
                }
                Vec3 motion = new Vec3(requested.x, vertical, requested.z);
                this.move(MoverType.SELF, motion);
                if (this.isNoGravity()) {
                    this.setDeltaMovement(requested.x, requested.y, requested.z);
                    this.fallDistance = 0.0F;
                } else {
                    this.setDeltaMovement(requested.x, this.onGround() ? 0.0D : motion.y * 0.98D, requested.z);
                    if (motion.y < 0.0D && !this.onGround()) {
                        this.fallDistance -= (float) motion.y;
                    }
                }
            }
            return;
        }
        if (this.level().isClientSide && this.getBullEyeSkillState() != 0) {
            this.fallDistance = 0.0F;
            return;
        }
        if (this.flightController != null && this.isFlightActive()) {
            if (this.level() instanceof ServerLevel) {
                this.flightController.travelFlying();
            } else {
                this.fallDistance = 0.0F;
            }
            return;
        }
        super.travel(travelVector);
    }

    public Phase3Stage getPhase3Stage() {
        return Phase3Stage.byId(this.entityData.get(DATA_PHASE3_STAGE));
    }

    private void forcePhase3Stage(Phase3Stage stage) {
        this.entityData.set(DATA_PHASE3_STAGE, stage.ordinal());
    }

    public boolean isPhase3Awakening() {
        return this.getPhase3Stage() == Phase3Stage.PHASE3_AWAKENING;
    }

    public int getAwakeningTicks() {
        return this.entityData.get(DATA_AWAKENING_TICKS);
    }

    private void setAwakeningTicks(int ticks) {
        this.entityData.set(DATA_AWAKENING_TICKS, ticks);
    }

    public boolean isPhase3DeathActive() {
        return this.getPhase3Stage() == Phase3Stage.PHASE3_DEATH;
    }

    public int getPhase3DeathTicks() {
        return this.entityData.get(DATA_DEATH_TICKS);
    }

    private void setDeathTicks(int ticks) {
        this.entityData.set(DATA_DEATH_TICKS, ticks);
    }

    public int getEagleEyeSkillTicks() {
        return this.entityData.get(DATA_EAGLE_EYE_SKILL_TICKS);
    }

    public void setEagleEyeSkillTicks(int ticks) {
        this.entityData.set(DATA_EAGLE_EYE_SKILL_TICKS, ticks);
    }

    public String getEagleEyeGaze() {
        return this.entityData.get(DATA_EAGLE_EYE_GAZE);
    }

    public void setEagleEyeGaze(String encoded) {
        this.entityData.set(DATA_EAGLE_EYE_GAZE, encoded == null ? "" : encoded);
    }

    public String getEagleEyeRays() {
        return this.entityData.get(DATA_EAGLE_EYE_RAYS);
    }

    public void setEagleEyeRays(String encoded) {
        this.entityData.set(DATA_EAGLE_EYE_RAYS, encoded == null ? "" : encoded);
    }

    // 由第二阶段崩解完成时调用：新形态在过渡间隔后完整出现，先锁定并播放苏醒演出
    public void beginAwakeningFromPhase2() {
        this.eagleEyeSkill.reset();
        this.roarSkill.reset();
        this.bullEyeSkill.reset();
        this.darkGoldFeathersCasting = false;
        this.flightController.reset();
        this.awakeningTicks = 0;
        this.setAwakeningTicks(0);
        this.forcePhase3Stage(Phase3Stage.PHASE3_AWAKENING);
        this.awakeningAnchorX = this.getX();
        this.awakeningAnchorY = this.getY();
        this.awakeningAnchorZ = this.getZ();
        this.awakeningAnchorYRot = this.getYRot();
        this.setNoAi(true);
        this.setInvulnerable(true);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.setHealth(this.getMaxHealth());
        this.resetPhase3Enrage();
    }

    // 必须在实体加入世界后调用，确保 GeckoLib 触发动画同步给追踪客户端
    public void playPhase3AwakeningAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.PHASE3_AWAKENING_TRIGGER);
    }

    public void playPhase3DeathAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.PHASE3_DEATH_TRIGGER);
    }

    public void playDarkGoldFeathersAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.PHASE3_DARK_FEATHERS_TRIGGER);
    }

    // 死亡不再走原版即时移除：锁定死亡锚点并播放完整 phase3_death，末帧消散完成后由 tickDeath 清理
    private void beginPhase3Death(ServerLevel level, DamageSource source) {
        if (this.isPhase3DeathActive()) {
            return;
        }
        // 最终形态被击败时按战利品表掉落混沌虹晶；阶段转换与演出流程不变
        if (this.shouldDropLoot() && level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            this.dropFromLootTable(source, true);
        }
        this.discardSolarSpirit();
        this.eagleEyeSkill.abort();
        this.roarSkill.abort();
        this.bullEyeSkill.abort(level);
        this.darkGoldFeathersCasting = false;
        this.flightController.reset();
        this.deathTicks = 0;
        this.setDeathTicks(0);
        this.forcePhase3Stage(Phase3Stage.PHASE3_DEATH);
        this.deathAnchorX = this.getX();
        this.deathAnchorY = this.getY();
        this.deathAnchorZ = this.getZ();
        this.deathAnchorYRot = this.getYRot();
        this.setNoAi(true);
        this.setInvulnerable(true);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.deathTime = 0;
        this.hurtTime = 0;
        this.setHealth(0.0F);
        this.resetPhase3Enrage();
        this.deathAnimPending = false;
        this.playPhase3DeathAnimation();
    }

    @Override
    public void die(DamageSource source) {
        if (this.isPhase3DeathActive() || this.isPhase3Awakening()) {
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel) {
            this.beginPhase3Death(serverLevel, source);
            return;
        }
        super.die(source);
    }

    @Override
    public void tickDeath() {
        if (!this.isPhase3DeathActive()) {
            super.tickDeath();
            return;
        }
        // 死亡演出期间冻结原版死亡计时与侧倒旋转，保持实体直到动画与消散全部完成
        this.deathTime = 0;
        this.hurtTime = 0;
        if (this.level() instanceof ServerLevel serverLevel) {
            this.tickPhase3Death(serverLevel);
        }
    }

    private void tickPhase3Death(ServerLevel level) {
        if (this.deathAnimPending) {
            this.deathAnimPending = false;
            this.playPhase3DeathAnimation();
        }
        this.setPos(this.deathAnchorX, this.deathAnchorY, this.deathAnchorZ);
        this.setYRot(this.deathAnchorYRot);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.deathTime = 0;
        this.hurtTime = 0;

        if (this.deathTicks == 0) {
            ModSounds.playAt(level, this, ModSounds.SERAPHIM_DEATH, 1.35F, 0.8F);
        } else if (this.deathTicks == 44) {
            ModSounds.playAt(level, this, ModSounds.WING_SPREAD, 1.15F, 0.7F);
        } else if (this.deathTicks == 64) {
            ModSounds.playAt(level, this, ModSounds.DIVINE_CHARGE, 0.85F, 0.6F);
        } else if (this.deathTicks == 78) {
            ModSounds.playAt(level, this, ModSounds.ARMOR_SHATTER, 1.2F, 0.72F);
        } else if (this.deathTicks == 122) {
            ModSounds.playAt(level, this, ModSounds.DIVINE_CHARGE, 0.95F, 0.52F);
        }
        ++this.deathTicks;
        this.setDeathTicks(Math.min(this.deathTicks, SeraphimStats.PHASE3_DEATH_TOTAL_TICKS));
        if (this.deathTicks >= SeraphimStats.PHASE3_DEATH_TOTAL_TICKS) {
            this.remove(net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new DarkGoldFeathersSkillGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0D, true));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, STROLL_SPEED_MODIFIER));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(0, new HurtByTargetGoal(this, SeraphimPhase3Entity.class, SeraphimEntity.class));
        NearestAttackableTargetGoal<Player> playerTarget =
                new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, SeraphimPhase3Entity::isValidTarget);
        playerTarget.setUnseenMemoryTicks(TARGET_UNSEEN_MEMORY_TICKS);
        this.targetSelector.addGoal(1, playerTarget);
    }

    public static boolean isValidTarget(LivingEntity target) {
        // 和平模式不获取任何攻击目标，确保三首技能、天羽、近战与被动匕首雨都不会攻击玩家
        if (target.level().getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (target instanceof SeraphimEntity || target instanceof SeraphimPhase3Entity) {
            return false;
        }
        if (target instanceof Player player) {
            return !player.isCreative() && !player.isSpectator();
        }
        return target.isAlive() && !target.isSpectator();
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (this.level().getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        if (target instanceof SeraphimEntity || target instanceof SeraphimPhase3Entity) {
            return false;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return super.canAttack(target);
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return this.distanceToSqr(target) <= ATTACK_REACH * ATTACK_REACH;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isPhase3Awakening() || this.isPhase3DeathActive()) {
            return false;
        }
        return super.hurt(source, amount);
    }

    // 圣相共鸣：第三阶段炽天使对拥有原版发光效果的实体造成近战伤害时额外 +4，只在本体伤害调用内临时加成一次
    @Override
    public boolean doHurtTarget(Entity target) {
        // 和平模式禁止任何主动伤害（含近战与吸血结算）
        if (this.level().getDifficulty() == Difficulty.PEACEFUL) {
            return false;
        }
        // 狮首·神威战吼与牛眼·混沌虹蚀起手/蓄力/射击期间由技能路径统一结算，屏蔽普通近战 AI 重复伤害
        if (this.isRoarSkillActive() || this.isBullEyeSkillControlling()) {
            return false;
        }
        float before = 0.0F;
        if (target instanceof LivingEntity living) {
            before = living.getHealth() + living.getAbsorptionAmount();
        }
        boolean hit = false;
        if (target instanceof LivingEntity living && living.hasEffect(MobEffects.GLOWING)) {
            AttributeInstance attackDamage = this.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attackDamage != null) {
                attackDamage.removeModifier(GLOWING_BONUS_MODIFIER_ID);
                attackDamage.addTransientModifier(new AttributeModifier(GLOWING_BONUS_MODIFIER_ID,
                        SeraphimStats.PHASE3_GLOWING_DAMAGE_BONUS, AttributeModifier.Operation.ADD_VALUE));
                try {
                    hit = super.doHurtTarget(target);
                } finally {
                    attackDamage.removeModifier(GLOWING_BONUS_MODIFIER_ID);
                }
            } else {
                hit = super.doHurtTarget(target);
            }
        } else {
            hit = super.doHurtTarget(target);
        }
        if (hit && target instanceof LivingEntity living && this.bullEyeSkill.isLifestealActive()) {
            float after = living.isDeadOrDying() ? 0.0F : living.getHealth() + living.getAbsorptionAmount();
            this.bullEyeSkill.healFromLifesteal(Math.max(0.0F, before - after));
        }
        return hit;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, SeraphimAnimations.CONTROLLER, 2, this::defaultAnimationState)
                .triggerableAnim(SeraphimAnimations.PHASE3_AWAKENING_TRIGGER, SeraphimAnimations.PHASE3_AWAKENING)
                .triggerableAnim(SeraphimAnimations.PHASE3_DEATH_TRIGGER, SeraphimAnimations.PHASE3_DEATH)
                .triggerableAnim(SeraphimAnimations.PHASE3_DARK_FEATHERS_TRIGGER, SeraphimAnimations.PHASE3_DARK_FEATHERS));
    }

    private PlayState defaultAnimationState(AnimationState<SeraphimPhase3Entity> state) {
        // 死亡动画为触发式并优先于状态机；死亡期间停止状态动画，禁止移动/待机动画覆盖
        if (this.isPhase3DeathActive()) {
            return PlayState.STOP;
        }
        // 苏醒动画为触发式动画，播放期间优先于待机；播放结束后自动回落到待机循环
        if (this.isPhase3Awakening()) {
            return state.setAndContinue(SeraphimAnimations.PHASE3_IDLE);
        }
        // 移动时只播放六翼扇动循环，静止时回到待机自然展开姿态
        if (state.isMoving()) {
            return state.setAndContinue(SeraphimAnimations.PHASE3_WINGS_MOVE);
        }
        return state.setAndContinue(SeraphimAnimations.PHASE3_IDLE);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.tickPhase3EnrageState();
        this.tickSolarSpirit(serverLevel);
        if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            // 和平模式：清理进行中的技能、目标与被动攻击，不推进任何攻击型技能计时
            this.abortSkillsForPeaceful(serverLevel);
            this.setTarget(null);
        } else {
            // 第三阶段存活期间被动持续触发匕首雨（使苏醒演出期间也生效），进入死亡演出后随生命归零停止
            if (this.isAlive() && !this.isPhase3DeathActive()) {
                this.tickPassiveDaggerRain(serverLevel);
            }
            this.eagleEyeSkill.tick(serverLevel);
            this.bullEyeSkill.tick(serverLevel);
            this.roarSkill.tick(serverLevel);
        }
        this.flightController.tick(serverLevel);
        if (!this.isPhase3Awakening()) {
            return;
        }
        if (this.awakeningAnimPending) {
            this.awakeningAnimPending = false;
            this.playPhase3AwakeningAnimation();
        }
        // 苏醒期间固定在登场锚点
        this.setPos(this.awakeningAnchorX, this.awakeningAnchorY, this.awakeningAnchorZ);
        this.setYRot(this.awakeningAnchorYRot);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.deathTime = 0;

        if (this.awakeningTicks == 0) {
            ModSounds.playAt(serverLevel, this, ModSounds.WING_SPREAD, 1.2F, 0.8F);
            ModSounds.playAt(serverLevel, this, ModSounds.DIVINE_CHARGE, 1.0F, 0.85F);
        }
        ++this.awakeningTicks;
        this.setAwakeningTicks(Math.min(this.awakeningTicks, SeraphimStats.PHASE3_AWAKENING_TICKS));
        this.spawnAwakeningParticles(serverLevel);
        if (this.awakeningTicks >= SeraphimStats.PHASE3_AWAKENING_TICKS) {
            this.awakeningTicks = 0;
            this.setAwakeningTicks(0);
            this.forcePhase3Stage(Phase3Stage.PHASE3_IDLE);
            this.setNoAi(false);
            this.setInvulnerable(false);
            this.setHealth(this.getMaxHealth());
            LivingEntity target = this.getTarget();
            if (target != null && !isValidTarget(target)) {
                this.setTarget(null);
            }
        }
    }

    // 和平模式统一收尾：中断当前技能并停止天羽施法，避免切换难度后残留技能状态或继续造成伤害
    private void abortSkillsForPeaceful(ServerLevel level) {
        if (this.eagleEyeSkill.isActive()) {
            this.eagleEyeSkill.abort();
        }
        if (this.roarSkill.isActive()) {
            this.roarSkill.abort();
        }
        if (this.bullEyeSkill.isActive()) {
            this.bullEyeSkill.abort(level);
        }
        if (this.darkGoldFeathersCasting) {
            this.setDarkGoldFeathersCasting(false);
        }
    }

    // 每个第三阶段炽天使只绑定一个太阳精灵；优先按已保存 UUID/附近查询复用，缺失时才补建
    private void tickSolarSpirit(ServerLevel level) {
        if (this.isPhase3DeathActive() || !this.isAlive()) {
            this.discardSolarSpirit();
            return;
        }
        if (this.solarSpirit != null && (this.solarSpirit.isRemoved() || !this.solarSpirit.isAlive()
                || !this.solarSpirit.isOwnedBy(this))) {
            this.solarSpirit = null;
        }
        if (this.solarSpirit != null) {
            this.solarSpiritUuid = this.solarSpirit.getUUID();
            return;
        }
        if (this.solarSpiritUuid != null
                && level.getEntity(this.solarSpiritUuid) instanceof SolarSpiritEntity saved
                && saved.isOwnedBy(this) && !saved.isRemoved()) {
            this.solarSpirit = saved;
            return;
        }
        AABB searchArea = this.getBoundingBox().inflate(SeraphimStats.SOLAR_SPIRIT_ADOPT_RADIUS);
        for (SolarSpiritEntity existing : level.getEntitiesOfClass(SolarSpiritEntity.class, searchArea,
                spirit -> spirit.isOwnedBy(this) && !spirit.isRemoved())) {
            this.solarSpirit = existing;
            this.solarSpiritUuid = existing.getUUID();
            return;
        }
        if (this.solarSpiritRetryTicks > 0) {
            --this.solarSpiritRetryTicks;
            return;
        }
        SolarSpiritEntity spirit = new SolarSpiritEntity(ModEntities.SOLAR_SPIRIT.get(), level);
        spirit.bindOwner(this);
        Vec3 spawnPos = SolarSpiritEntity.computeHoverAnchor(this);
        spirit.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        if (level.addFreshEntity(spirit)) {
            this.solarSpirit = spirit;
            this.solarSpiritUuid = spirit.getUUID();
        } else {
            spirit.discard();
            this.solarSpiritRetryTicks = 5;
        }
    }

    public boolean isCanonicalSolarSpirit(SolarSpiritEntity spirit) {
        if (this.solarSpirit == spirit) {
            return true;
        }
        return this.solarSpiritUuid == null || this.solarSpiritUuid.equals(spirit.getUUID());
    }

    private void discardSolarSpirit() {
        if (this.solarSpirit != null) {
            if (!this.solarSpirit.isRemoved()) {
                this.solarSpirit.discard();
            }
            this.solarSpirit = null;
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        this.resetPhase3Enrage();
        if (!this.level().isClientSide) {
            this.discardSolarSpirit();
            this.eagleEyeSkill.reset();
            this.roarSkill.reset();
            if (this.level() instanceof ServerLevel serverLevel) {
                this.bullEyeSkill.abort(serverLevel);
            } else {
                this.bullEyeSkill.reset();
            }
            this.darkGoldFeathersCasting = false;
            this.flightController.reset();
        }
        super.remove(reason);
    }

    // 被动匕首雨：无需 AI 或主动施法，以炽天使当前位置为中心水平 20×20、上方 20 格生成匕首投影垂直下落
    private void tickPassiveDaggerRain(ServerLevel level) {
        if (++this.daggerRainTicks < SeraphimStats.PHASE3_DAGGER_RAIN_INTERVAL_TICKS) {
            return;
        }
        this.daggerRainTicks = 0;
        int count = SeraphimStats.PHASE3_DAGGER_RAIN_MIN_COUNT
                + this.random.nextInt(SeraphimStats.PHASE3_DAGGER_RAIN_MAX_COUNT
                - SeraphimStats.PHASE3_DAGGER_RAIN_MIN_COUNT + 1);
        double halfExtent = SeraphimStats.PHASE3_DAGGER_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int i = 0; i < count; i++) {
            double offsetX = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            double offsetZ = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            Vec3 spawnPos = new Vec3(this.getX() + offsetX,
                    this.getY() + SeraphimStats.PHASE3_DAGGER_RAIN_HEIGHT_OFFSET,
                    this.getZ() + offsetZ);
            DaggerProjectionEntity projection = new DaggerProjectionEntity(level, this, spawnPos,
                    new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D));
            level.addFreshEntity(projection);
        }
    }

    private void spawnAwakeningParticles(ServerLevel level) {
        float progress = Math.min(1.0F, this.awakeningTicks / (float) SeraphimStats.PHASE3_AWAKENING_TICKS);
        double radius = 1.2D + 2.0D * progress;
        if (this.awakeningTicks % 2 == 0) {
            level.sendParticles(Phase3BreakdownWeaponEntity.GOLD_DUST,
                    this.getX(), this.getY() + 0.6D + 4.2D * progress, this.getZ(),
                    2, radius * 0.4D, 0.5D, radius * 0.4D, 0.01D);
            level.sendParticles(Phase3BreakdownWeaponEntity.DARK_DUST,
                    this.getX(), this.getY() + 0.4D + 3.2D * progress, this.getZ(),
                    1, radius * 0.5D, 0.4D, radius * 0.5D, 0.01D);
        }
        if (this.awakeningTicks % 5 == 0 && this.awakeningTicks <= 60) {
            double angle = this.awakeningTicks * 0.35D;
            double px = this.getX() + Math.cos(angle) * radius;
            double pz = this.getZ() + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.END_ROD, px, this.getY() + 1.5D + 3.0D * progress, pz,
                    1, 0.02D, 0.08D, 0.02D, 0.005D);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_PHASE3_STAGE, this.getPhase3Stage().ordinal());
        tag.putInt(TAG_AWAKENING_TICKS, this.awakeningTicks);
        tag.putInt(TAG_DEATH_TICKS, this.deathTicks);
        tag.putInt(TAG_DAGGER_RAIN_TICKS, this.daggerRainTicks);
        if (this.solarSpiritUuid != null) {
            tag.putUUID(TAG_SOLAR_SPIRIT, this.solarSpiritUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        Phase3Stage saved = Phase3Stage.byId(tag.getInt(TAG_PHASE3_STAGE));
        this.awakeningTicks = 0;
        this.setAwakeningTicks(0);
        this.deathTicks = 0;
        this.setDeathTicks(0);
        this.deathAnimPending = false;
        this.daggerRainTicks = tag.getInt(TAG_DAGGER_RAIN_TICKS);
        this.solarSpirit = null;
        this.solarSpiritUuid = tag.hasUUID(TAG_SOLAR_SPIRIT) ? tag.getUUID(TAG_SOLAR_SPIRIT) : null;
        this.solarSpiritRetryTicks = 0;
        this.eagleEyeSkill.reset();
        this.roarSkill.reset();
        this.bullEyeSkill.reset();
        this.darkGoldFeathersCasting = false;
        this.flightController.reset();
        this.resetPhase3Enrage();
        if (saved == Phase3Stage.PHASE3_DEATH) {
            // 读档/区块重载后从头完整重播死亡演出，避免动画未同步导致突然消失
            this.daggerRainTicks = 0;
            this.forcePhase3Stage(Phase3Stage.PHASE3_DEATH);
            this.deathAnchorX = this.getX();
            this.deathAnchorY = this.getY();
            this.deathAnchorZ = this.getZ();
            this.deathAnchorYRot = this.getYRot();
            this.deathAnimPending = true;
            this.awakeningAnimPending = false;
            this.setNoAi(true);
            this.setInvulnerable(true);
            this.setDeltaMovement(Vec3.ZERO);
            this.getNavigation().stop();
            this.deathTime = 0;
            this.hurtTime = 0;
            this.setHealth(0.0F);
        } else if (saved == Phase3Stage.PHASE3_AWAKENING) {
            // 区块卸载/读档后重新开始苏醒演出（阶段不重复生成，本实体本身已唯一存在），并补触发动画同步
            this.forcePhase3Stage(Phase3Stage.PHASE3_AWAKENING);
            this.awakeningAnchorX = this.getX();
            this.awakeningAnchorY = this.getY();
            this.awakeningAnchorZ = this.getZ();
            this.awakeningAnchorYRot = this.getYRot();
            this.awakeningAnimPending = true;
            this.setNoAi(true);
            this.setInvulnerable(true);
            if (this.getHealth() <= 0.0F) {
                this.setHealth(this.getMaxHealth());
            }
        } else {
            this.forcePhase3Stage(Phase3Stage.PHASE3_IDLE);
            this.awakeningAnimPending = false;
            this.setNoAi(false);
            this.setInvulnerable(false);
            if (this.getHealth() <= 0.0F) {
                this.setHealth(this.getMaxHealth());
            }
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
