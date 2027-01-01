package com.seraphim.mod.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// 三头世界坐标工具：偏移取自 geo 骨骼 head_left / head_center / head_right 的立方体中心（16 像素 = 1 格）
public final class SeraphimHeadPositions {
    public static final int HEAD_LEFT = 0;
    public static final int HEAD_CENTER = 1;
    public static final int HEAD_RIGHT = 2;

    private SeraphimHeadPositions() {}

    public static Vec3 get(Entity entity, int head) {
        double localX;
        double localY;
        switch (head) {
            case HEAD_LEFT -> {
                localX = SeraphimStats.TRI_HEAD_LEFT_OFFSET_X;
                localY = SeraphimStats.TRI_HEAD_SIDE_OFFSET_Y;
            }
            case HEAD_RIGHT -> {
                localX = SeraphimStats.TRI_HEAD_RIGHT_OFFSET_X;
                localY = SeraphimStats.TRI_HEAD_SIDE_OFFSET_Y;
            }
            default -> {
                localX = SeraphimStats.TRI_HEAD_CENTER_OFFSET_X;
                localY = SeraphimStats.TRI_HEAD_CENTER_OFFSET_Y;
            }
        }
        double yaw = Math.toRadians(entity.getYRot());
        // 模型 +X 对应实体左侧：yaw=0（朝 +Z）时世界方向为 +X
        double worldX = entity.getX() + localX * Math.cos(yaw);
        double worldZ = entity.getZ() + localX * Math.sin(yaw);
        return new Vec3(worldX, entity.getY() + localY, worldZ);
    }

    // 胸口黑金眼睛世界坐标：模型正面为 -Z，随实体位置与朝向同步
    public static Vec3 getChestEye(Entity entity) {
        double yaw = Math.toRadians(entity.getYRot());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double forward = SeraphimStats.TRI_HEAD_CHEST_OFFSET_FORWARD;
        return new Vec3(entity.getX() + forwardX * forward,
                entity.getY() + SeraphimStats.TRI_HEAD_CHEST_OFFSET_Y,
                entity.getZ() + forwardZ * forward);
    }
}
