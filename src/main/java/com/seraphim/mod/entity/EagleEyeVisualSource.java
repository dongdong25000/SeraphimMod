package com.seraphim.mod.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

// 「鹰首·万目天视」同步视觉数据来源：BOSS 第三阶段实体本身与玩家施法特效实体都实现此接口，
// 复用同一套 EagleEyeGeometry 纯代码几何渲染
public interface EagleEyeVisualSource {
    int getId();

    Level level();

    int getEagleEyeSkillTicks();

    String getEagleEyeGaze();

    String getEagleEyeRays();
}
