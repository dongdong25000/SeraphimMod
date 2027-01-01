package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

// 纯几何光晕鲜血匕首：不依赖贴图/模型文件，供投掷匕首、实体化匕首与刀雨弹射物共用
final class BloodDaggerGeometry {
    static final int CORE_COLOR = 0xFFFF5A66;
    static final int EDGE_COLOR = 0xFF9E0F1E;

    private BloodDaggerGeometry() {}

    static void render(PoseStack.Pose pose, VertexConsumer consumer, float scale, float alpha,
                       int coreColor, int edgeColor) {
        int core = withAlpha(coreColor, alpha);
        int edge = withAlpha(edgeColor, alpha);
        // 刀身：XY 与 ZY 两个交叉平面
        quad(consumer, pose, -0.10F, -0.30F, 0.0F, 0.10F, -0.30F, 0.0F,
                0.10F, 0.38F, 0.0F, -0.10F, 0.38F, 0.0F, scale, core);
        quad(consumer, pose, 0.0F, -0.30F, -0.10F, 0.0F, -0.30F, 0.10F,
                0.0F, 0.38F, 0.10F, 0.0F, 0.38F, -0.10F, scale, core);
        // 刀尖
        tri(consumer, pose, -0.10F, 0.38F, 0.0F, 0.10F, 0.38F, 0.0F, 0.0F, 0.66F, 0.0F, scale, core);
        tri(consumer, pose, 0.0F, 0.38F, -0.10F, 0.0F, 0.38F, 0.10F, 0.0F, 0.66F, 0.0F, scale, core);
        // 护手
        quad(consumer, pose, -0.36F, -0.38F, 0.0F, 0.36F, -0.38F, 0.0F,
                0.36F, -0.27F, 0.0F, -0.36F, -0.27F, 0.0F, scale, edge);
        quad(consumer, pose, 0.0F, -0.38F, -0.36F, 0.0F, -0.38F, 0.36F,
                0.0F, -0.27F, 0.36F, 0.0F, -0.27F, -0.36F, scale, edge);
        // 握柄
        quad(consumer, pose, -0.055F, -0.72F, 0.0F, 0.055F, -0.72F, 0.0F,
                0.055F, -0.38F, 0.0F, -0.055F, -0.38F, 0.0F, scale, edge);
        quad(consumer, pose, 0.0F, -0.72F, -0.055F, 0.0F, -0.72F, 0.055F,
                0.0F, -0.38F, 0.055F, 0.0F, -0.38F, -0.055F, scale, edge);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4,
                             float scale, int color) {
        tri(consumer, pose, x1, y1, z1, x2, y2, z2, x3, y3, z3, scale, color);
        tri(consumer, pose, x1, y1, z1, x3, y3, z3, x4, y4, z4, scale, color);
    }

    private static void tri(VertexConsumer consumer, PoseStack.Pose pose,
                            float x1, float y1, float z1, float x2, float y2, float z2,
                            float x3, float y3, float z3, float scale, int color) {
        consumer.addVertex(pose, x1 * scale, y1 * scale, z1 * scale).setColor(color);
        consumer.addVertex(pose, x2 * scale, y2 * scale, z2 * scale).setColor(color);
        consumer.addVertex(pose, x3 * scale, y3 * scale, z3 * scale).setColor(color);
    }

    private static int withAlpha(int argb, float mul) {
        float clamped = Math.max(0.0F, Math.min(1.0F, mul));
        int alpha = Math.round(((argb >>> 24) & 0xFF) * clamped);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
