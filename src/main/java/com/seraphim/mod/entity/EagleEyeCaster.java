package com.seraphim.mod.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// 「鹰首·万目天视」施法者适配：让 BOSS 第三阶段与玩家鹰面头颅共用同一套技能核心逻辑，
// 两者仅在施法者实体、眼轮锚点与目标筛选上不同，其余冷却/扫描/锁定/齐射/伤害/音效/同步逻辑完全一致
public interface EagleEyeCaster {
    // 真实施法者实体：用于范围扫描中心、伤害来源、音效播放与状态效果来源
    Entity entity();

    // 施法者是否仍可维持技能（BOSS：存活且未处于苏醒/死亡/无 AI；玩家：存活且非旁观且未切换维度）
    boolean isValidCaster();

    // 第 eye 只眼睛在当前施法者坐标系下的世界中心
    Vec3 eyeCenterWorld(int eye);

    // 施法者水平朝向（度），用于世界方向转模型局部方向
    float yawDegrees();

    // 技能目标筛选（含施法者自身排除、已死亡/旁观/创造排除与玩家头颅的索敌模式过滤）
    boolean isValidTarget(LivingEntity candidate);

    void setSkillTicks(int ticks);

    void setGaze(String encoded);

    void setRays(String encoded);
}
