package com.seraphim.mod.entity;

import com.seraphim.mod.entity.ai.SeraphimAttackGoal;
import com.seraphim.mod.entity.ai.SeraphimBloodSlashSkillGoal;
import com.seraphim.mod.entity.ai.SeraphimDivineShockwaveSkillGoal;
import com.seraphim.mod.entity.ai.SeraphimPlayerTargetGoal;
import com.seraphim.mod.entity.ai.SeraphimSkillScheduler;
import com.seraphim.mod.entity.ai.SeraphimSolarSkillGoal;
import com.seraphim.mod.entity.ai.SeraphimTriHeadSkillGoal;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.List;

public class SeraphimEntity extends PathfinderMob implements GeoEntity, SeraphimFlyer {
    public enum PhaseState {
        PHASE1_ACTIVE, PHASE1_TRANSITION, PHASE2_INTRO, PHASE2_ACTIVE;

        public boolean isPhaseLocked() {
            return this == PHASE1_TRANSITION || this == PHASE2_INTRO;
        }

        public static PhaseState byId(int id) {
            PhaseState[] values = values();
            return id >= 0 && id < values.length ? values[id] : PHASE1_ACTIVE;
        }
    }

    // 第二阶段→第三阶段形态崩解与重构状态机（主阶段按顺序推进，每阶段只触发一次；子过程可并行）
    public enum Phase3BreakdownStage {
        NONE, MATERIAL_TRANSITION, LIMBS_DISSOLVING, DAGGER_FALLING, STAFF_FALLING, BODY_DISSOLVING, PHASE3_SPAWNING;

        public static Phase3BreakdownStage byId(int id) {
            Phase3BreakdownStage[] values = values();
            return id >= 0 && id < values.length ? values[id] : NONE;
        }
    }

    private record DissolveFx(int start, int end, double x, double y, double z) {}

    private static final DustParticleOptions BREAKDOWN_GOLD =
            new DustParticleOptions(new Vector3f(0.85F, 0.65F, 0.22F), 1.25F);
    private static final DustParticleOptions BREAKDOWN_DARK =
            new DustParticleOptions(new Vector3f(0.08F, 0.06F, 0.05F), 1.45F);
    private static final List<DissolveFx> BREAKDOWN_LIMB_FX = List.of(
            new DissolveFx(SeraphimStats.BREAKDOWN_BOOT_LEFT_START, SeraphimStats.BREAKDOWN_BOOT_LEFT_END, 5.5D, 3.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BOOT_RIGHT_START, SeraphimStats.BREAKDOWN_BOOT_RIGHT_END, -5.5D, 3.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_SHIN_LEFT_START, SeraphimStats.BREAKDOWN_SHIN_LEFT_END, 5.5D, 16.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_SHIN_RIGHT_START, SeraphimStats.BREAKDOWN_SHIN_RIGHT_END, -5.5D, 16.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_THIGH_LEFT_START, SeraphimStats.BREAKDOWN_THIGH_LEFT_END, 5.5D, 33.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_THIGH_RIGHT_START, SeraphimStats.BREAKDOWN_THIGH_RIGHT_END, -5.5D, 33.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_HAND_RIGHT_START, SeraphimStats.BREAKDOWN_HAND_RIGHT_END, -15.0D, 36.0D, -1.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_FORE_RIGHT_START, SeraphimStats.BREAKDOWN_FORE_RIGHT_END, -15.5D, 47.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_UPPER_RIGHT_START, SeraphimStats.BREAKDOWN_UPPER_RIGHT_END, -15.0D, 64.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_HAND_LEFT_START, SeraphimStats.BREAKDOWN_HAND_LEFT_END, 15.0D, 36.0D, -1.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_FORE_LEFT_START, SeraphimStats.BREAKDOWN_FORE_LEFT_END, 15.5D, 47.5D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_UPPER_LEFT_START, SeraphimStats.BREAKDOWN_UPPER_LEFT_END, 15.0D, 64.5D, 0.0D)
    );
    private static final List<DissolveFx> BREAKDOWN_BODY_FX = List.of(
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END, 30.0D, 66.0D, 12.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END, -30.0D, 66.0D, 12.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END, 32.0D, 68.0D, 14.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END, -32.0D, 68.0D, 14.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END, 34.0D, 70.0D, 10.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END, -34.0D, 70.0D, 10.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_HALO_START, SeraphimStats.BREAKDOWN_BODY_HALO_END, 0.0D, 100.0D, 8.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_NECK_START, SeraphimStats.BREAKDOWN_BODY_NECK_END, 0.0D, 80.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_START, SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_END, 14.0D, 87.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_START, SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_END, -14.0D, 87.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_HEAD_CENTER_START, SeraphimStats.BREAKDOWN_BODY_HEAD_CENTER_END, 0.0D, 88.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_TORSO_START, SeraphimStats.BREAKDOWN_BODY_TORSO_END, 0.0D, 64.0D, 0.0D),
            new DissolveFx(SeraphimStats.BREAKDOWN_BODY_PELVIS_START, SeraphimStats.BREAKDOWN_BODY_PELVIS_END, 0.0D, 44.0D, 0.0D)
    );

    private static final int TARGET_UNSEEN_MEMORY_TICKS = 100;
    private static final byte HURT_EVENT_ID = 61;
    private static final byte DEATH_EVENT_ID = 62;
    private static final double WALK_SOUND_DISTANCE = 3.2D;
    private static final EntityDataAccessor<Integer> DATA_PHASE_STATE =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE_PROGRESS =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_BLOOD_SANCTUARY =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CASTING_SKILL =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_BREAKDOWN_STAGE =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BREAKDOWN_TICKS =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_FLIGHT_STATE =
            SynchedEntityData.defineId(SeraphimEntity.class, EntityDataSerializers.INT);
    private static final ResourceLocation ENRAGE_SPEED_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(ModEntities.ENTITY_TYPES.getNamespace(), "phase2_enrage_speed");
    private static final AttributeModifier ENRAGE_SPEED_MODIFIER = new AttributeModifier(
            ENRAGE_SPEED_MODIFIER_ID, SeraphimStats.PHASE2_ENRAGE_SPEED_BONUS,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final ResourceLocation CAST_SPEED_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(ModEntities.ENTITY_TYPES.getNamespace(), "casting_speed");
    private static final AttributeModifier CAST_SPEED_MODIFIER = new AttributeModifier(
            CAST_SPEED_MODIFIER_ID, -SeraphimStats.CAST_SPEED_REDUCTION,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier ENHANCED_CAST_SPEED_MODIFIER = new AttributeModifier(
            CAST_SPEED_MODIFIER_ID, -SeraphimStats.ENHANCED_CAST_SPEED_REDUCTION,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final String TAG_PHASE_STATE = "PhaseState";
    private static final String TAG_PHASE_TICKS = "PhaseTicks";
    private static final String TAG_HEALTH_BEFORE_HIT = "PhaseHealthBeforeHit";
    private static final String TAG_BREAKDOWN_ACTIVE = "Phase3BreakdownActive";
    private static final String TAG_BREAKDOWN_TICKS = "Phase3BreakdownTicks";
    private static final String TAG_BREAKDOWN_DAGGER = "Phase3BreakdownDaggerSpawned";
    private static final String TAG_BREAKDOWN_STAFF = "Phase3BreakdownStaffSpawned";

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final SeraphimSkillScheduler skillScheduler = new SeraphimSkillScheduler();
    private final ServerBossEvent bossEvent;
    private final SeraphimFlightController flightController;
    private double walkSoundDistance;

    private int phaseTicks;
    private boolean phase2SpawnAttempted;
    private float healthBeforeHit;
    private double anchorX;
    private double anchorY;
    private double anchorZ;
    private float anchorYRot;
    private float anchorXRot;
    private float anchorYHeadRot;
    private float anchorYBodyRot;

    // ===== 第二阶段「鲜血圣域·猩红刀雨」服务端临时状态 =====
    @Nullable
    private CoreDaggerEntity bloodSanctuaryDagger;
    private int bloodSlashReleaseCount;
    private int triHeadReleaseCount;
    // 当前存续的黑暗终审胸口激光（从三首成功释放起直到光束结束期间阻止其他技能）
    @Nullable
    private TriHeadBeamEntity activeDarkFinale;

    // ===== 第二阶段→第三阶段形态崩解服务端状态 =====
    private int breakdownTicks;
    private boolean breakdownDaggerSpawned;
    private boolean breakdownStaffSpawned;
    private boolean breakdownPhase3Attempted;

    public SeraphimEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.flightController = new SeraphimFlightController(this, this);
        this.setPersistenceRequired();
        this.bossEvent = new ServerBossEvent(this.getDisplayName(),
                entityType == ModEntities.SERAPHIM_PHASE2.get()
                        ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PURPLE,
                BossEvent.BossBarOverlay.PROGRESS);
        if (entityType == ModEntities.SERAPHIM_PHASE2.get()) {
            this.setPhaseState(PhaseState.PHASE2_ACTIVE);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.setName(this.getDisplayName());
        this.bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    public SeraphimSkillScheduler getSkillScheduler() {
        return this.skillScheduler;
    }

    public static AttributeSupplier.Builder createPhase1Attributes() {
        return createBaseAttributes()
                .add(Attributes.MAX_HEALTH, SeraphimStats.PHASE1_MAX_HEALTH)
                .add(Attributes.ARMOR, SeraphimStats.PHASE1_ARMOR);
    }

    public static AttributeSupplier.Builder createPhase2Attributes() {
        return createBaseAttributes()
                .add(Attributes.MAX_HEALTH, SeraphimStats.PHASE2_MAX_HEALTH)
                .add(Attributes.ARMOR, SeraphimStats.PHASE2_ARMOR)
                .add(Attributes.ARMOR_TOUGHNESS, SeraphimStats.PHASE2_ARMOR_TOUGHNESS);
    }

    private static AttributeSupplier.Builder createBaseAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.ATTACK_DAMAGE, SeraphimStats.ATTACK_DAMAGE)
                .add(Attributes.KNOCKBACK_RESISTANCE, SeraphimStats.KNOCKBACK_RESISTANCE)
                .add(Attributes.MOVEMENT_SPEED, SeraphimStats.MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE, SeraphimStats.FOLLOW_RANGE)
                .add(Attributes.STEP_HEIGHT, 2.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PHASE_STATE, PhaseState.PHASE1_ACTIVE.ordinal());
        builder.define(DATA_PHASE_PROGRESS, 0);
        builder.define(DATA_BLOOD_SANCTUARY, false);
        builder.define(DATA_ENRAGED, false);
        builder.define(DATA_CASTING_SKILL, false);
        builder.define(DATA_BREAKDOWN_STAGE, Phase3BreakdownStage.NONE.ordinal());
        builder.define(DATA_BREAKDOWN_TICKS, 0);
        builder.define(DATA_FLIGHT_STATE, SeraphimFlightController.STATE_GROUND);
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
                && !this.getPhaseState().isPhaseLocked()
                && !this.isPhase3BreakdownActive();
    }

    @Override
    public boolean isFlightCasting() {
        return this.isCastingSkill();
    }

    @Override
    public boolean isValidFlightTarget(LivingEntity target) {
        return isValidTarget(target) && this.canAttack(target);
    }

    @Override
    public double getFlightAttackReach() {
        return SeraphimStats.ATTACK_REACH;
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new SeraphimGroundNavigation(this, level);
    }

    @Override
    public void travel(Vec3 travelVector) {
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

    // ===== 第二阶段→第三阶段形态崩解状态与同步 =====
    public boolean isPhase3BreakdownActive() {
        return Phase3BreakdownStage.byId(this.entityData.get(DATA_BREAKDOWN_STAGE)) != Phase3BreakdownStage.NONE;
    }

    public Phase3BreakdownStage getPhase3BreakdownStage() {
        return Phase3BreakdownStage.byId(this.entityData.get(DATA_BREAKDOWN_STAGE));
    }

    public int getPhase3BreakdownTicks() {
        return this.entityData.get(DATA_BREAKDOWN_TICKS);
    }

    private void setPhase3BreakdownTicks(int ticks) {
        this.entityData.set(DATA_BREAKDOWN_TICKS, ticks);
    }

    // 主阶段只允许按顺序向后推进，保证每个阶段仅进入一次
    private void advancePhase3BreakdownStage(Phase3BreakdownStage stage) {
        if (stage.ordinal() > this.entityData.get(DATA_BREAKDOWN_STAGE)) {
            this.entityData.set(DATA_BREAKDOWN_STAGE, stage.ordinal());
        }
    }

    private void forcePhase3BreakdownStage(Phase3BreakdownStage stage) {
        this.entityData.set(DATA_BREAKDOWN_STAGE, stage.ordinal());
    }

    private static Phase3BreakdownStage breakdownStageForTicks(int ticks) {
        if (ticks < SeraphimStats.PHASE3_BREAKDOWN_LIMBS_START) {
            return Phase3BreakdownStage.MATERIAL_TRANSITION;
        }
        int limbLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_LIMBS_START;
        if (limbLocal < SeraphimStats.BREAKDOWN_HAND_RIGHT_START) {
            return Phase3BreakdownStage.LIMBS_DISSOLVING;
        }
        if (limbLocal < SeraphimStats.BREAKDOWN_HAND_LEFT_START) {
            return Phase3BreakdownStage.DAGGER_FALLING;
        }
        if (limbLocal < SeraphimStats.PHASE3_BREAKDOWN_LIMB_PHASE_TICKS) {
            return Phase3BreakdownStage.STAFF_FALLING;
        }
        if (ticks < SeraphimStats.PHASE3_BREAKDOWN_SPAWN_START) {
            return Phase3BreakdownStage.BODY_DISSOLVING;
        }
        return Phase3BreakdownStage.PHASE3_SPAWNING;
    }

    // ===== 第二阶段低血量狂暴（<50% 生命）：移速 +50%、施法可移动、残影视觉 =====
    public boolean isPhase2Enraged() {
        return this.isPhase2() && this.isAlive()
                && this.getHealth() < this.getMaxHealth() * SeraphimStats.PHASE2_ENRAGE_HEALTH_RATIO;
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }

    public boolean isCastingSkill() {
        return this.entityData.get(DATA_CASTING_SKILL);
    }

    public void setCastingSkill(boolean casting) {
        if (this.entityData.get(DATA_CASTING_SKILL) != casting) {
            this.entityData.set(DATA_CASTING_SKILL, casting);
        }
    }

    private void tickPhase2EnrageState() {
        boolean enraged = this.isPhase2Enraged();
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
            // 施法减速：普通施法 -50%，强化（鲜血圣域/三重圣相）施法 -75%
            boolean casting = this.isCastingSkill();
            if (casting) {
                AttributeModifier castModifier = this.isEnhancedBloodSanctuary()
                        ? ENHANCED_CAST_SPEED_MODIFIER : CAST_SPEED_MODIFIER;
                AttributeModifier current = speed.getModifier(CAST_SPEED_MODIFIER_ID);
                if (current == null || current.amount() != castModifier.amount()) {
                    speed.addOrUpdateTransientModifier(castModifier);
                }
            } else if (speed.getModifier(CAST_SPEED_MODIFIER_ID) != null) {
                speed.removeModifier(CAST_SPEED_MODIFIER_ID);
            }
        }
    }

    public PhaseState getPhaseState() {
        return PhaseState.byId(this.entityData.get(DATA_PHASE_STATE));
    }

    private void setPhaseState(PhaseState state) {
        this.entityData.set(DATA_PHASE_STATE, state.ordinal());
    }

    public int getPhaseProgress() {
        return this.entityData.get(DATA_PHASE_PROGRESS);
    }

    private void setPhaseProgress(int progress) {
        this.entityData.set(DATA_PHASE_PROGRESS, progress);
    }

    public boolean isPhase1() {
        return this.getType() == ModEntities.SERAPHIM_PHASE1.get();
    }

    public boolean isPhase2() {
        return this.getType() == ModEntities.SERAPHIM_PHASE2.get();
    }

    // ===== 第二阶段「鲜血圣域·猩红刀雨」状态与同步 =====
    public boolean isBloodSanctuaryActive() {
        return this.entityData.get(DATA_BLOOD_SANCTUARY);
    }

    private void setBloodSanctuaryActive(boolean active) {
        this.entityData.set(DATA_BLOOD_SANCTUARY, active);
    }

    public boolean isHoldingBloodDagger() {
        return this.isPhase2() && !this.isBloodSanctuaryActive();
    }

    public int incrementBloodSlashReleaseCount() {
        return ++this.bloodSlashReleaseCount;
    }

    // 仅在三首协同审判成功释放（蓄力完成并实际发射三束激光）时调用，用于每第二次追加黑暗终审
    public int incrementTriHeadReleaseCount() {
        return ++this.triHeadReleaseCount;
    }

    public void beginDarkFinale(TriHeadBeamEntity beam) {
        this.activeDarkFinale = beam;
    }

    public void endDarkFinale(TriHeadBeamEntity beam) {
        if (this.activeDarkFinale == beam) {
            this.activeDarkFinale = null;
        }
    }

    public boolean isDarkFinaleActive() {
        TriHeadBeamEntity beam = this.activeDarkFinale;
        return beam != null && !beam.isRemoved();
    }

    private void clearDarkFinaleOnOwnerGone() {
        TriHeadBeamEntity beam = this.activeDarkFinale;
        this.activeDarkFinale = null;
        if (beam != null && !beam.isRemoved()) {
            beam.discard();
        }
    }

    public boolean isBoundCoreDagger(CoreDaggerEntity dagger) {
        return this.bloodSanctuaryDagger == dagger && this.isBloodSanctuaryActive();
    }

    public void onCoreDaggerMaterialized(CoreDaggerEntity dagger) {
        if (!this.isPhase2() || !this.isAlive() || this.isRemoved()) {
            if (!dagger.isRemoved()) {
                dagger.discard();
            }
            return;
        }
        if (this.bloodSanctuaryDagger != null && this.bloodSanctuaryDagger != dagger
                && !this.bloodSanctuaryDagger.isRemoved()) {
            this.bloodSanctuaryDagger.discard();
        }
        this.bloodSanctuaryDagger = dagger;
        this.setBloodSanctuaryActive(true);
        this.skillScheduler.setDisabledSkill(SeraphimSkillScheduler.Skill.BLOOD_SLASH);
    }

    public void onCoreDaggerRemoved(CoreDaggerEntity dagger) {
        if (this.bloodSanctuaryDagger != dagger) {
            return;
        }
        this.bloodSanctuaryDagger = null;
        this.endBloodSanctuary();
    }

    private void endBloodSanctuary() {
        this.setBloodSanctuaryActive(false);
        this.bloodSlashReleaseCount = 0;
        this.skillScheduler.setDisabledSkill(null);
    }

    // 炽天使死亡/离场时清理绑定匕首，避免遗留无主实体
    private void cleanupBloodSanctuaryOnOwnerGone() {
        CoreDaggerEntity dagger = this.bloodSanctuaryDagger;
        this.bloodSanctuaryDagger = null;
        this.endBloodSanctuary();
        if (dagger != null && !dagger.isRemoved()) {
            dagger.discard();
        }
    }

    // 刀雨由核心匕首自身 tick 以自身当前位置为中心召唤；炽天使这里只校验绑定关系
    private void tickBloodSanctuary(ServerLevel serverLevel) {
        CoreDaggerEntity dagger = this.bloodSanctuaryDagger;
        if (!this.isPhase2() || dagger == null || dagger.isRemoved() || !dagger.isAlive()
                || dagger.level() != serverLevel) {
            this.bloodSanctuaryDagger = null;
            this.endBloodSanctuary();
        }
    }

    // 普通攻击追加刀雨：仅第二阶段、非强化状态且仍手持鲜血匕首时由普通攻击成功后调用
    public void summonNormalAttackBloodRain(ServerLevel level, LivingEntity target) {
        if (!this.isPhase2() || this.isBloodSanctuaryActive() || !this.isHoldingBloodDagger()) {
            return;
        }
        int count = SeraphimStats.NORMAL_ATTACK_RAIN_MIN_COUNT
                + this.random.nextInt(SeraphimStats.NORMAL_ATTACK_RAIN_MAX_COUNT
                - SeraphimStats.NORMAL_ATTACK_RAIN_MIN_COUNT + 1);
        double halfExtent = SeraphimStats.NORMAL_ATTACK_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int i = 0; i < count; i++) {
            double offsetX = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            double offsetZ = (this.random.nextDouble() * 2.0D - 1.0D) * halfExtent;
            Vec3 spawnPos = new Vec3(target.getX() + offsetX,
                    target.getY() + SeraphimStats.BLOOD_RAIN_HEIGHT_OFFSET,
                    target.getZ() + offsetZ);
            DaggerProjectionEntity projection = new DaggerProjectionEntity(level, this, spawnPos,
                    new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D));
            level.addFreshEntity(projection);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SeraphimSolarSkillGoal(this));
        this.goalSelector.addGoal(2, new SeraphimBloodSlashSkillGoal(this));
        this.goalSelector.addGoal(3, new SeraphimDivineShockwaveSkillGoal(this));
        this.goalSelector.addGoal(4, new SeraphimTriHeadSkillGoal(this));
        this.goalSelector.addGoal(5, new SeraphimAttackGoal(this, SeraphimStats.CHASE_SPEED_MODIFIER, true));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, SeraphimStats.STROLL_SPEED_MODIFIER));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(0, new HurtByTargetGoal(this, SeraphimEntity.class));
        this.targetSelector.addGoal(1, new SeraphimPlayerTargetGoal(this, TARGET_UNSEEN_MEMORY_TICKS));
    }

    // 有效目标：玩家需非创造/旁观；其他生物需存活且非旁观（供反击技能使用）
    public static boolean isValidTarget(LivingEntity target) {
        if (target instanceof SeraphimEntity) {
            return false;
        }
        if (target instanceof Player player) {
            return !player.isCreative() && !player.isSpectator();
        }
        return target.isAlive() && !target.isSpectator();
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof SeraphimEntity) {
            return false;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        return super.canAttack(target);
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        double reach = SeraphimStats.ATTACK_REACH;
        return this.distanceToSqr(target) <= reach * reach;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, SeraphimAnimations.CONTROLLER, 2, this::defaultAnimationState)
                .triggerableAnim(SeraphimAnimations.ATTACK_TRIGGER, SeraphimAnimations.ATTACK)
                .triggerableAnim(SeraphimAnimations.HURT_TRIGGER, SeraphimAnimations.HURT)
                .triggerableAnim(SeraphimAnimations.DEATH_TRIGGER, SeraphimAnimations.DEATH)
                .triggerableAnim(SeraphimAnimations.SOLAR_CHARGE_TRIGGER, SeraphimAnimations.SOLAR_CHARGE)
                .triggerableAnim(SeraphimAnimations.SOLAR_RELEASE_TRIGGER, SeraphimAnimations.SOLAR_RELEASE)
                .triggerableAnim(SeraphimAnimations.BLOOD_SLASH_CHARGE_TRIGGER, SeraphimAnimations.BLOOD_SLASH_CHARGE)
                .triggerableAnim(SeraphimAnimations.BLOOD_SLASH_RELEASE_TRIGGER, SeraphimAnimations.BLOOD_SLASH_RELEASE)
                .triggerableAnim(SeraphimAnimations.DIVINE_SHOCKWAVE_CHARGE_TRIGGER, SeraphimAnimations.DIVINE_SHOCKWAVE_CHARGE)
                .triggerableAnim(SeraphimAnimations.DIVINE_SHOCKWAVE_RELEASE_TRIGGER, SeraphimAnimations.DIVINE_SHOCKWAVE_RELEASE)
                .triggerableAnim(SeraphimAnimations.THREE_HEAD_CHARGE_TRIGGER, SeraphimAnimations.THREE_HEAD_CHARGE)
                .triggerableAnim(SeraphimAnimations.THREE_HEAD_RELEASE_TRIGGER, SeraphimAnimations.THREE_HEAD_RELEASE)
                .triggerableAnim(SeraphimAnimations.PHASE2_INTRO_TRIGGER, SeraphimAnimations.PHASE2_INTRO)
                .triggerableAnim(SeraphimAnimations.ENHANCED_SOLAR_CHARGE_TRIGGER, SeraphimAnimations.ENHANCED_SOLAR_CHARGE)
                .triggerableAnim(SeraphimAnimations.ENHANCED_SOLAR_RELEASE_TRIGGER, SeraphimAnimations.ENHANCED_SOLAR_RELEASE)
                .triggerableAnim(SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_CHARGE_TRIGGER, SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_CHARGE)
                .triggerableAnim(SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_RELEASE_TRIGGER, SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_RELEASE)
                .triggerableAnim(SeraphimAnimations.ENHANCED_THREE_HEAD_CHARGE_TRIGGER, SeraphimAnimations.ENHANCED_THREE_HEAD_CHARGE)
                .triggerableAnim(SeraphimAnimations.ENHANCED_THREE_HEAD_RELEASE_TRIGGER, SeraphimAnimations.ENHANCED_THREE_HEAD_RELEASE)
                .triggerableAnim(SeraphimAnimations.PHASE3_BREAKDOWN_TRIGGER, SeraphimAnimations.PHASE3_BREAKDOWN));
    }

    private PlayState defaultAnimationState(AnimationState<SeraphimEntity> state) {
        if (state.getAnimatable().isDeadOrDying()) {
            return PlayState.STOP;
        }
        if (state.getAnimatable().isPhase2() && state.getAnimatable().isBloodSanctuaryActive()) {
            return state.isMoving()
                    ? state.setAndContinue(SeraphimAnimations.ENHANCED_WALK)
                    : state.setAndContinue(SeraphimAnimations.ENHANCED_IDLE);
        }
        return state.isMoving()
                ? state.setAndContinue(SeraphimAnimations.WALK)
                : state.setAndContinue(SeraphimAnimations.IDLE);
    }

    private boolean isEnhancedBloodSanctuary() {
        return this.isPhase2() && this.isBloodSanctuaryActive();
    }

    // 仅由服务端攻击逻辑调用，GeckoLib 会自动同步给追踪该实体的客户端
    public void playAttackAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ATTACK_TRIGGER);
    }

    // 仅由服务端技能逻辑调用，GeckoLib 会自动同步给追踪该实体的客户端
    public void playSolarChargeAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_SOLAR_CHARGE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.SOLAR_CHARGE_TRIGGER);
    }

    public void playSolarReleaseAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_SOLAR_RELEASE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.SOLAR_RELEASE_TRIGGER);
    }

    public void playBloodSlashChargeAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.BLOOD_SLASH_CHARGE_TRIGGER);
    }

    public void playBloodSlashReleaseAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.BLOOD_SLASH_RELEASE_TRIGGER);
    }

    public void playDivineShockwaveChargeAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_CHARGE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.DIVINE_SHOCKWAVE_CHARGE_TRIGGER);
    }

    public void playDivineShockwaveReleaseAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_DIVINE_SHOCKWAVE_RELEASE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.DIVINE_SHOCKWAVE_RELEASE_TRIGGER);
    }

    public void playThreeHeadChargeAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_THREE_HEAD_CHARGE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.THREE_HEAD_CHARGE_TRIGGER);
    }

    public void playThreeHeadReleaseAnimation() {
        if (this.isEnhancedBloodSanctuary()) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.ENHANCED_THREE_HEAD_RELEASE_TRIGGER);
            return;
        }
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.THREE_HEAD_RELEASE_TRIGGER);
    }

    // 第一阶段阶段结束动画（复用 death 定格）与第二阶段登场动画（倒放 death）
    public void playPhaseEndAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.DEATH_TRIGGER);
    }

    public void playPhase2IntroAnimation() {
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.PHASE2_INTRO_TRIGGER);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        this.tickPhase2EnrageState();
        if (!this.isAlive()) {
            this.setCastingSkill(false);
            this.flightController.reset();
            return;
        }
        this.flightController.tick(serverLevel);
        if (this.getPhaseState() == PhaseState.PHASE2_INTRO) {
            this.tickPhase2Intro(serverLevel);
            return;
        }
        if (this.isBloodSanctuaryActive() || this.bloodSanctuaryDagger != null) {
            this.tickBloodSanctuary(serverLevel);
        }
        double moved = Math.sqrt(this.getDeltaMovement().horizontalDistanceSqr());
        if (moved > 0.02D && this.onGround()) {
            this.walkSoundDistance += moved;
            if (this.walkSoundDistance >= WALK_SOUND_DISTANCE) {
                this.walkSoundDistance = 0.0D;
                ModSounds.playAt(serverLevel, this, ModSounds.SERAPHIM_WALK, 0.75F, 0.9F + this.random.nextFloat() * 0.2F);
            }
        } else {
            this.walkSoundDistance = 0.0D;
        }
    }

    private void tickPhase2Intro(ServerLevel serverLevel) {
        this.setPos(this.anchorX, this.anchorY, this.anchorZ);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        ++this.phaseTicks;
        this.setPhaseProgress(Math.min(this.phaseTicks, SeraphimStats.PHASE2_INTRO_ANIM_TICKS));
        if (this.phaseTicks >= SeraphimStats.PHASE2_INTRO_ANIM_TICKS + SeraphimStats.PHASE_ANIM_MARGIN_TICKS) {
            this.setPhaseState(PhaseState.PHASE2_ACTIVE);
            this.setPhaseProgress(0);
            this.phaseTicks = 0;
            this.setInvulnerable(false);
            this.setNoAi(false);
            LivingEntity target = this.getTarget();
            if (target != null && !isValidTarget(target)) {
                this.setTarget(null);
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isPhase3BreakdownActive()) {
            return false;
        }
        if (this.level() instanceof ServerLevel) {
            PhaseState state = this.getPhaseState();
            if (state.isPhaseLocked()) {
                return false;
            }
            if (state == PhaseState.PHASE1_ACTIVE && this.isPhase1() && !this.isDeadOrDying()) {
                this.healthBeforeHit = this.getHealth();
            }
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && this.level() instanceof ServerLevel serverLevel && this.isAlive()) {
            this.level().broadcastEntityEvent(this, HURT_EVENT_ID);
            ModSounds.playAt(serverLevel, this, ModSounds.SERAPHIM_HURT, 1.0F, 0.95F + this.random.nextFloat() * 0.1F);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        if (this.isPhase3BreakdownActive()) {
            return;
        }
        this.setCastingSkill(false);
        this.flightController.reset();
        if (this.level() instanceof ServerLevel) {
            this.cleanupBloodSanctuaryOnOwnerGone();
            this.clearDarkFinaleOnOwnerGone();
        }
        if (this.level() instanceof ServerLevel serverLevel && this.isPhase1()
                && this.getPhaseState() == PhaseState.PHASE1_ACTIVE) {
            this.beginPhaseTransition(serverLevel);
            return;
        }
        if (this.level() instanceof ServerLevel serverLevel && this.isPhase2()) {
            this.beginPhase3Breakdown(serverLevel);
            return;
        }
        super.die(source);
        if (this.level() instanceof ServerLevel serverLevel) {
            this.level().broadcastEntityEvent(this, DEATH_EVENT_ID);
            ModSounds.playAt(serverLevel, this, ModSounds.SERAPHIM_DEATH, 1.2F, 1.0F);
        }
    }

    // 第一阶段血量归零：不进入原版死亡清理，原地锁定并播放阶段结束动画
    private void beginPhaseTransition(ServerLevel serverLevel) {
        this.flightController.reset();
        this.anchorX = this.getX();
        this.anchorY = this.getY();
        this.anchorZ = this.getZ();
        this.anchorYRot = this.getYRot();
        this.anchorXRot = this.getXRot();
        this.anchorYHeadRot = this.getYHeadRot();
        this.anchorYBodyRot = this.yBodyRot;
        this.phaseTicks = 0;
        this.phase2SpawnAttempted = false;
        this.deathTime = 0;
        this.hurtTime = 0;
        this.setPhaseProgress(0);
        this.bossEvent.setProgress(0.0F);
        this.setPhaseState(PhaseState.PHASE1_TRANSITION);
        this.setNoAi(true);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.playPhaseEndAnimation();
        ModSounds.playAt(serverLevel, this, ModSounds.ARMOR_SHATTER, 1.0F, 1.0F);
    }

    private void spawnPhase2OrRollback(ServerLevel serverLevel) {
        SeraphimEntity phase2 = null;
        boolean added = false;
        try {
            phase2 = ModEntities.SERAPHIM_PHASE2.get().create(serverLevel);
            if (phase2 != null) {
                phase2.anchorX = this.anchorX;
                phase2.anchorY = this.anchorY;
                phase2.anchorZ = this.anchorZ;
                phase2.anchorYRot = this.anchorYRot;
                phase2.anchorXRot = this.anchorXRot;
                phase2.anchorYHeadRot = this.anchorYHeadRot;
                phase2.anchorYBodyRot = this.anchorYBodyRot;
                phase2.setPhaseState(PhaseState.PHASE2_INTRO);
                phase2.setPhaseProgress(0);
                phase2.setPos(this.anchorX, this.anchorY, this.anchorZ);
                phase2.setYRot(this.anchorYRot);
                phase2.setXRot(this.anchorXRot);
                phase2.setYHeadRot(this.anchorYHeadRot);
                phase2.yBodyRot = this.anchorYBodyRot;
                phase2.yRotO = this.anchorYRot;
                phase2.xRotO = this.anchorXRot;
                phase2.yBodyRotO = this.anchorYBodyRot;
                phase2.yHeadRotO = this.anchorYHeadRot;
                LivingEntity target = this.getTarget();
                if (target != null && isValidTarget(target)) {
                    phase2.setTarget(target);
                }
                LivingEntity lastHurtBy = this.getLastHurtByMob();
                if (lastHurtBy != null && lastHurtBy != phase2) {
                    phase2.setLastHurtByMob(lastHurtBy);
                }
                if (this.hasCustomName()) {
                    phase2.setCustomName(this.getCustomName());
                    phase2.setCustomNameVisible(this.isCustomNameVisible());
                }
                phase2.setHealth(phase2.getMaxHealth());
                phase2.setNoAi(true);
                phase2.setInvulnerable(true);
                phase2.setPersistenceRequired();
                added = serverLevel.addFreshEntity(phase2);
            }
        } catch (RuntimeException e) {
            added = false;
        }
        if (added) {
            phase2.playPhase2IntroAnimation();
            this.bossEvent.removeAllPlayers();
            this.discard();
        } else {
            if (phase2 != null && !phase2.isRemoved()) {
                phase2.discard();
            }
            this.rollbackPhaseTransition();
        }
    }

    private void rollbackPhaseTransition() {
        this.flightController.reset();
        this.setPhaseState(PhaseState.PHASE1_ACTIVE);
        this.setPhaseProgress(0);
        this.phaseTicks = 0;
        this.deathTime = 0;
        this.phase2SpawnAttempted = false;
        this.stopTriggeredAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.DEATH_TRIGGER);
        this.setNoAi(false);
        this.setInvulnerable(false);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        float restore = this.healthBeforeHit > 0.0F ? this.healthBeforeHit : 1.0F;
        this.setHealth(Math.min(restore, this.getMaxHealth()));
    }

    // ===== 第二阶段→第三阶段形态崩解与重构：服务端时间线 =====
    private void captureBreakdownAnchor() {
        this.anchorX = this.getX();
        this.anchorY = this.getY();
        this.anchorZ = this.getZ();
        this.anchorYRot = this.getYRot();
        this.anchorXRot = this.getXRot();
        this.anchorYHeadRot = this.getYHeadRot();
        this.anchorYBodyRot = this.yBodyRot;
    }

    // 第二阶段血量归零：不走原版死亡清理与尸体倒计时，原地锁定并进入完整崩解演出
    private void beginPhase3Breakdown(ServerLevel serverLevel) {
        this.flightController.reset();
        this.captureBreakdownAnchor();
        this.breakdownTicks = 0;
        this.breakdownDaggerSpawned = false;
        this.breakdownStaffSpawned = false;
        this.breakdownPhase3Attempted = false;
        this.deathTime = 0;
        this.hurtTime = 0;
        this.setPhase3BreakdownTicks(0);
        this.forcePhase3BreakdownStage(Phase3BreakdownStage.MATERIAL_TRANSITION);
        this.setPhaseState(PhaseState.PHASE2_ACTIVE);
        this.setPhaseProgress(0);
        this.bossEvent.setProgress(0.0F);
        this.setNoAi(true);
        this.setInvulnerable(true);
        this.setCastingSkill(false);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.PHASE3_BREAKDOWN_TRIGGER);
        ModSounds.playAt(serverLevel, this, ModSounds.ARMOR_SHATTER, 1.2F, 0.85F);
    }

    private void tickPhase3Breakdown(ServerLevel serverLevel) {
        // 锁定在崩解起点，防止任何位移/旋转导致武器与粒子错位
        this.setPos(this.anchorX, this.anchorY, this.anchorZ);
        this.setDeltaMovement(Vec3.ZERO);
        this.getNavigation().stop();
        this.deathTime = 0;
        this.hurtTime = 0;

        int ticks = Math.min(this.breakdownTicks + 1, SeraphimStats.PHASE3_BREAKDOWN_TOTAL_TICKS);
        this.breakdownTicks = ticks;
        this.setPhase3BreakdownTicks(ticks);
        this.advancePhase3BreakdownStage(breakdownStageForTicks(ticks));

        if (ticks <= SeraphimStats.PHASE3_BREAKDOWN_MATERIAL_TICKS) {
            this.spawnBreakdownMaterialParticles(serverLevel);
        }
        int limbLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_LIMBS_START;
        if (limbLocal >= 0) {
            if (limbLocal >= SeraphimStats.BREAKDOWN_HAND_RIGHT_START && !this.breakdownDaggerSpawned) {
                this.breakdownDaggerSpawned = this.spawnBreakdownWeapon(serverLevel,
                        Phase3BreakdownWeaponEntity.KIND_DAGGER);
            }
            if (limbLocal >= SeraphimStats.BREAKDOWN_HAND_LEFT_START && !this.breakdownStaffSpawned) {
                this.breakdownStaffSpawned = this.spawnBreakdownWeapon(serverLevel,
                        Phase3BreakdownWeaponEntity.KIND_STAFF);
            }
            if (limbLocal < SeraphimStats.PHASE3_BREAKDOWN_LIMB_PHASE_TICKS) {
                this.spawnBreakdownFxParticles(serverLevel, BREAKDOWN_LIMB_FX, limbLocal, 1.0D);
            } else if (ticks < SeraphimStats.PHASE3_BREAKDOWN_SPAWN_START) {
                int bodyLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_BODY_START;
                if (ticks == SeraphimStats.PHASE3_BREAKDOWN_BODY_START) {
                    ModSounds.playAt(serverLevel, this, ModSounds.WING_SPREAD, 1.0F, 0.75F);
                    ModSounds.playAt(serverLevel, this, ModSounds.DIVINE_CHARGE, 0.9F, 0.85F);
                }
                this.spawnBreakdownFxParticles(serverLevel, BREAKDOWN_BODY_FX, bodyLocal, 1.25D);
                if (bodyLocal >= SeraphimStats.BREAKDOWN_BODY_ALPHA_FADE_START && this.tickCount % 2 == 0) {
                    Vec3 core = this.localModelToWorld(0.0D, 64.0D, -3.0D);
                    serverLevel.sendParticles(BREAKDOWN_GOLD, core.x, core.y, core.z, 1, 0.4D, 0.6D, 0.4D, 0.01D);
                }
            }
        }

        if (ticks >= SeraphimStats.PHASE3_BREAKDOWN_TOTAL_TICKS && !this.breakdownPhase3Attempted) {
            this.breakdownPhase3Attempted = true;
            if (this.spawnPhase3FromBreakdown(serverLevel)) {
                return;
            }
            // 生成失败：保持二阶段完全隐藏并停留在过渡间隔末尾，下一 tick 重试，绝不提前删除二阶段
            this.breakdownPhase3Attempted = false;
            this.breakdownTicks = SeraphimStats.PHASE3_BREAKDOWN_SPAWN_START;
            this.setPhase3BreakdownTicks(this.breakdownTicks);
            this.forcePhase3BreakdownStage(Phase3BreakdownStage.PHASE3_SPAWNING);
        }
    }

    private void spawnBreakdownMaterialParticles(ServerLevel serverLevel) {
        if (this.tickCount % 2 != 0) {
            return;
        }
        Vec3 core = this.localModelToWorld(0.0D, 64.0D, -3.0D);
        float t = this.breakdownTicks / (float) SeraphimStats.PHASE3_BREAKDOWN_MATERIAL_TICKS;
        double spread = 0.45D + 0.55D * t;
        serverLevel.sendParticles(BREAKDOWN_GOLD, core.x, core.y, core.z, 1, 0.35D, 0.65D, 0.35D, 0.015D);
        serverLevel.sendParticles(BREAKDOWN_DARK, core.x, core.y, core.z, 2, spread, spread + 0.3D, spread, 0.02D);
    }

    private void spawnBreakdownFxParticles(ServerLevel serverLevel, List<DissolveFx> effects,
                                           int localTicks, double spread) {
        for (int i = 0; i < effects.size(); i++) {
            DissolveFx fx = effects.get(i);
            if (localTicks < fx.start() || localTicks > fx.end()) {
                continue;
            }
            if ((this.tickCount + i) % 3 != 0) {
                continue;
            }
            Vec3 pos = this.localModelToWorld(fx.x(), fx.y(), fx.z());
            serverLevel.sendParticles(BREAKDOWN_DARK, pos.x, pos.y, pos.z, 2, 0.18D * spread, 0.22D * spread,
                    0.18D * spread, 0.01D);
            if ((this.tickCount + i) % 2 == 0) {
                serverLevel.sendParticles(BREAKDOWN_GOLD, pos.x, pos.y, pos.z, 1, 0.14D * spread, 0.18D * spread,
                        0.14D * spread, 0.012D);
            }
        }
    }

    // 使用与 GeoEntityRenderer.applyRotations 一致的 yaw 旋转（模型局部 +X 对应渲染后世界 -X）
    private Vec3 localModelToWorld(double px, double py, double pz) {
        double lx = px / 16.0D;
        double ly = py / 16.0D;
        double lz = pz / 16.0D;
        double radians = Math.toRadians(this.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double wx = -lx * cos + lz * sin;
        double wz = -lx * sin - lz * cos;
        return new Vec3(this.getX() + wx, this.getY() + ly, this.getZ() + wz);
    }

    private boolean spawnBreakdownWeapon(ServerLevel serverLevel, int kind) {
        double centerX;
        double centerY;
        double centerZ;
        double outwardSpeed;
        double verticalSpeed;
        if (kind == Phase3BreakdownWeaponEntity.KIND_DAGGER) {
            centerX = SeraphimStats.BREAKDOWN_DAGGER_CENTER_X;
            centerY = SeraphimStats.BREAKDOWN_DAGGER_CENTER_Y;
            centerZ = SeraphimStats.BREAKDOWN_DAGGER_CENTER_Z;
            outwardSpeed = 0.055D;
            verticalSpeed = -0.01D;
        } else {
            centerX = SeraphimStats.BREAKDOWN_STAFF_CENTER_X;
            centerY = SeraphimStats.BREAKDOWN_STAFF_CENTER_Y;
            centerZ = SeraphimStats.BREAKDOWN_STAFF_CENTER_Z;
            outwardSpeed = 0.032D;
            verticalSpeed = 0.012D;
        }
        Vec3 pos = this.localModelToWorld(centerX, centerY, centerZ);
        double radians = Math.toRadians(this.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        // 匕首位于右手（模型 -X），权杖位于左手（模型 +X），分别向外侧轻微分离后自由下落
        double side = kind == Phase3BreakdownWeaponEntity.KIND_DAGGER ? 1.0D : -1.0D;
        double vx = cos * outwardSpeed * side;
        double vz = sin * outwardSpeed * side;
        Phase3BreakdownWeaponEntity weapon = Phase3BreakdownWeaponEntity.spawn(serverLevel, kind, pos,
                this.getYRot(), vx, verticalSpeed, vz);
        return weapon != null;
    }

    private boolean spawnPhase3FromBreakdown(ServerLevel serverLevel) {
        SeraphimPhase3Entity phase3 = null;
        boolean added = false;
        try {
            phase3 = ModEntities.SERAPHIM_PHASE3.get().create(serverLevel);
            if (phase3 != null) {
                phase3.setPos(this.anchorX, this.anchorY, this.anchorZ);
                phase3.setYRot(this.anchorYRot);
                phase3.setXRot(this.anchorXRot);
                phase3.setYHeadRot(this.anchorYHeadRot);
                phase3.yBodyRot = this.anchorYBodyRot;
                phase3.yRotO = this.anchorYRot;
                phase3.xRotO = this.anchorXRot;
                phase3.yBodyRotO = this.anchorYBodyRot;
                phase3.yHeadRotO = this.anchorYHeadRot;
                LivingEntity target = this.getTarget();
                if (target != null && isValidTarget(target)) {
                    phase3.setTarget(target);
                }
                LivingEntity lastHurtBy = this.getLastHurtByMob();
                if (lastHurtBy != null && lastHurtBy != phase3) {
                    phase3.setLastHurtByMob(lastHurtBy);
                }
                if (this.hasCustomName()) {
                    phase3.setCustomName(this.getCustomName());
                    phase3.setCustomNameVisible(this.isCustomNameVisible());
                }
                phase3.setHealth(phase3.getMaxHealth());
                phase3.beginAwakeningFromPhase2();
                added = serverLevel.addFreshEntity(phase3);
            }
        } catch (RuntimeException e) {
            added = false;
        }
        if (added) {
            phase3.playPhase3AwakeningAnimation();
            this.bossEvent.removeAllPlayers();
            this.discard();
            return true;
        }
        if (phase3 != null && !phase3.isRemoved()) {
            phase3.discard();
        }
        return false;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == HURT_EVENT_ID) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.HURT_TRIGGER);
        } else if (id == DEATH_EVENT_ID) {
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.DEATH_TRIGGER);
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    protected void tickDeath() {
        if (this.isPhase2() && this.isPhase3BreakdownActive()) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.tickPhase3Breakdown(serverLevel);
            }
            return;
        }
        if (this.isPhase1() && this.getPhaseState() == PhaseState.PHASE1_TRANSITION) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.setPos(this.anchorX, this.anchorY, this.anchorZ);
                this.setDeltaMovement(Vec3.ZERO);
                ++this.phaseTicks;
                this.setPhaseProgress(Math.min(this.phaseTicks, SeraphimStats.PHASE1_END_ANIM_TICKS));
                if (this.phaseTicks >= SeraphimStats.PHASE1_END_ANIM_TICKS + SeraphimStats.PHASE_ANIM_MARGIN_TICKS
                        && !this.phase2SpawnAttempted) {
                    this.phase2SpawnAttempted = true;
                    this.spawnPhase2OrRollback(serverLevel);
                }
            }
            return;
        }
        ++this.deathTime;
        if (this.deathTime >= SeraphimStats.DEATH_CORPSE_TICKS && !this.level().isClientSide() && !this.isRemoved()) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(Entity.RemovalReason.KILLED);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt(TAG_PHASE_STATE, this.getPhaseState().ordinal());
        tag.putInt(TAG_PHASE_TICKS, this.phaseTicks);
        tag.putFloat(TAG_HEALTH_BEFORE_HIT, this.healthBeforeHit);
        tag.putBoolean(TAG_BREAKDOWN_ACTIVE, this.isPhase3BreakdownActive());
        tag.putInt(TAG_BREAKDOWN_TICKS, this.breakdownTicks);
        tag.putBoolean(TAG_BREAKDOWN_DAGGER, this.breakdownDaggerSpawned);
        tag.putBoolean(TAG_BREAKDOWN_STAFF, this.breakdownStaffSpawned);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        PhaseState saved = PhaseState.byId(tag.getInt(TAG_PHASE_STATE));
        this.phaseTicks = tag.getInt(TAG_PHASE_TICKS);
        this.healthBeforeHit = tag.getFloat(TAG_HEALTH_BEFORE_HIT);
        boolean savedBreakdown = tag.getBoolean(TAG_BREAKDOWN_ACTIVE);
        this.breakdownTicks = tag.getInt(TAG_BREAKDOWN_TICKS);
        this.breakdownDaggerSpawned = tag.getBoolean(TAG_BREAKDOWN_DAGGER);
        this.breakdownStaffSpawned = tag.getBoolean(TAG_BREAKDOWN_STAFF);
        this.breakdownPhase3Attempted = false;
        if (savedBreakdown && this.isPhase2()) {
            // 读档/区块重载时恢复崩解时间线：保留进度与已生成武器标记，不重复触发已完成的阶段与武器
            this.captureBreakdownAnchor();
            this.deathTime = 0;
            this.hurtTime = 0;
            this.setPhaseState(PhaseState.PHASE2_ACTIVE);
            this.setPhaseProgress(0);
            this.setNoAi(true);
            this.setInvulnerable(true);
            this.setCastingSkill(false);
            int restoredTicks = Math.max(0, Math.min(this.breakdownTicks,
                    SeraphimStats.PHASE3_BREAKDOWN_SPAWN_START));
            this.breakdownTicks = restoredTicks;
            this.setPhase3BreakdownTicks(restoredTicks);
            this.forcePhase3BreakdownStage(breakdownStageForTicks(restoredTicks));
            if (this.getHealth() > 0.0F) {
                this.setHealth(0.0F);
            }
        } else if (saved == PhaseState.PHASE1_TRANSITION) {
            // 读档时若仍处于转换中（未生成第二阶段），回滚为第一阶段继续存在
            this.setPhaseState(PhaseState.PHASE1_ACTIVE);
            this.setPhaseProgress(0);
            this.phaseTicks = 0;
            this.deathTime = 0;
            this.phase2SpawnAttempted = false;
            this.setNoAi(false);
            this.setInvulnerable(false);
            if (this.getHealth() <= 0.0F) {
                this.setHealth(Math.min(Math.max(1.0F, this.healthBeforeHit), this.getMaxHealth()));
            }
        } else if (saved == PhaseState.PHASE2_INTRO) {
            this.setPhaseState(PhaseState.PHASE2_ACTIVE);
            this.setPhaseProgress(0);
            this.phaseTicks = 0;
            this.deathTime = 0;
            this.setNoAi(false);
            this.setInvulnerable(false);
            if (this.getHealth() <= 0.0F) {
                this.setHealth(this.getMaxHealth());
            }
        } else {
            this.setPhaseState(saved);
        }
        if (!savedBreakdown || !this.isPhase2()) {
            this.breakdownTicks = 0;
            this.breakdownDaggerSpawned = false;
            this.breakdownStaffSpawned = false;
            this.breakdownPhase3Attempted = false;
            this.setPhase3BreakdownTicks(0);
            this.forcePhase3BreakdownStage(Phase3BreakdownStage.NONE);
        }
        // 强化状态与绑定匕首为运行期临时状态，读档/重新加载后强制复位，避免残留
        this.bloodSanctuaryDagger = null;
        this.endBloodSanctuary();
        this.activeDarkFinale = null;
        this.entityData.set(DATA_ENRAGED, false);
        this.entityData.set(DATA_CASTING_SKILL, false);
        this.flightController.reset();
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public void remove(RemovalReason reason) {
        this.setCastingSkill(false);
        this.flightController.reset();
        if (this.level() instanceof ServerLevel) {
            this.cleanupBloodSanctuaryOnOwnerGone();
            this.clearDarkFinaleOnOwnerGone();
        }
        super.remove(reason);
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
