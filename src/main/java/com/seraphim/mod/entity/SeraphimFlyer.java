package com.seraphim.mod.entity;

import net.minecraft.world.entity.LivingEntity;

// 三阶段共用的智能飞行接口：实体通过 SynchedEntityData 同步当前飞行状态，供服务端控制器与客户端动画读取
public interface SeraphimFlyer {
    int getFlightState();

    void setFlightState(int state);

    default boolean isFlightActive() {
        return this.getFlightState() != SeraphimFlightController.STATE_GROUND;
    }

    // 当前是否允许执行飞行/追击状态机（存活、未禁用 AI、未处于阶段锁定/苏醒/死亡演出）
    boolean isFlightAllowed();

    // 是否正在释放会锁定移动的技能（期间飞行状态只悬停等待，不判定卡住）
    boolean isFlightCasting();

    boolean isValidFlightTarget(LivingEntity target);

    double getFlightAttackReach();

    // 技能完全接管移动时同样屏蔽普通寻路（如第三阶段狮首战吼冲锋期间），默认不影响第一/二阶段
    default boolean isMovementLockedBySkill() {
        return false;
    }

    // 飞行水平速度倍率（第三阶段低血量狂暴时提高）
    default double getFlightSpeedMultiplier() {
        return 1.0D;
    }
}
