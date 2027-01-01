package com.seraphim.mod.entity;

public final class SeraphimStats {
    public static final double PHASE1_MAX_HEALTH = 150.0D;
    public static final double PHASE1_ARMOR = 8.0D;
    public static final double PHASE2_MAX_HEALTH = 200.0D;
    public static final double PHASE2_ARMOR = 0.0D;
    public static final double PHASE2_ARMOR_TOUGHNESS = 8.0D;
    public static final double ATTACK_DAMAGE = 12.0D;
    public static final double KNOCKBACK_RESISTANCE = 1.0D;
    public static final double MOVEMENT_SPEED = 0.25D;
    // 第二阶段低血量（低于最大生命 50%）狂暴：移动速度 +40%，施法期间可移动
    public static final double PHASE2_ENRAGE_HEALTH_RATIO = 0.5D;
    public static final double PHASE2_ENRAGE_SPEED_BONUS = 0.4D;
    // 第三阶段低血量（低于最大生命 50%）狂暴：移动速度 +40%，残影特效
    public static final double PHASE3_ENRAGE_HEALTH_RATIO = 0.5D;
    public static final double PHASE3_ENRAGE_SPEED_BONUS = 0.4D;
    // 施法期间移速降低 50%；「鲜血圣域」强化（三重圣相）施法期间移速降低 75%
    public static final double CAST_SPEED_REDUCTION = 0.5D;
    public static final double ENHANCED_CAST_SPEED_REDUCTION = 0.75D;
    public static final double FOLLOW_RANGE = 32.0D;

    // 近战判定距离：实体中心到目标中心的距离（格）
    public static final double ATTACK_REACH = 4.0D;
    // 普通攻击间隔（游戏刻，20 刻 = 1 秒）
    public static final int ATTACK_INTERVAL_TICKS = 30;
    public static final double CHASE_SPEED_MODIFIER = 1.0D;
    public static final double STROLL_SPEED_MODIFIER = 0.6D;

    // 死亡动画约 1.6 秒，尸体保留 40 刻（2 秒）后再移除
    public static final int DEATH_CORPSE_TICKS = 40;

    // ===== 阶段转换（第一阶段 → 第二阶段） =====
    // 第一阶段结束动画（复用 death，1.6 秒定格最后一帧）
    public static final int PHASE1_END_ANIM_TICKS = 32;
    // 第二阶段登场动画（倒放 death，1.6 秒只播一次）
    public static final int PHASE2_INTRO_ANIM_TICKS = 32;
    // 服务端按动画时长计时时额外等待的余量刻数，覆盖触发包到达与首帧渲染延迟
    public static final int PHASE_ANIM_MARGIN_TICKS = 2;

    // ===== 太阳权杖·光之裁决（特殊远程技能） =====
    // 触发距离范围（实体中心到目标中心，格）：下限高于近战 4 格，避免贴近时释放远程技能
    public static final double SOLAR_SKILL_MIN_RANGE = 6.0D;
    public static final double SOLAR_SKILL_MAX_RANGE = 24.0D;
    // 技能独立冷却（刻，从能量弹发射时刻起算）
    public static final int SOLAR_SKILL_COOLDOWN_TICKS = 220;
    // 蓄力阶段被取消后的重试间隔（刻）
    public static final int SOLAR_SKILL_RETRY_TICKS = 20;
    // 蓄力时长（刻），与 solar_charge 动画 1.5 秒等长
    public static final int SOLAR_CHARGE_TICKS = 30;
    // 释放后收招锁定（刻），与 solar_release 动画 0.6 秒等长
    public static final int SOLAR_RELEASE_LOCK_TICKS = 12;
    // 能量弹参数
    public static final double SOLAR_ORB_DAMAGE = 20.0D;
    public static final double SOLAR_ORB_SPEED = 0.8D;
    public static final int SOLAR_ORB_MAX_LIFETIME_TICKS = 80;
    // 能量弹生成点：目标方向前方偏移与相对眼高偏移（格），约在举起的太阳权杖附近
    public static final double SOLAR_ORB_SPAWN_FORWARD = 1.6D;
    public static final double SOLAR_ORB_SPAWN_UP = 0.5D;
    // 第二阶段命中爆炸强化：方块破坏半径、波及玩家半径（格）、受波及玩家致盲时长（刻）
    public static final double SOLAR_PHASE2_EXPLOSION_BLOCK_RADIUS = 2.5D;
    public static final double SOLAR_PHASE2_EXPLOSION_PLAYER_RADIUS = 5.0D;
    public static final int SOLAR_PHASE2_BLIND_TICKS = 60;

    // ===== 鲜血匕首·血色斩击（特殊近中程技能） =====
    // 触发距离范围（实体中心到目标中心，格）
    public static final double BLOOD_SLASH_MIN_RANGE = 3.0D;
    public static final double BLOOD_SLASH_MAX_RANGE = 9.0D;
    // 技能独立冷却（刻，从剑气发射时刻起算）
    public static final int BLOOD_SLASH_COOLDOWN_TICKS = 120;
    // 蓄力阶段被取消后的重试间隔（刻）
    public static final int BLOOD_SLASH_RETRY_TICKS = 20;
    // 蓄力时长（刻），与 blood_slash_charge 动画 0.8 秒等长
    public static final int BLOOD_SLASH_CHARGE_TICKS = 16;
    // 释放后收招锁定（刻），与 blood_slash_release 动画 0.5 秒等长
    public static final int BLOOD_SLASH_RELEASE_LOCK_TICKS = 10;
    // 剑气参数：伤害、飞行速度（格/刻）、最大飞行距离（格）、最大存在时间（刻）
    public static final double BLOOD_SLASH_DAMAGE = 12.0D;
    public static final double BLOOD_SLASH_SPEED = 1.2D;
    public static final double BLOOD_SLASH_MAX_DISTANCE = 16.0D;
    public static final int BLOOD_SLASH_LIFETIME_TICKS = 20;
    // 剑气生成点：目标方向前方、右手侧偏移与相对眼高偏移（格），约在鲜血匕首附近
    public static final double BLOOD_SLASH_SPAWN_FORWARD = 1.4D;
    public static final double BLOOD_SLASH_SPAWN_RIGHT = 0.6D;
    public static final double BLOOD_SLASH_SPAWN_UP = 0.4D;
    // 第二阶段血色斩击强化：渲染与碰撞尺寸放大倍数、沿路径破坏方块半径（格，固定上限）
    public static final double BLOOD_SLASH_PHASE2_SCALE = 3.0D;
    public static final double BLOOD_SLASH_PHASE2_BREAK_RADIUS = 1.5D;

    // ===== 第二阶段「鲜血圣域·猩红刀雨」 =====
    // 每第三次释放血色斩击改为投掷鲜血匕首
    public static final int BLOOD_SLASH_THROW_EVERY = 3;
    // 投掷物参数：速度（格/刻）、最大飞行时间（刻）
    public static final double THROWN_DAGGER_SPEED = 1.8D;
    public static final int THROWN_DAGGER_MAX_LIFETIME_TICKS = 60;
    // 核心匕首属性（仅核心匕首拥有，匕首投影不继承）
    public static final double CORE_DAGGER_MAX_HEALTH = 30.0D;
    public static final double CORE_DAGGER_ARMOR = 30.0D;
    public static final double CORE_DAGGER_ARMOR_TOUGHNESS = 10.0D;
    // 强化状态刀雨：间隔（刻）、每次数量区间、水平 10×10 半边长（格）、生成高度偏移（格）
    public static final int BLOOD_SANCTUARY_RAIN_INTERVAL_TICKS = 20;
    public static final int BLOOD_SANCTUARY_RAIN_MIN_COUNT = 5;
    public static final int BLOOD_SANCTUARY_RAIN_MAX_COUNT = 8;
    // 强化刀雨与普通攻击追加刀雨的水平覆盖半边长（格，10×10）
    public static final double BLOOD_RAIN_HORIZONTAL_HALF_EXTENT = 5.0D;
    public static final double NORMAL_ATTACK_RAIN_HORIZONTAL_HALF_EXTENT = 5.0D;
    public static final double BLOOD_RAIN_HEIGHT_OFFSET = 10.0D;
    // 普通攻击追加刀雨数量区间（仅非强化状态且手持鲜血匕首）
    public static final int NORMAL_ATTACK_RAIN_MIN_COUNT = 3;
    public static final int NORMAL_ATTACK_RAIN_MAX_COUNT = 5;
    // 刀雨弹射物参数：垂直下落速度（格/刻，放慢以增强压迫感）、最大存在时间（刻）
    public static final double BLOOD_RAIN_DAGGER_SPEED = 0.55D;
    public static final int BLOOD_RAIN_DAGGER_LIFETIME_TICKS = 100;

    // ===== 六翼·神圣冲击波（特殊范围技能） =====
    // 触发距离：目标进入攻击半径内即可发动（实体中心到目标中心，格）
    public static final double DIVINE_SHOCKWAVE_TRIGGER_RANGE = 8.0D;
    // 冲击波作用半径（从炽天使中心起算，格）
    public static final double DIVINE_SHOCKWAVE_RADIUS = 8.0D;
    // 技能独立冷却（刻，从冲击波释放时刻起算）
    public static final int DIVINE_SHOCKWAVE_COOLDOWN_TICKS = 200;
    // 蓄力阶段被取消后的重试间隔（刻）
    public static final int DIVINE_SHOCKWAVE_RETRY_TICKS = 20;
    // 蓄力时长（刻），与 divine_shockwave_charge 动画 1.5 秒等长
    public static final int DIVINE_SHOCKWAVE_CHARGE_TICKS = 30;
    // 释放后收招锁定（刻），与 divine_shockwave_release 动画 0.6 秒等长
    public static final int DIVINE_SHOCKWAVE_RELEASE_LOCK_TICKS = 12;
    // 伤害与追加击退：受击本身自带 0.4 水平击退，这里再追加更大水平击退与少量上抛击飞
    public static final double DIVINE_SHOCKWAVE_DAMAGE = 10.0D;
    public static final double DIVINE_SHOCKWAVE_KNOCKBACK = 0.65D;
    public static final double DIVINE_SHOCKWAVE_LAUNCH_UP = 0.4D;
    // 第二阶段命中附加悬浮：悬浮效果时长（刻，1 秒）与等级（1 级）
    public static final int DIVINE_SHOCKWAVE_PHASE2_LEVITATION_TICKS = 20;
    public static final int DIVINE_SHOCKWAVE_PHASE2_LEVITATION_AMPLIFIER = 0;
    // 视觉实体存活时长（刻）：蓄力地面光环 / 释放扩散冲击波
    public static final int DIVINE_SHOCKWAVE_HALO_LIFETIME_TICKS = 30;
    public static final int DIVINE_SHOCKWAVE_BURST_LIFETIME_TICKS = 12;

    // ===== 三重圣相·三首协同审判（特殊三首射线技能） =====
    // 触发距离范围（实体中心到目标中心，格）
    public static final double TRI_HEAD_MIN_RANGE = 0.0D;
    public static final double TRI_HEAD_MAX_RANGE = 16.0D;
    // 技能独立冷却（刻，从第一道射线释放时刻起算）
    public static final int TRI_HEAD_COOLDOWN_TICKS = 300;
    // 蓄力阶段被取消后的重试间隔（刻）
    public static final int TRI_HEAD_RETRY_TICKS = 20;
    // 蓄力时长（刻），与 three_head_charge 动画 2 秒等长
    public static final int TRI_HEAD_CHARGE_TICKS = 40;
    // 相邻射线发射间隔（刻，0.55 秒，大于原版 0.5 秒受伤无敌间隔，避免连续射线伤害被吞）
    public static final int TRI_HEAD_BEAM_INTERVAL_TICKS = 11;
    // 释放后收招锁定（刻），与 three_head_release 动画 1.75 秒等长（1.1 秒三连射线 + 收尾恢复）
    public static final int TRI_HEAD_RELEASE_LOCK_TICKS = 35;
    // 每道射线独立伤害
    public static final double TRI_HEAD_BEAM_DAMAGE = 10.0D;
    // 光束最大长度（格）：仅决定射线/光束能伸多远，技能触发距离仍为 TRI_HEAD_MAX_RANGE = 16，避免目标后撤一步就躲掉
    public static final double TRI_HEAD_BEAM_MAX_DISTANCE = 32.0D;
    // 射线实体存活时长（刻）：0.1 秒伸展 + 约 1 秒光束
    public static final int TRI_HEAD_BEAM_LIFETIME_TICKS = 22;
    public static final int TRI_HEAD_BEAM_REVEAL_TICKS = 2;
    // 金色射线命中：吸收 III 级 = 12 点吸收生命值，持续 12 秒
    public static final int TRI_HEAD_GOLD_ABSORPTION_AMPLIFIER = 2;
    public static final int TRI_HEAD_GOLD_ABSORPTION_TICKS = 240;
    // 红色射线命中：恢复 24 点生命值（受最大生命值限制）
    public static final double TRI_HEAD_RED_HEAL = 24.0D;
    // 命中反馈实体存活时长（刻）
    public static final int TRI_HEAD_FEEDBACK_LIFETIME_TICKS = 20;
    // 三个头颅相对实体脚底的位置偏移（取自 geo 骨骼立方体中心，格）：x 为模型左右、y 为高度
    public static final double TRI_HEAD_LEFT_OFFSET_X = 0.875D;
    public static final double TRI_HEAD_CENTER_OFFSET_X = 0.0D;
    public static final double TRI_HEAD_RIGHT_OFFSET_X = -0.875D;
    public static final double TRI_HEAD_SIDE_OFFSET_Y = 5.4375D;
    public static final double TRI_HEAD_CENTER_OFFSET_Y = 5.59375D;
    // 胸口黑金眼睛位置偏移（取自 torso 骨骼内部包围盒 y 52~77、正面 internal -Z = 6 像素，16 像素 = 1 格）
    public static final double TRI_HEAD_CHEST_OFFSET_Y = 4.03125D;
    public static final double TRI_HEAD_CHEST_OFFSET_FORWARD = 0.4D;

    // ===== 第二阶段「三重圣相·黑暗终审」 =====
    // 每第二次成功释放三首协同审判追加一次胸口巨型激光
    public static final int TRI_HEAD_DARK_RELEASE_EVERY = 2;
    // 三束头部激光全部发射并结束后再启动（第三束延迟 2×间隔，存活 TRI_HEAD_BEAM_LIFETIME_TICKS）
    public static final int TRI_HEAD_DARK_START_DELAY_TICKS =
            TRI_HEAD_BEAM_INTERVAL_TICKS * 2 + TRI_HEAD_BEAM_LIFETIME_TICKS;
    // 胸口激光持续 60 刻 = 3 秒
    public static final int TRI_HEAD_DARK_LIFETIME_TICKS = 60;
    // 每次伤害 13 HP，每 10 刻（0.5 秒）结算一次，最多 6 次
    public static final double TRI_HEAD_DARK_DAMAGE = 13.0D;
    public static final int TRI_HEAD_DARK_DAMAGE_INTERVAL_TICKS = 10;
    public static final int TRI_HEAD_DARK_MAX_HITS = 6;
    // 最大转向角速度 0.3°/刻（6°/秒）：玩家横向走位可轻松甩开光束，水平与俯仰同时受限
    public static final double TRI_HEAD_DARK_TURN_DEGREES_PER_TICK = 0.3D;
    // 激光最大长度（格）与判定/视觉一致的碰撞半径（格，对应主光束半宽）
    public static final double TRI_HEAD_DARK_MAX_DISTANCE = 40.0D;
    public static final double TRI_HEAD_DARK_COLLISION_RADIUS = 1.2D;
    public static final int TRI_HEAD_DARK_REVEAL_TICKS = 3;

    // ===== 第二阶段→第三阶段「形态崩解与重构」演出 =====
    // 材质渐变：过渡贴图 6 阶段，持续 50 刻（2.5 秒）
    public static final int PHASE3_BREAKDOWN_MATERIAL_TICKS = 50;
    // 四肢消散阶段（相对四肢阶段起点，刻）：手臂从远端向肩部、腿部从脚底向髋部，左右略有先后
    public static final int BREAKDOWN_BOOT_LEFT_START = 0;
    public static final int BREAKDOWN_BOOT_LEFT_END = 10;
    public static final int BREAKDOWN_BOOT_RIGHT_START = 2;
    public static final int BREAKDOWN_BOOT_RIGHT_END = 12;
    public static final int BREAKDOWN_SHIN_LEFT_START = 6;
    public static final int BREAKDOWN_SHIN_LEFT_END = 26;
    public static final int BREAKDOWN_SHIN_RIGHT_START = 8;
    public static final int BREAKDOWN_SHIN_RIGHT_END = 28;
    public static final int BREAKDOWN_THIGH_LEFT_START = 20;
    public static final int BREAKDOWN_THIGH_LEFT_END = 40;
    public static final int BREAKDOWN_THIGH_RIGHT_START = 22;
    public static final int BREAKDOWN_THIGH_RIGHT_END = 42;
    public static final int BREAKDOWN_HAND_RIGHT_START = 14;
    public static final int BREAKDOWN_HAND_RIGHT_END = 24;
    public static final int BREAKDOWN_FORE_RIGHT_START = 20;
    public static final int BREAKDOWN_FORE_RIGHT_END = 40;
    public static final int BREAKDOWN_UPPER_RIGHT_START = 36;
    public static final int BREAKDOWN_UPPER_RIGHT_END = 56;
    public static final int BREAKDOWN_HAND_LEFT_START = 26;
    public static final int BREAKDOWN_HAND_LEFT_END = 36;
    public static final int BREAKDOWN_FORE_LEFT_START = 32;
    public static final int BREAKDOWN_FORE_LEFT_END = 52;
    public static final int BREAKDOWN_UPPER_LEFT_START = 48;
    public static final int BREAKDOWN_UPPER_LEFT_END = 68;
    // 四肢阶段总长（含消散完成后的短暂间隔），期间掉落两件武器，滴落时间与对应手部开始消散一致
    public static final int PHASE3_BREAKDOWN_LIMB_PHASE_TICKS = 78;
    // 主体消散阶段（相对起点，刻）：翅膀/光环/头颅/躯干依次失去实体，最后整体淡出
    public static final int BREAKDOWN_BODY_WING_LOWER_START = 0;
    public static final int BREAKDOWN_BODY_WING_LOWER_END = 12;
    public static final int BREAKDOWN_BODY_WING_MIDDLE_START = 4;
    public static final int BREAKDOWN_BODY_WING_MIDDLE_END = 18;
    public static final int BREAKDOWN_BODY_WING_UPPER_START = 8;
    public static final int BREAKDOWN_BODY_WING_UPPER_END = 24;
    public static final int BREAKDOWN_BODY_HALO_START = 4;
    public static final int BREAKDOWN_BODY_HALO_END = 16;
    public static final int BREAKDOWN_BODY_NECK_START = 10;
    public static final int BREAKDOWN_BODY_NECK_END = 22;
    public static final int BREAKDOWN_BODY_HEAD_SIDE_START = 12;
    public static final int BREAKDOWN_BODY_HEAD_SIDE_END = 26;
    public static final int BREAKDOWN_BODY_HEAD_CENTER_START = 16;
    public static final int BREAKDOWN_BODY_HEAD_CENTER_END = 30;
    public static final int BREAKDOWN_BODY_TORSO_START = 18;
    public static final int BREAKDOWN_BODY_TORSO_END = 38;
    public static final int BREAKDOWN_BODY_PELVIS_START = 22;
    public static final int BREAKDOWN_BODY_PELVIS_END = 40;
    public static final int BREAKDOWN_BODY_ALPHA_FADE_START = 32;
    public static final int PHASE3_BREAKDOWN_BODY_TICKS = 40;
    // 二阶段完全消失后到三阶段实体生成的过渡间隔
    public static final int PHASE3_BREAKDOWN_SPAWN_GAP_TICKS = 8;
    public static final int PHASE3_BREAKDOWN_LIMBS_START = PHASE3_BREAKDOWN_MATERIAL_TICKS;
    public static final int PHASE3_BREAKDOWN_BODY_START =
            PHASE3_BREAKDOWN_LIMBS_START + PHASE3_BREAKDOWN_LIMB_PHASE_TICKS;
    public static final int PHASE3_BREAKDOWN_SPAWN_START =
            PHASE3_BREAKDOWN_BODY_START + PHASE3_BREAKDOWN_BODY_TICKS;
    public static final int PHASE3_BREAKDOWN_TOTAL_TICKS =
            PHASE3_BREAKDOWN_SPAWN_START + PHASE3_BREAKDOWN_SPAWN_GAP_TICKS;
    // 掉落武器：二阶段绑定姿态下的模型局部中心（像素，16 像素 = 1 格）
    public static final double BREAKDOWN_DAGGER_CENTER_X = -15.0D;
    public static final double BREAKDOWN_DAGGER_CENTER_Y = 28.5D;
    public static final double BREAKDOWN_DAGGER_CENTER_Z = -1.0D;
    public static final double BREAKDOWN_STAFF_CENTER_X = 15.0D;
    public static final double BREAKDOWN_STAFF_CENTER_Y = 51.75D;
    public static final double BREAKDOWN_STAFF_CENTER_Z = -1.0D;
    // 掉落武器物理：重力、反弹系数、落地停留时长与下沉时长（刻）、初始微动
    public static final double BREAKDOWN_WEAPON_GRAVITY = 0.038D;
    public static final double BREAKDOWN_WEAPON_BOUNCE = 0.28D;
    public static final int BREAKDOWN_DAGGER_REST_TICKS = 16;
    public static final int BREAKDOWN_STAFF_REST_TICKS = 22;
    public static final int BREAKDOWN_WEAPON_SINK_TICKS = 36;
    public static final double BREAKDOWN_WEAPON_SINK_SPEED = 0.05D;
    public static final int BREAKDOWN_WEAPON_MAX_FALL_TICKS = 160;
    // 三阶段苏醒演出：动画 awakening 4 秒（80 刻），结束后进入待机
    public static final int PHASE3_AWAKENING_TICKS = 80;
    public static final int PHASE3_AWAKENING_FADE_IN_TICKS = 16;

    // ===== 第三阶段死亡演出 phase3_death（8 秒 = 160 刻，结束后额外保留 4 刻用于末帧消散再清理实体） =====
    public static final int PHASE3_DEATH_ANIM_TICKS = 160;
    public static final int PHASE3_DEATH_TOTAL_TICKS = 164;
    // 第三幕起六翼从最外侧（尖端随骨骼缩放向翼根收拢）依次消散：下层 → 中层 → 上层
    public static final int PHASE3_DEATH_WING_LOWER_START = 84;
    public static final int PHASE3_DEATH_WING_LOWER_END = 124;
    public static final int PHASE3_DEATH_WING_MIDDLE_START = 92;
    public static final int PHASE3_DEATH_WING_MIDDLE_END = 132;
    public static final int PHASE3_DEATH_WING_UPPER_START = 100;
    public static final int PHASE3_DEATH_WING_UPPER_END = 140;
    public static final int PHASE3_DEATH_CLASP_LOWER_START = 90;
    public static final int PHASE3_DEATH_CLASP_LOWER_END = 130;
    public static final int PHASE3_DEATH_CLASP_MIDDLE_START = 98;
    public static final int PHASE3_DEATH_CLASP_MIDDLE_END = 138;
    public static final int PHASE3_DEATH_CLASP_UPPER_START = 106;
    public static final int PHASE3_DEATH_CLASP_UPPER_END = 146;
    // 光环在停止旋转后于第四幕消散
    public static final int PHASE3_DEATH_HALO_FADE_START = 132;
    public static final int PHASE3_DEATH_HALO_FADE_END = 152;
    // 主体整体淡出与第四幕核心闪光/翅膀残余几何碎片时间窗
    public static final int PHASE3_DEATH_ALPHA_FADE_START = 136;
    public static final int PHASE3_DEATH_ALPHA_FADE_END = 160;
    public static final int PHASE3_DEATH_SHARD_START = 78;
    public static final int PHASE3_DEATH_SHARD_END = 158;
    public static final int PHASE3_DEATH_CORE_FLASH_START = 122;
    public static final int PHASE3_DEATH_CORE_FLASH_END = 160;

    // ===== 第三阶段「被动匕首雨」 =====
    // 存活期间持续自动运行，无需施法；以炽天使当前位置为中心水平 20×20 格、上方 20 格生成刀雨投影。
    // 间隔、下落速度、存在时间与伤害沿用第二阶段刀雨参数；每轮数量提升至 20～30 把
    public static final int PHASE3_DAGGER_RAIN_INTERVAL_TICKS = BLOOD_SANCTUARY_RAIN_INTERVAL_TICKS;
    public static final int PHASE3_DAGGER_RAIN_MIN_COUNT = 20;
    public static final int PHASE3_DAGGER_RAIN_MAX_COUNT = 30;
    public static final double PHASE3_DAGGER_RAIN_HORIZONTAL_HALF_EXTENT = 10.0D;
    public static final double PHASE3_DAGGER_RAIN_HEIGHT_OFFSET = 20.0D;
    // 鲜血匕首徽章刀雨：每枚开启的徽章每轮各召唤一整批第三阶段刀雨（20～30 把），数量随开启徽章数线性叠加；
    // 为避免塞满背包时生成上千实体拖垮服务端，限制单个玩家同时存活的徽章刀雨投影总数，达到上限后本轮多出的徽章不再生成
    public static final int BADGE_RAIN_MAX_ACTIVE_PER_PLAYER = 1000;

    // ===== 第三阶段「太阳精灵」（独立辅助实体） =====
    // 悬浮在炽天使侧面偏下位置，避开三个头部与六翼
    public static final double SOLAR_SPIRIT_HOVER_SIDE = 4.4D;
    public static final double SOLAR_SPIRIT_HOVER_HEIGHT = 3.7D;
    public static final double SOLAR_SPIRIT_HOVER_MAX_SPEED = 1.2D;
    public static final double SOLAR_SPIRIT_HOVER_BLEND = 0.22D;
    // 本体附近通过查询已有绑定精灵防止重复生成（格）
    public static final double SOLAR_SPIRIT_ADOPT_RADIUS = 32.0D;
    // 弹射物扫描与威胁判定
    public static final int SOLAR_SPIRIT_SCAN_INTERVAL_TICKS = 2;
    public static final double SOLAR_SPIRIT_SCAN_RANGE = 24.0D;
    // 弹射物轨迹穿过炽天使包围盒向外扩张的安全范围（格）即视为威胁
    public static final double SOLAR_SPIRIT_THREAT_MARGIN = 1.25D;
    public static final int SOLAR_SPIRIT_THREAT_PREDICT_TICKS = 16;
    // 拦截移动速度（格/刻）、接触判定半径（格）与已处理弹射物记录保留时间（刻）
    public static final double SOLAR_SPIRIT_INTERCEPT_SPEED = 2.8D;
    public static final double SOLAR_SPIRIT_CONTACT_RADIUS = 1.25D;
    public static final int SOLAR_SPIRIT_PROCESSED_EXPIRE_TICKS = 120;
    // 反击：固定两发圣光制裁，发射后短促停留再返回
    public static final int SOLAR_SPIRIT_COUNTER_ORB_COUNT = 2;
    public static final double SOLAR_SPIRIT_COUNTER_ORB_SPREAD = 0.16D;
    public static final int SOLAR_SPIRIT_COUNTER_POSE_TICKS = 4;
    // 第三阶段圣光制裁命中施加的原版发光效果时长（刻）与圣相共鸣伤害加成
    public static final int SOLAR_SANCTION_GLOWING_TICKS = 200;
    public static final double PHASE3_GLOWING_DAMAGE_BONUS = 4.0D;

    // ===== 第三阶段「六翼·暗金天羽」主动远程技能 =====
    // 技能触发与节奏：目标在射程内且冷却结束；三批羽毛在扇翼动画期间快速发射，动画结束恢复 AI
    public static final int DARK_GOLD_FEATHERS_COOLDOWN_TICKS = 160;
    public static final double DARK_GOLD_FEATHERS_RANGE = 24.0D;
    public static final int DARK_GOLD_FEATHERS_CAST_TICKS = 18;
    public static final int DARK_GOLD_FEATHERS_BATCH_FIRST_TICK = 4;
    public static final int DARK_GOLD_FEATHERS_BATCH_INTERVAL_TICKS = 4;
    // 总数 30：每批左右各 5 片，共 3 批（上翼/中翼/下翼）
    public static final int DARK_GOLD_FEATHERS_COUNT = 30;
    public static final int DARK_GOLD_FEATHERS_BATCH_COUNT = 3;
    public static final int DARK_GOLD_FEATHERS_PER_BATCH_PER_SIDE = 5;
    // 扇形散布与速度
    public static final double DARK_GOLD_FEATHERS_SPEED = 1.25D;
    public static final double DARK_GOLD_FEATHERS_FAN_HALF_ANGLE = 24.0D;
    public static final double DARK_GOLD_FEATHERS_SIDE_FAN_BIAS = 5.0D;
    // 三批对应六翼分层：局部模型坐标（格），y 为高度，z 为向后翼根偏移，pitch 为额外抬升/下压角度
    public static final double[] DARK_GOLD_FEATHERS_WING_Y = {4.25D, 3.20D, 2.05D};
    public static final double[] DARK_GOLD_FEATHERS_WING_Z = {0.56D, 0.88D, 1.18D};
    public static final double[] DARK_GOLD_FEATHERS_PITCH_MIN = {-24.0D, -6.0D, 8.0D};
    public static final double[] DARK_GOLD_FEATHERS_PITCH_MAX = {-9.0D, 7.0D, 23.0D};
    public static final double DARK_GOLD_FEATHERS_WING_X_MIN = 1.85D;
    public static final double DARK_GOLD_FEATHERS_WING_X_MAX = 2.65D;
    // 羽毛弹射物：伤害、存续、弱追踪（每刻最大转向角、最大追踪夹角、最大追踪距离、重寻目标间隔）
    public static final double DARK_GOLD_FEATHERS_DAMAGE = 4.0D;
    public static final int DARK_GOLD_FEATHERS_LIFETIME_TICKS = 80;
    public static final double DARK_GOLD_FEATHERS_TRACK_TURN_DEGREES = 1.1D;
    public static final double DARK_GOLD_FEATHERS_TRACK_MAX_ANGLE = 50.0D;
    public static final double DARK_GOLD_FEATHERS_TRACK_RANGE = 22.0D;
    public static final int DARK_GOLD_FEATHERS_RETARGET_INTERVAL_TICKS = 10;
    // 羽毛与原有匕首雨下落匕首的接触判定半径（格）
    public static final double DARK_GOLD_FEATHERS_CONVERT_RADIUS = 0.85D;
    // 暗金匕首弹射物：伤害、存续、弱追踪
    public static final double DARK_GOLD_DAGGER_SPEED = 1.35D;
    public static final int DARK_GOLD_DAGGER_LIFETIME_TICKS = 80;
    public static final double DARK_GOLD_DAGGER_DAMAGE = 8.0D;
    public static final double DARK_GOLD_DAGGER_TRACK_TURN_DEGREES = 1.4D;
    public static final double DARK_GOLD_DAGGER_TRACK_MAX_ANGLE = 55.0D;
    public static final double DARK_GOLD_DAGGER_TRACK_RANGE = 24.0D;
    public static final int DARK_GOLD_DAGGER_RETARGET_INTERVAL_TICKS = 6;

    // ===== 第三阶段「鹰首·万目天视」主动技能 =====
    // 冷却与触发：冷却结束后且存在有效敌对目标时自动开始，持续期间不重复启动，不阻塞普通 AI
    public static final int EAGLE_EYE_SKILL_COOLDOWN_TICKS = 400;
    public static final double EAGLE_EYE_SCAN_RANGE = 32.0D;
    public static final int EAGLE_EYE_MAX_TARGETS = 8;
    public static final int EAGLE_EYE_SCAN_INTERVAL_TICKS = 8;
    // 技能时间轴（技能自身刻，从 1 开始）：觉醒 → 三环显现 → 巡狩锁定 → 万目齐射 → 逐环收束
    public static final int EAGLE_EYE_SKILL_TOTAL_TICKS = 150;
    public static final int EAGLE_EYE_SCAN_START_TICK = 44;
    public static final int[] EAGLE_EYE_RING_REVEAL_START = {6, 24, 46};
    public static final int[] EAGLE_EYE_RING_REVEAL_DURATION = {16, 20, 24};
    public static final int EAGLE_EYE_LOCK_TICKS = 14;
    public static final int[] EAGLE_EYE_VOLLEY_TICKS = {80, 92, 104};
    // 每次齐射参与的最大环索引：内环(8) → 内环+中环(20) → 全部三环(36)
    public static final int[] EAGLE_EYE_VOLLEY_MAX_RING = {0, 1, 2};
    public static final int[] EAGLE_EYE_RING_CLOSE_START = {120, 116, 112};
    public static final int[] EAGLE_EYE_RING_CLOSE_DURATION = {26, 24, 26};
    // 眼睛注视与同步：服务端每若干刻同步一次每只眼睛的目标方向（客户端负责插值）
    public static final int EAGLE_EYE_GAZE_SYNC_INTERVAL_TICKS = 3;
    // 鹰眼印记：锁定后施加原版发光，持续期间按间隔刷新但不缩短其他来源更长的发光
    public static final int EAGLE_EYE_MARK_GLOWING_TICKS = 120;
    public static final int EAGLE_EYE_MARK_REFRESH_TICKS = 10;
    // 齐射射线：首束命中伤害、同次齐射每多一束实际命中的附加伤害、方块遮挡检测余量、客户端光束视觉时长
    public static final double EAGLE_EYE_RAY_DAMAGE = 5.0D;
    public static final double EAGLE_EYE_RAY_EXTRA_DAMAGE_PER_HIT = 1.0D;
    public static final double EAGLE_EYE_RAY_RANGE_PADDING = 4.0D;
    public static final int EAGLE_EYE_RAY_VISUAL_TICKS = 7;

    // ===== 三阶段通用智能地面/空中追击系统 =====
    // 空中目标判定：强空中状态（飞行中玩家/飞行生物/无重力）与普通持续离地状态的确认时长
    public static final int FLIGHT_STRONG_AIR_CONFIRM_TICKS = 4;
    public static final int FLIGHT_AIR_CONFIRM_TICKS = 12;
    public static final int FLIGHT_GROUND_CONFIRM_TICKS = 20;
    public static final int FLIGHT_GROUND_FORCE_LAND_TICKS = 40;
    // 地形受阻检测：无有效水平移动、与目标距离长期未缩短的阈值（格/刻），路径检测间隔
    public static final int FLIGHT_STUCK_NO_MOVE_TICKS = 40;
    public static final int FLIGHT_STUCK_NO_PROGRESS_TICKS = 40;
    public static final double FLIGHT_STUCK_MOVE_DISTANCE = 0.6D;
    public static final double FLIGHT_STUCK_PROGRESS_DISTANCE = 0.5D;
    public static final int FLIGHT_STUCK_COLLISION_TICKS = 20;
    public static final int FLIGHT_GROUND_PATH_CHECK_INTERVAL_TICKS = 10;
    // 脱困飞行：最短暂停留空、提前脱困判定、基础持续时间、最大延长时间、再次触发冷却
    public static final int FLIGHT_ESCAPE_MIN_HOLD_TICKS = 40;
    public static final int FLIGHT_ESCAPE_FLIGHT_TICKS = 100;
    public static final int FLIGHT_ESCAPE_MAX_TICKS = 200;
    public static final int FLIGHT_ESCAPE_RETRIGGER_COOLDOWN_TICKS = 60;
    // 三维飞行速度（格/刻）与加速度、降落速度、最低离地高度、脱困爬升余量
    public static final double FLIGHT_AIR_CHASE_SPEED = 0.42D;
    public static final double FLIGHT_ESCAPE_SPEED = 0.34D;
    public static final double FLIGHT_VERTICAL_SPEED = 0.32D;
    public static final double FLIGHT_ACCELERATION = 0.11D;
    public static final double FLIGHT_LANDING_SPEED = 0.20D;
    public static final double FLIGHT_LANDING_HORIZONTAL_SPEED = 0.16D;
    public static final double FLIGHT_MIN_ALTITUDE = 1.2D;
    public static final double FLIGHT_ESCAPE_CLIMB_HEIGHT = 2.5D;
    public static final double FLIGHT_ESCAPE_OBSTACLE_CLEARANCE = 1.6D;
    public static final double FLIGHT_MAX_CLIMB_BOOST = 0.34D;
    public static final int FLIGHT_LANDING_MAX_TICKS = 120;

    // ===== 第三阶段「狮首·神威战吼」主动技能 =====
    // 冷却与触发范围：冷却结束后存在有效敌对目标自动开始；每个阶段重新搜索最近有效敌对目标
    public static final int ROAR_SKILL_COOLDOWN_TICKS = 320;
    public static final int ROAR_SKILL_INITIAL_COOLDOWN_TICKS = 60;
    public static final int ROAR_IDLE_SCAN_INTERVAL_TICKS = 10;
    public static final double ROAR_TRIGGER_RANGE = 24.0D;
    public static final double ROAR_TARGET_SEARCH_RANGE = 36.0D;
    // 状态持续刻数：战吼起手、每次高速冲锋、每次低速蓄力停顿、最终消散
    public static final int ROAR_ROAR_TICKS = 24;
    public static final int ROAR_APPEAR_TICKS = 16;
    public static final int ROAR_CHARGE_TICKS = 22;
    public static final int ROAR_CHARGE_MIN_TICKS = 3;
    public static final int ROAR_CHARGE_COUNT = 3;
    public static final int ROAR_PAUSE_TICKS = 10;
    public static final int ROAR_END_TICKS = 12;
    public static final double ROAR_CHARGE_STOP_DISTANCE = 2.2D;
    public static final int ROAR_TARGET_LOST_ABORT_TICKS = 8;
    // 冲锋移动：远高于常规移速；暂停阶段沿当前朝向低速前移；转向插值系数
    public static final double ROAR_CHARGE_SPEED = 1.05D;
    public static final double ROAR_PAUSE_SPEED = 0.18D;
    public static final double ROAR_CHARGE_TRACKING = 0.22D;
    // 速度-伤害公式：D = base + k * max(0, v - threshold)，v 为实际位移速度（格/刻），上限封顶
    public static final double ROAR_DAMAGE_BASE = 10.0D;
    public static final double ROAR_DAMAGE_SPEED_K = 14.0D;
    public static final double ROAR_DAMAGE_SPEED_THRESHOLD = 0.45D;
    public static final double ROAR_DAMAGE_CAP = 42.0D;
    // 狮首虚影尺寸与位置（模型局部坐标，单位：方块；实体脚底为原点，前方为 -Z）
    public static final double ROAR_LION_CENTER_Y = 2.95D;
    public static final double ROAR_LION_CENTER_Z = -3.05D;
    public static final double ROAR_LION_HALF_WIDTH = 2.85D;
    // 沿途破坏方块：垂直范围围绕狮首中心，最大硬度取原版深板岩（3.0），单刻最多破坏数量
    public static final double ROAR_BLOCK_BREAK_DOWN = 2.0D;
    public static final double ROAR_BLOCK_BREAK_UP = 2.2D;
    public static final int ROAR_BLOCK_BREAK_MAX_PER_TICK = 64;

    // ===== 第三阶段「牛眼·混沌虹蚀」终极主动技能 =====
    public static final int BULL_EYE_SKILL_COOLDOWN_TICKS = 520;
    public static final int BULL_EYE_SKILL_INITIAL_COOLDOWN_TICKS = 100;
    public static final int BULL_EYE_IDLE_SCAN_INTERVAL_TICKS = 10;
    public static final double BULL_EYE_TRIGGER_RANGE = 28.0D;
    public static final double BULL_EYE_TARGET_SEARCH_RANGE = 42.0D;
    // 状态时间轴：睁眼 15 → 蓄力 30 → 持续射击 100（5 秒）→ 收束恢复 20
    public static final int BULL_EYE_EYE_OPEN_TICKS = 15;
    public static final int BULL_EYE_CHARGING_TICKS = 30;
    public static final int BULL_EYE_FIRING_TICKS = 100;
    public static final int BULL_EYE_RECOVERY_TICKS = 20;
    public static final int BULL_EYE_TOTAL_TICKS = BULL_EYE_EYE_OPEN_TICKS + BULL_EYE_CHARGING_TICKS
            + BULL_EYE_FIRING_TICKS + BULL_EYE_RECOVERY_TICKS;
    // 光束参数：长度 48 格、直径 3 格（半径 1.5）
    public static final double BULL_EYE_BEAM_RANGE = 48.0D;
    public static final double BULL_EYE_BEAM_WIDTH = 3.0D;
    public static final double BULL_EYE_BEAM_HALF_WIDTH = BULL_EYE_BEAM_WIDTH * 0.5D;
    public static final int BULL_EYE_DAMAGE_INTERVAL_TICKS = 10;
    public static final double BULL_EYE_BEAM_DAMAGE = 15.0D;
    // 牛眼激光方块破坏：上限为黑曜石硬度 50，每刻累计固定硬度进度；
    // 泥土(0.5)/草方块(0.6) 约 1 刻破坏，黑曜石需持续照射约 63 刻（约 3.2 秒）而非秒破
    public static final double BULL_EYE_BREAK_MAX_HARDNESS = 50.0D;
    public static final double BULL_EYE_BREAK_HARDNESS_PER_TICK = 0.8D;
    public static final double BULL_EYE_BREAK_RADIUS = BULL_EYE_BEAM_HALF_WIDTH - 0.1D;
    public static final int BULL_EYE_BREAK_MAX_BLOCKS_PER_TICK = 64;
    // 射击期间移动：约为常规移速的 30%，只由技能控制器直接推进，不修改属性
    public static final double BULL_EYE_SLOW_MOVE_SPEED = SeraphimPhase3Entity.MOVEMENT_SPEED * 0.30D;
    public static final double BULL_EYE_AIR_VERTICAL_ADJUST_SPEED = 0.06D;
    // 平滑转向：每刻最大转角（度），防止瞬间大角度跳到目标
    public static final double BULL_EYE_MAX_TURN_DEGREES_PER_TICK = 1.1D;
    // 净化后的增益：原版伤害吸收 IV（4×4=16 点）与 20% 吸血，持续时间 = 技能总时长 + 40 刻
    public static final int BULL_EYE_BUFF_EXTRA_TICKS = 40;
    public static final int BULL_EYE_BUFF_DURATION_TICKS = BULL_EYE_TOTAL_TICKS + BULL_EYE_BUFF_EXTRA_TICKS;
    public static final int BULL_EYE_ABSORPTION_AMPLIFIER = 3;
    public static final double BULL_EYE_LIFESTEAL_RATIO = 0.20D;
    public static final double BULL_EYE_LIFESTEAL_HEAL_CAP_PER_INTERVAL = 12.0D;
    // 胸口牛眼在第三阶段模型空间中的真实位置（方块）：bull_head 方块前表面中心 (0,40,-18)px /16
    public static final double BULL_EYE_LOCAL_X = 0.0D;
    public static final double BULL_EYE_LOCAL_Y = 2.5D;
    public static final double BULL_EYE_LOCAL_Z = -1.125D;
    // 客户端屏幕震动：仅由服务器向 32 格内玩家发送低频率脉冲，客户端修改相机角度
    public static final double BULL_EYE_SHAKE_RADIUS = 32.0D;
    public static final double BULL_EYE_SHAKE_NEAR_DISTANCE = 8.0D;
    public static final double BULL_EYE_SHAKE_MID_DISTANCE = 18.0D;
    public static final float BULL_EYE_SHAKE_EYE_OPEN_AMPLITUDE = 0.35F;
    public static final int BULL_EYE_SHAKE_EYE_OPEN_TICKS = 8;
    public static final float BULL_EYE_SHAKE_CHARGE_MIN_AMPLITUDE = 0.12F;
    public static final float BULL_EYE_SHAKE_CHARGE_MAX_AMPLITUDE = 0.65F;
    public static final int BULL_EYE_SHAKE_CHARGE_INTERVAL_TICKS = 6;
    public static final int BULL_EYE_SHAKE_CHARGE_DURATION_TICKS = 8;
    public static final float BULL_EYE_SHAKE_FIRE_BURST_AMPLITUDE = 1.70F;
    public static final int BULL_EYE_SHAKE_FIRE_BURST_TICKS = 10;
    public static final float BULL_EYE_SHAKE_FIRE_SUSTAIN_AMPLITUDE = 0.38F;
    public static final int BULL_EYE_SHAKE_FIRE_INTERVAL_TICKS = 12;
    public static final int BULL_EYE_SHAKE_FIRE_SUSTAIN_TICKS = 12;
    public static final float BULL_EYE_SHAKE_HIT_AMPLITUDE = 0.50F;
    public static final int BULL_EYE_SHAKE_HIT_TICKS = 4;

    private SeraphimStats() {}
}
