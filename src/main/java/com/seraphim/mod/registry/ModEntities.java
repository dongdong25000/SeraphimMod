package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.BloodSlashEntity;
import com.seraphim.mod.entity.DivineShockwaveEntity;
import com.seraphim.mod.entity.HeadFeedbackEntity;
import com.seraphim.mod.entity.Phase3BreakdownWeaponEntity;
import com.seraphim.mod.entity.CoreDaggerEntity;
import com.seraphim.mod.entity.DaggerProjectionEntity;
import com.seraphim.mod.entity.DarkGoldDaggerEntity;
import com.seraphim.mod.entity.DarkGoldFeatherEntity;
import com.seraphim.mod.entity.PlayerCoreDaggerEntity;
import com.seraphim.mod.entity.PlayerBullEyeCastEntity;
import com.seraphim.mod.entity.PlayerDarkGoldFeatherEntity;
import com.seraphim.mod.entity.PlayerEagleEyeCastEntity;
import com.seraphim.mod.entity.PlayerRoarCastEntity;
import com.seraphim.mod.entity.PlayerThrownBloodDaggerEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SolarOrbEntity;
import com.seraphim.mod.entity.SolarSpiritEntity;
import com.seraphim.mod.entity.ThrownBloodDaggerEntity;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import com.seraphim.mod.entity.TempleSealDisplayEntity;
import com.seraphim.mod.entity.TriHeadBeamEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, SeraphimMod.MOD_ID);

    public static final Supplier<EntityType<SeraphimEntity>> SERAPHIM_PHASE1 =
            ENTITY_TYPES.register("seraphim_phase1", () -> EntityType.Builder
                    .of(SeraphimEntity::new, MobCategory.MONSTER)
                    .sized(4.5F, 6.25F)
                    .clientTrackingRange(12)
                    .updateInterval(3)
                    .fireImmune()
                    .build("seraphim:seraphim_phase1"));

    public static final Supplier<EntityType<SeraphimEntity>> SERAPHIM_PHASE2 =
            ENTITY_TYPES.register("seraphim_phase2", () -> EntityType.Builder
                    .of(SeraphimEntity::new, MobCategory.MONSTER)
                    .sized(4.5F, 6.25F)
                    .clientTrackingRange(12)
                    .updateInterval(3)
                    .fireImmune()
                    .build("seraphim:seraphim_phase2"));

    // ===== 第三阶段「三重圣相·炽天使」独立实体 =====
    public static final Supplier<EntityType<SeraphimPhase3Entity>> SERAPHIM_PHASE3 =
            ENTITY_TYPES.register("seraphim_phase3", () -> EntityType.Builder
                    .of(SeraphimPhase3Entity::new, MobCategory.MONSTER)
                    .sized(5.8F, 5.5F)
                    .clientTrackingRange(12)
                    .updateInterval(3)
                    .fireImmune()
                    .build("seraphim:seraphim_phase3"));

    // ===== 第三阶段太阳精灵（独立辅助实体，纯代码几何渲染） =====
    public static final Supplier<EntityType<SolarSpiritEntity>> SOLAR_SPIRIT =
            ENTITY_TYPES.register("solar_spirit", () -> EntityType.Builder
                    .<SolarSpiritEntity>of(SolarSpiritEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.8F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:solar_spirit"));

    // ===== 第三阶段「六翼·暗金天羽」独立弹射物（纯代码几何渲染） =====
    public static final Supplier<EntityType<DarkGoldFeatherEntity>> DARK_GOLD_FEATHER =
            ENTITY_TYPES.register("dark_gold_feather", () -> EntityType.Builder
                    .<DarkGoldFeatherEntity>of(DarkGoldFeatherEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:dark_gold_feather"));

    public static final Supplier<EntityType<DarkGoldDaggerEntity>> DARK_GOLD_DAGGER =
            ENTITY_TYPES.register("dark_gold_dagger", () -> EntityType.Builder
                    .<DarkGoldDaggerEntity>of(DarkGoldDaggerEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:dark_gold_dagger"));

    // ===== 玩家四件套技能「六翼·暗金天羽」独立羽毛（与 BOSS 羽毛完全隔离） =====
    public static final Supplier<EntityType<PlayerDarkGoldFeatherEntity>> PLAYER_DARK_GOLD_FEATHER =
            ENTITY_TYPES.register("player_dark_gold_feather", () -> EntityType.Builder
                    .<PlayerDarkGoldFeatherEntity>of(PlayerDarkGoldFeatherEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_dark_gold_feather"));

    public static final Supplier<EntityType<SolarOrbEntity>> SOLAR_ORB =
            ENTITY_TYPES.register("solar_orb", () -> EntityType.Builder
                    .<SolarOrbEntity>of(SolarOrbEntity::new, MobCategory.MISC)
                    .sized(0.6F, 0.6F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:solar_orb"));

    public static final Supplier<EntityType<BloodSlashEntity>> BLOOD_SLASH =
            ENTITY_TYPES.register("blood_slash", () -> EntityType.Builder
                    .<BloodSlashEntity>of(BloodSlashEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:blood_slash"));

    public static final Supplier<EntityType<DivineShockwaveEntity>> DIVINE_SHOCKWAVE =
            ENTITY_TYPES.register("divine_shockwave", () -> EntityType.Builder
                    .<DivineShockwaveEntity>of(DivineShockwaveEntity::new, MobCategory.MISC)
                    .sized(1.0F, 1.0F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:divine_shockwave"));

    public static final Supplier<EntityType<TriHeadBeamEntity>> TRI_HEAD_BEAM =
            ENTITY_TYPES.register("tri_head_beam", () -> EntityType.Builder
                    .<TriHeadBeamEntity>of(TriHeadBeamEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("seraphim:tri_head_beam"));

    public static final Supplier<EntityType<HeadFeedbackEntity>> HEAD_FEEDBACK =
            ENTITY_TYPES.register("head_feedback", () -> EntityType.Builder
                    .<HeadFeedbackEntity>of(HeadFeedbackEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .build("seraphim:head_feedback"));

    // ===== 第二阶段「鲜血圣域·猩红刀雨」新增实体（核心匕首与匕首投影严格分离） =====
    public static final Supplier<EntityType<ThrownBloodDaggerEntity>> THROWN_BLOOD_DAGGER =
            ENTITY_TYPES.register("thrown_blood_dagger", () -> EntityType.Builder
                    .<ThrownBloodDaggerEntity>of(ThrownBloodDaggerEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:thrown_blood_dagger"));

    public static final Supplier<EntityType<DaggerProjectionEntity>> DAGGER_PROJECTION =
            ENTITY_TYPES.register("dagger_projection", () -> EntityType.Builder
                    .<DaggerProjectionEntity>of(DaggerProjectionEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:dagger_projection"));

    public static final Supplier<EntityType<CoreDaggerEntity>> CORE_DAGGER =
            ENTITY_TYPES.register("core_dagger", () -> EntityType.Builder
                    .<CoreDaggerEntity>of(CoreDaggerEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1.3F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:core_dagger"));

    // ===== 玩家投掷的鲜血核心匕首（独立于 BOSS 核心匕首，支持玩家所有权/召回/取回） =====
    public static final Supplier<EntityType<PlayerCoreDaggerEntity>> PLAYER_CORE_DAGGER =
            ENTITY_TYPES.register("player_core_dagger", () -> EntityType.Builder
                    .<PlayerCoreDaggerEntity>of(PlayerCoreDaggerEntity::new, MobCategory.MISC)
                    .sized(0.7F, 1.3F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_core_dagger"));

    public static final Supplier<EntityType<PlayerThrownBloodDaggerEntity>> PLAYER_THROWN_BLOOD_DAGGER =
            ENTITY_TYPES.register("player_thrown_blood_dagger", () -> EntityType.Builder
                    .<PlayerThrownBloodDaggerEntity>of(PlayerThrownBloodDaggerEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_thrown_blood_dagger"));

    // ===== 第二阶段→第三阶段崩解演出：脱落的鲜血匕首 / 太阳权杖独立武器实体 =====
    public static final Supplier<EntityType<Phase3BreakdownWeaponEntity>> PHASE3_BREAKDOWN_WEAPON =
            ENTITY_TYPES.register("phase3_breakdown_weapon", () -> EntityType.Builder
                    .<Phase3BreakdownWeaponEntity>of(Phase3BreakdownWeaponEntity::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build("seraphim:phase3_breakdown_weapon"));

    // 玩家鹰面头颅施法特效实体：仅承载「鹰首·万目天视」技能状态与视觉同步，实现复用 BOSS 第三阶段技能核心
    public static final Supplier<EntityType<PlayerEagleEyeCastEntity>> PLAYER_EAGLE_EYE_CAST =
            ENTITY_TYPES.register("player_eagle_eye_cast", () -> EntityType.Builder
                    .<PlayerEagleEyeCastEntity>of(PlayerEagleEyeCastEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_eagle_eye_cast"));

    // 玩家狮面首头颅技能实体：承载蓄力/持续激活/主动冲锋状态与视觉同步，复用 BOSS 第三阶段狮首战吼核心
    public static final Supplier<EntityType<PlayerRoarCastEntity>> PLAYER_ROAR_CAST =
            ENTITY_TYPES.register("player_roar_cast", () -> EntityType.Builder
                    .<PlayerRoarCastEntity>of(PlayerRoarCastEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_roar_cast"));

    // 玩家牛面头颅技能实体：承载 45 刻蓄力/100 刻激光/20 刻收束状态与视觉同步，复用 BOSS 牛眼技能核心
    public static final Supplier<EntityType<PlayerBullEyeCastEntity>> PLAYER_BULL_EYE_CAST =
            ENTITY_TYPES.register("player_bull_eye_cast", () -> EntityType.Builder
                    .<PlayerBullEyeCastEntity>of(PlayerBullEyeCastEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(12)
                    .updateInterval(1)
                    .fireImmune()
                    .build("seraphim:player_bull_eye_cast"));

    // ===== 失落的天界圣殿：圣印静态展示实体与审判挑战 Boss 天体圣骑士 =====
    public static final Supplier<EntityType<TempleSealDisplayEntity>> TEMPLE_SEAL_DISPLAY =
            ENTITY_TYPES.register("temple_seal_display", () -> EntityType.Builder
                    .<TempleSealDisplayEntity>of(TempleSealDisplayEntity::new, MobCategory.MISC)
                    .sized(0.8F, 0.8F)
                    .clientTrackingRange(8)
                    .updateInterval(20)
                    .fireImmune()
                    .build("seraphim:temple_seal_display"));

    public static final Supplier<EntityType<CelestialPaladinEntity>> CELESTIAL_PALADIN =
            ENTITY_TYPES.register("celestial_paladin", () -> EntityType.Builder
                    .<CelestialPaladinEntity>of(CelestialPaladinEntity::new, MobCategory.MONSTER)
                    .sized(1.1F, 2.9F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build("seraphim:celestial_paladin"));

    private ModEntities() {}
}
