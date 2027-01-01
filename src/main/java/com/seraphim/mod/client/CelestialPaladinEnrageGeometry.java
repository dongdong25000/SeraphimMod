package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

// 天体圣骑士狂暴纯代码几何：头部骨骼空间的金色眼芒，以及世界空间的暗金拖尾光带
final class CelestialPaladinEnrageGeometry {
    // GeckoLib 骨骼层 poseStack 位于模型局部空间（原始像素坐标 /16，不减去骨骼枢轴）：
    // 头部 head 枢轴为 (0,30,0)，面部眼窝面甲位于 y33.2..34.9、前表面 z=-5.34，眼芒置于面甲正前方
    private static final float EYE_X = 1.19F / 16.0F;
    private static final float EYE_Y = 34.05F / 16.0F;
    private static final float EYE_Z = -5.55F / 16.0F;

    private static final int OUTER_GLOW = 0xFFFFB93C;
    private static final int MID_GLOW = 0xFFFFD76A;
    private static final int CORE_GLOW = 0xFFFFF4C8;
    private static final int WHITE_GLOW = 0xFFFFFFF0;

    record TrailPoint(double x, double y, double z, float time) {}

    private CelestialPaladinEnrageGeometry() {}

    static void renderEyes(PoseStack.Pose pose, VertexConsumer consumer, float timeSec, float energy) {
        float pulse = 0.82F + 0.18F * Mth.sin(timeSec * 7.5F);
        float flicker = 0.90F + 0.10F * Mth.sin(timeSec * 17.0F + 1.3F);
        float intensity = Mth.clamp(energy * pulse * flicker, 0.0F, 1.25F);
        for (int side = -1; side <= 1; side += 2) {
            float cx = side * EYE_X;
            float cy = EYE_Y;
            float cz = EYE_Z;
            // 眼缝：外眼角上挑、内眼角下压，形成威严的怒目形状
            float outerX = cx + side * 0.082F;
            float outerY = cy + 0.024F;
            eyeSlit(consumer, pose, cx, cy, cz, side, 0.082F, 0.050F, 0.022F, argb(70.0F * intensity, OUTER_GLOW));
            eyeSlit(consumer, pose, cx, cy, cz - 0.002F, side, 0.070F, 0.032F, 0.022F, argb(135.0F * intensity, MID_GLOW));
            eyeSlit(consumer, pose, cx, cy, cz - 0.004F, side, 0.078F, 0.012F, 0.022F, argb(235.0F * intensity, CORE_GLOW));
            // 中心白炽点
            eyeSlit(consumer, pose, cx, cy + 0.002F, cz - 0.006F, side, 0.022F, 0.018F, 0.0F, argb(250.0F * intensity, WHITE_GLOW));

            // 立体交叉片：侧视/斜视也能看到眼芒，而不是只在正面可见
            crossPlane(consumer, pose, cx, cy, cz, 0.060F, 0.024F, 0.075F, argb(95.0F * intensity, MID_GLOW));
            crossPlane(consumer, pose, cx, cy, cz, 0.032F, 0.011F, 0.095F, argb(120.0F * intensity, CORE_GLOW));

            // 向外上方喷薄的金色光焰（随脉冲伸缩）
            float flare = 0.70F + 0.30F * Mth.sin(timeSec * 9.0F + side * 1.7F);
            float tipX = outerX + side * (0.115F + 0.030F * flare);
            float tipY = outerY + 0.075F + 0.035F * flare;
            triangle(consumer, pose, outerX, outerY + 0.022F, cz, outerX, outerY - 0.014F, cz,
                    tipX, tipY, cz, argb(150.0F * intensity * flare, MID_GLOW));
            // 向下拖曳的细焰
            float dropX = outerX - side * 0.018F;
            float dropTipY = outerY - 0.070F - 0.028F * flare;
            triangle(consumer, pose, outerX - 0.016F, outerY - 0.006F, cz, outerX + 0.014F, outerY - 0.018F, cz,
                    dropX, dropTipY, cz, argb(105.0F * intensity * flare, OUTER_GLOW));
            // 竖向星芒
            float star = 0.045F + 0.02F * pulse;
            triangle(consumer, pose, cx - 0.014F, cy, cz, cx + 0.014F, cy, cz,
                    cx - side * 0.006F, cy + star * 1.8F, cz, argb(120.0F * intensity * pulse, MID_GLOW));
            triangle(consumer, pose, cx - 0.014F, cy, cz, cx + 0.014F, cy, cz,
                    cx + side * 0.006F, cy - star * 1.5F, cz, argb(100.0F * intensity * pulse, OUTER_GLOW));
        }
    }

    static void renderTrail(VertexConsumer consumer, PoseStack.Pose pose, List<TrailPoint> points,
                            Vec3 currentPos, float now, float partialTick) {
        if (points.size() < 2) {
            return;
        }
        Vec3 camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // 三层高度叠加成有体积的金色尾流：腿部、躯干、羽翼下缘
        float[] heights = {0.72F, 1.48F, 2.22F};
        float[] outerWidths = {0.30F, 0.44F, 0.36F};
        float[] outerAlphas = {105.0F, 155.0F, 120.0F};
        for (int layer = 0; layer < heights.length; layer++) {
            float yOff = heights[layer];
            float baseWidth = outerWidths[layer];
            float baseAlpha = outerAlphas[layer];
            for (int i = 0; i < points.size() - 1; i++) {
                TrailPoint a = points.get(i);
                TrailPoint b = points.get(i + 1);
                float fadeA = Mth.clamp(1.0F - (now - a.time()) / 10.0F, 0.0F, 1.0F);
                float fadeB = Mth.clamp(1.0F - (now - b.time()) / 10.0F, 0.0F, 1.0F);
                if (fadeA <= 0.01F && fadeB <= 0.01F) {
                    continue;
                }
                Vec3 pa = new Vec3(a.x(), a.y() + yOff, a.z()).subtract(currentPos);
                Vec3 pb = new Vec3(b.x(), b.y() + yOff, b.z()).subtract(currentPos);
                Vec3 dir = pb.subtract(pa);
                if (dir.lengthSqr() < 1.0E-8D) {
                    continue;
                }
                Vec3 worldA = currentPos.add(pa);
                Vec3 worldB = currentPos.add(pb);
                Vec3 toCamera = camera.subtract(worldA.add(worldB).scale(0.5D));
                Vec3 side = dir.cross(toCamera);
                if (side.lengthSqr() < 1.0E-8D) {
                    side = dir.cross(new Vec3(0.0D, 0.0D, 1.0D));
                }
                if (side.lengthSqr() < 1.0E-8D) {
                    continue;
                }
                side = side.normalize();
                float wa = baseWidth * (0.20F + 0.80F * fadeA);
                float wb = baseWidth * (0.20F + 0.80F * fadeB);
                int outerA = argb(baseAlpha * fadeA, OUTER_GLOW);
                int outerB = argb(baseAlpha * fadeB, OUTER_GLOW);
                ribbonQuad(consumer, pose, pa, pb, side, wa, wb, outerA, outerB);

                float ca = wa * 0.42F;
                float cb = wb * 0.42F;
                int innerA = argb(baseAlpha * fadeA * 1.35F, CORE_GLOW);
                int innerB = argb(baseAlpha * fadeB * 1.35F, CORE_GLOW);
                ribbonQuad(consumer, pose, pa, pb, side, ca, cb, innerA, innerB);

                // 中心白热丝
                float ha = wa * 0.16F;
                float hb = wb * 0.16F;
                int hotA = argb(baseAlpha * fadeA * 1.5F, WHITE_GLOW);
                int hotB = argb(baseAlpha * fadeB * 1.5F, WHITE_GLOW);
                ribbonQuad(consumer, pose, pa, pb, side, ha, hb, hotA, hotB);
            }
        }
    }

    private static void ribbonQuad(VertexConsumer consumer, PoseStack.Pose pose, Vec3 pa, Vec3 pb, Vec3 side,
                                   float wa, float wb, int ca, int cb) {
        float ax1 = (float) (pa.x + side.x * wa), ay1 = (float) (pa.y + side.y * wa), az1 = (float) (pa.z + side.z * wa);
        float ax2 = (float) (pa.x - side.x * wa), ay2 = (float) (pa.y - side.y * wa), az2 = (float) (pa.z - side.z * wa);
        float bx2 = (float) (pb.x - side.x * wb), by2 = (float) (pb.y - side.y * wb), bz2 = (float) (pb.z - side.z * wb);
        float bx1 = (float) (pb.x + side.x * wb), by1 = (float) (pb.y + side.y * wb), bz1 = (float) (pb.z + side.z * wb);
        // 正反两面各写一次，避免受 RenderType 剔除方向影响
        consumer.addVertex(pose, ax1, ay1, az1).setColor(ca);
        consumer.addVertex(pose, ax2, ay2, az2).setColor(ca);
        consumer.addVertex(pose, bx2, by2, bz2).setColor(cb);
        consumer.addVertex(pose, bx1, by1, bz1).setColor(cb);
        consumer.addVertex(pose, ax1, ay1, az1).setColor(ca);
        consumer.addVertex(pose, bx1, by1, bz1).setColor(cb);
        consumer.addVertex(pose, bx2, by2, bz2).setColor(cb);
        consumer.addVertex(pose, ax2, ay2, az2).setColor(ca);
    }

    // 以眼中心为基准的怒目眼缝：内眼角低、外眼角上挑，沿垂直于眼缝方向展开 halfThick 厚度
    private static void eyeSlit(VertexConsumer consumer, PoseStack.Pose pose, float cx, float cy, float cz,
                                int side, float halfLen, float halfThick, float slant, int color) {
        float x1 = cx - side * halfLen;
        float y1 = cy - slant;
        float x2 = cx + side * halfLen;
        float y2 = cy + slant;
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-5F) {
            return;
        }
        float nx = -dy / len * halfThick;
        float ny = dx / len * halfThick;
        float p1x = x1 + nx, p1y = y1 + ny;
        float p2x = x2 + nx, p2y = y2 + ny;
        float p3x = x2 - nx, p3y = y2 - ny;
        float p4x = x1 - nx, p4y = y1 - ny;
        consumer.addVertex(pose, p1x, p1y, cz).setColor(color);
        consumer.addVertex(pose, p2x, p2y, cz).setColor(color);
        consumer.addVertex(pose, p3x, p3y, cz).setColor(color);
        consumer.addVertex(pose, p4x, p4y, cz).setColor(color);
        consumer.addVertex(pose, p1x, p1y, cz).setColor(color);
        consumer.addVertex(pose, p4x, p4y, cz).setColor(color);
        consumer.addVertex(pose, p3x, p3y, cz).setColor(color);
        consumer.addVertex(pose, p2x, p2y, cz).setColor(color);
    }

    // 围绕 (cx,cy,cz) 的立体交叉片：XY 面 + YZ 面 + XZ 面
    private static void crossPlane(VertexConsumer consumer, PoseStack.Pose pose, float cx, float cy, float cz,
                                   float halfW, float halfH, float depth, int color) {
        // XY 面（朝前）
        consumer.addVertex(pose, cx - halfW, cy - halfH, cz - depth).setColor(color);
        consumer.addVertex(pose, cx + halfW, cy - halfH, cz + depth).setColor(color);
        consumer.addVertex(pose, cx + halfW, cy + halfH, cz + depth).setColor(color);
        consumer.addVertex(pose, cx - halfW, cy + halfH, cz - depth).setColor(color);
        // YZ 面（朝侧面）
        consumer.addVertex(pose, cx, cy - halfH, cz - depth).setColor(color);
        consumer.addVertex(pose, cx, cy - halfH, cz + depth).setColor(color);
        consumer.addVertex(pose, cx, cy + halfH, cz + depth).setColor(color);
        consumer.addVertex(pose, cx, cy + halfH, cz - depth).setColor(color);
        // XZ 面（朝上下）
        consumer.addVertex(pose, cx - halfW, cy, cz - depth).setColor(color);
        consumer.addVertex(pose, cx + halfW, cy, cz - depth).setColor(color);
        consumer.addVertex(pose, cx + halfW, cy, cz + depth).setColor(color);
        consumer.addVertex(pose, cx - halfW, cy, cz + depth).setColor(color);
    }

    private static void triangle(VertexConsumer consumer, PoseStack.Pose pose,
                                 float x1, float y1, float z1, float x2, float y2, float z2,
                                 float x3, float y3, float z3, int color) {
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0) {
                consumer.addVertex(pose, x1, y1, z1).setColor(color);
                consumer.addVertex(pose, x2, y2, z2).setColor(color);
                consumer.addVertex(pose, x3, y3, z3).setColor(color);
            } else {
                consumer.addVertex(pose, x1, y1, z1).setColor(color);
                consumer.addVertex(pose, x3, y3, z3).setColor(color);
                consumer.addVertex(pose, x2, y2, z2).setColor(color);
            }
        }
    }

    private static int argb(float alpha, int rgb) {
        int a = Mth.clamp((int) alpha, 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }
}
