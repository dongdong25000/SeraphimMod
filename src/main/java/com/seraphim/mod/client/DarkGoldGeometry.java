package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

// 暗金天羽系列纯代码几何：暗金羽毛与暗金匕首共用统一配色与双层三角面片工具，不使用任何模型/贴图文件
final class DarkGoldGeometry {
    static final int DARK_GOLD = 0xFFB07A24;
    static final int DEEP_GOLD = 0xFF76501A;
    static final int SHADOW_GOLD = 0xFF3C2810;
    static final int BRIGHT_GOLD = 0xFFFFC65A;
    static final int WHITE_GOLD = 0xFFFFF2CC;

    private static final float FEATHER_LAYER_Y0[] = {-0.20F, -0.09F, 0.02F, 0.12F};
    private static final float FEATHER_LAYER_Y1[] = {-0.09F, 0.02F, 0.12F, 0.21F};
    private static final float FEATHER_LAYER_OUT_X[] = {0.085F, 0.105F, 0.090F, 0.058F};
    private static final float FEATHER_LAYER_OUT_Y[] = {-0.02F, 0.10F, 0.19F, 0.28F};

    private DarkGoldGeometry() {}

    // ===== 暗金羽毛：中央羽轴 + 左右多层细长三角形羽片 + 亮金边缘 + 尖锐菱形羽尖 =====
    static void renderFeather(PoseStack.Pose pose, VertexConsumer consumer, float alpha) {
        int rachis = withAlpha(DEEP_GOLD, alpha * 0.95F);
        int rachisDark = withAlpha(SHADOW_GOLD, alpha * 0.92F);
        int rachisHi = withAlpha(BRIGHT_GOLD, alpha * 0.62F);
        // 中央羽轴：XY / ZY 交叉细长条
        quad(pose, consumer, -0.012F, -0.25F, 0.0F, 0.012F, -0.25F, 0.0F,
                0.006F, 0.30F, 0.0F, -0.006F, 0.30F, 0.0F, rachis);
        quad(pose, consumer, 0.0F, -0.25F, -0.012F, 0.0F, -0.25F, 0.012F,
                0.0F, 0.30F, 0.012F, 0.0F, 0.30F, -0.012F, rachis);
        // 羽轴亮金高光
        quad(pose, consumer, -0.003F, -0.22F, 0.002F, 0.003F, -0.22F, 0.002F,
                0.002F, 0.27F, 0.002F, -0.002F, 0.27F, 0.002F, rachisHi);
        // 羽根尾部小菱形
        tri(pose, consumer, 0.0F, -0.36F, 0.0F, 0.018F, -0.24F, 0.0F, -0.018F, -0.24F, 0.0F, rachisDark);
        tri(pose, consumer, 0.0F, -0.34F, 0.002F, 0.008F, -0.255F, 0.002F, -0.008F, -0.255F, 0.002F,
                withAlpha(BRIGHT_GOLD, alpha * 0.55F));

        // 左右羽片：每侧四层宽三角 + 暗部内层 + 中间金色层 + 亮金边缘 + 白金光高
        for (int sideIndex = 0; sideIndex < 2; ++sideIndex) {
            float side = sideIndex == 0 ? 1.0F : -1.0F;
            float zOuter = side * 0.012F;
            for (int k = 0; k < 4; ++k) {
                float y0 = FEATHER_LAYER_Y0[k];
                float y1 = FEATHER_LAYER_Y1[k];
                float outX = side * FEATHER_LAYER_OUT_X[k];
                float outY = FEATHER_LAYER_OUT_Y[k];
                int baseColor = withAlpha(((k & 1) == 0) ? DARK_GOLD : DEEP_GOLD, alpha * 0.95F);
                // 主羽片
                tri(pose, consumer,
                        0.0F, y0, 0.0F, baseColor,
                        0.0F, y1, 0.0F, baseColor,
                        outX, outY, zOuter, baseColor);
                // 黑金内层：靠近羽轴的细长三角阴影
                int shadow = withAlpha(SHADOW_GOLD, alpha * 0.70F);
                tri(pose, consumer,
                        0.0F, y0 + 0.012F, 0.001F, shadow,
                        0.0F, y1 - 0.008F, 0.001F, shadow,
                        outX * 0.48F, Mth.lerp(0.52F, y1, outY), zOuter * 0.45F, shadow);
                // 第二层较细的淡金三角，增加羽片层次
                int layerGold = withAlpha(BRIGHT_GOLD, alpha * 0.36F);
                tri(pose, consumer,
                        0.0F, y0 + 0.028F, 0.002F, layerGold,
                        0.0F, y1 - 0.016F, 0.002F, layerGold,
                        outX * 0.76F, outY - 0.016F, zOuter * 0.80F, layerGold);
                // 亮金边缘
                int edge = withAlpha(BRIGHT_GOLD, alpha * 0.92F);
                tri(pose, consumer,
                        0.0F, y1 + 0.004F, 0.003F, edge,
                        outX, outY, zOuter, edge,
                        outX * 0.80F, outY - 0.024F, zOuter * 0.80F, edge);
                // 局部白金光
                if (k >= 1) {
                    int highlight = withAlpha(WHITE_GOLD, alpha * (k == 3 ? 0.78F : 0.55F));
                    tri(pose, consumer,
                            0.0F, y1 - 0.032F, 0.004F, highlight,
                            outX * 0.42F, outY - 0.036F, zOuter * 0.58F, highlight,
                            0.0F, y1 - 0.006F, 0.004F, highlight);
                }
            }
        }

        // 羽尖：明显尖锐的菱形轮廓，暗金填充 + 亮金描边 + 白金光高
        float tipTopY = 0.43F;
        float tipSideY = 0.305F;
        float tipSideX = 0.048F;
        float tipBottomY = 0.19F;
        int tipFill = withAlpha(DARK_GOLD, alpha * 0.82F);
        tri(pose, consumer, 0.0F, tipTopY, 0.003F, tipSideX, tipSideY, 0.003F, 0.0F, tipBottomY, 0.003F, tipFill);
        tri(pose, consumer, 0.0F, tipTopY, 0.003F, 0.0F, tipBottomY, 0.003F, -tipSideX, tipSideY, 0.003F, tipFill);
        int tipEdge = withAlpha(BRIGHT_GOLD, alpha * 0.96F);
        float centerY = 0.305F;
        quad(pose, consumer,
                0.0F, tipTopY, 0.005F,
                tipSideX, tipSideY, 0.005F,
                tipSideX * 0.70F, Mth.lerp(0.30F, tipSideY, centerY), 0.005F,
                0.0F, Mth.lerp(0.30F, tipTopY, centerY) + 0.02F, 0.005F, tipEdge);
        quad(pose, consumer,
                0.0F, tipTopY, 0.005F,
                0.0F, Mth.lerp(0.30F, tipTopY, centerY) + 0.02F, 0.005F,
                -tipSideX * 0.70F, Mth.lerp(0.30F, tipSideY, centerY), 0.005F,
                -tipSideX, tipSideY, 0.005F, tipEdge);
        quad(pose, consumer,
                tipSideX, tipSideY, 0.005F,
                0.0F, tipBottomY, 0.005F,
                0.0F, Mth.lerp(0.70F, tipBottomY, centerY), 0.005F,
                tipSideX * 0.70F, Mth.lerp(0.70F, tipSideY, centerY), 0.005F, tipEdge);
        quad(pose, consumer,
                -tipSideX, tipSideY, 0.005F,
                -tipSideX * 0.70F, Mth.lerp(0.70F, tipSideY, centerY), 0.005F,
                0.0F, Mth.lerp(0.70F, tipBottomY, centerY), 0.005F,
                0.0F, tipBottomY, 0.005F, tipEdge);
        int tipHighlight = withAlpha(WHITE_GOLD, alpha * 0.80F);
        tri(pose, consumer,
                0.0F, 0.412F, 0.007F,
                0.020F, 0.315F, 0.007F,
                -0.020F, 0.315F, 0.007F, tipHighlight);
    }

    // ===== 暗金匕首：细长暗金刀身 + 刀尖 + 两侧亮金刀刃 + 黑金护手 + 尾部握柄与菱形尾锤 =====
    static void renderDagger(PoseStack.Pose pose, VertexConsumer consumer, float alpha) {
        float[] ys = {-0.12F, 0.02F, 0.20F, 0.34F};
        float[] widths = {0.060F, 0.082F, 0.070F, 0.042F};
        float[] depths = {0.018F, 0.024F, 0.021F, 0.014F};
        int[][] ringColors = {
                {DARK_GOLD, DEEP_GOLD, SHADOW_GOLD, DEEP_GOLD},
                {DARK_GOLD, DEEP_GOLD, SHADOW_GOLD, DEEP_GOLD},
                {DARK_GOLD, DEEP_GOLD, SHADOW_GOLD, DEEP_GOLD}
        };
        float[] faceShades = {1.0F, 0.78F, 0.55F, 0.86F};
        for (int i = 0; i < 3; ++i) {
            float yA = ys[i];
            float yB = ys[i + 1];
            float wA = widths[i];
            float wB = widths[i + 1];
            float dA = depths[i];
            float dB = depths[i + 1];
            for (int face = 0; face < 4; ++face) {
                int color = withAlpha(ringColors[i][face], alpha * 0.94F);
                float shade = faceShades[face];
                int colorA = withAlpha(shadeColor(ringColors[i][face], shade), alpha * 0.94F);
                int colorB = withAlpha(shadeColor(ringColors[i][face], shade), alpha * 0.94F);
                float[] pA1 = bladeRingPoint(wA, dA, yA, face);
                float[] pA2 = bladeRingPoint(wA, dA, yA, (face + 1) % 4);
                float[] pB2 = bladeRingPoint(wB, dB, yB, (face + 1) % 4);
                float[] pB1 = bladeRingPoint(wB, dB, yB, face);
                quadGrad(pose, consumer,
                        pA1[0], pA1[1], pA1[2], colorA,
                        pA2[0], pA2[1], pA2[2], colorA,
                        pB2[0], pB2[1], pB2[2], colorB,
                        pB1[0], pB1[1], pB1[2], colorB);
            }
        }
        // 刀尖四面收束
        float tipY = 0.50F;
        float lastY = ys[3];
        float lastW = widths[3];
        float lastD = depths[3];
        int[] tipColors = {
                withAlpha(DARK_GOLD, alpha * 0.96F),
                withAlpha(DEEP_GOLD, alpha * 0.94F),
                withAlpha(SHADOW_GOLD, alpha * 0.94F),
                withAlpha(DEEP_GOLD, alpha * 0.94F)
        };
        for (int face = 0; face < 4; ++face) {
            float[] p1 = bladeRingPoint(lastW, lastD, lastY, face);
            float[] p2 = bladeRingPoint(lastW, lastD, lastY, (face + 1) % 4);
            tri(pose, consumer,
                    p1[0], p1[1], p1[2], tipColors[face],
                    p2[0], p2[1], p2[2], tipColors[face],
                    0.0F, tipY, 0.0F, withAlpha(BRIGHT_GOLD, alpha * 0.92F));
        }
        // 刀尖白金光高
        tri(pose, consumer,
                0.0F, tipY + 0.015F, 0.004F,
                0.016F, 0.415F, 0.004F,
                -0.016F, 0.415F, 0.004F, withAlpha(WHITE_GOLD, alpha * 0.78F));

        // 两侧亮金刀刃
        for (int sideIndex = 0; sideIndex < 2; ++sideIndex) {
            float side = sideIndex == 0 ? 1.0F : -1.0F;
            int edgeColor = withAlpha(BRIGHT_GOLD, alpha * 0.92F);
            int edgeHi = withAlpha(WHITE_GOLD, alpha * 0.62F);
            for (int i = 0; i < 3; ++i) {
                float yA = ys[i];
                float yB = ys[i + 1];
                float outerA = side * (widths[i] + 0.006F);
                float outerB = side * (widths[i + 1] + 0.006F);
                float innerA = side * Math.max(0.004F, widths[i] - 0.013F);
                float innerB = side * Math.max(0.004F, widths[i + 1] - 0.013F);
                quad(pose, consumer,
                        outerA, yA, 0.0F,
                        outerB, yB, 0.0F,
                        innerB, yB, 0.0F,
                        innerA, yA, 0.0F, edgeColor);
                quad(pose, consumer,
                        outerA * 0.955F, yA, 0.002F,
                        outerB * 0.955F, yB, 0.002F,
                        (innerB * 0.55F), yB, 0.002F,
                        (innerA * 0.55F), yA, 0.002F, edgeHi);
            }
            float outerTipX = side * (lastW + 0.006F);
            float innerTipX = side * Math.max(0.004F, lastW - 0.010F);
            tri(pose, consumer,
                    outerTipX, lastY, 0.0F,
                    0.0F, tipY, 0.0F,
                    innerTipX, lastY, 0.0F, edgeColor);
        }

        // 黑金护手（小型横梁 + 两端亮金端帽）
        box(pose, consumer, -0.145F, 0.145F, -0.155F, -0.105F, -0.030F, 0.030F,
                withAlpha(SHADOW_GOLD, alpha * 0.96F));
        box(pose, consumer, -0.152F, -0.135F, -0.160F, -0.100F, -0.034F, 0.034F,
                withAlpha(BRIGHT_GOLD, alpha * 0.78F));
        box(pose, consumer, 0.135F, 0.152F, -0.160F, -0.100F, -0.034F, 0.034F,
                withAlpha(BRIGHT_GOLD, alpha * 0.78F));
        box(pose, consumer, -0.090F, 0.090F, -0.130F, -0.122F, -0.032F, 0.032F,
                withAlpha(DARK_GOLD, alpha * 0.82F));

        // 握柄与金色缠环
        box(pose, consumer, -0.032F, 0.032F, -0.300F, -0.150F, -0.032F, 0.032F,
                withAlpha(DEEP_GOLD, alpha * 0.94F));
        for (int i = 0; i < 3; ++i) {
            float ringY = -0.262F + i * 0.042F;
            box(pose, consumer, -0.036F, 0.036F, ringY, ringY + 0.014F, -0.036F, 0.036F,
                    withAlpha(((i & 1) == 0) ? BRIGHT_GOLD : DARK_GOLD, alpha * 0.72F));
        }

        // 尾部菱形尾锤
        float pommelTopY = -0.300F;
        float pommelMidY = -0.338F;
        float pommelBottomY = -0.382F;
        float pommelRadius = 0.046F;
        float pommelDepth = 0.032F;
        int[] pommelColors = {
                withAlpha(SHADOW_GOLD, alpha * 0.94F),
                withAlpha(DARK_GOLD, alpha * 0.94F),
                withAlpha(SHADOW_GOLD, alpha * 0.94F),
                withAlpha(DARK_GOLD, alpha * 0.94F)
        };
        float[][] ring = {
                {-pommelRadius, 0.0F}, {0.0F, pommelDepth}, {pommelRadius, 0.0F}, {0.0F, -pommelDepth}
        };
        for (int face = 0; face < 4; ++face) {
            float[] a = ring[face];
            float[] b = ring[(face + 1) % 4];
            tri(pose, consumer,
                    0.0F, pommelTopY, 0.0F, withAlpha(DEEP_GOLD, alpha * 0.92F),
                    a[0], pommelMidY, a[1], pommelColors[face],
                    b[0], pommelMidY, b[1], pommelColors[face]);
            tri(pose, consumer,
                    0.0F, pommelBottomY, 0.0F, withAlpha(BRIGHT_GOLD, alpha * 0.76F),
                    b[0], pommelMidY, b[1], pommelColors[face],
                    a[0], pommelMidY, a[1], pommelColors[face]);
        }
    }

    private static float[] bladeRingPoint(float halfWidth, float halfDepth, float y, int index) {
        switch (index & 3) {
            case 0:
                return new float[]{-halfWidth, y, 0.0F};
            case 1:
                return new float[]{0.0F, y, halfDepth};
            case 2:
                return new float[]{halfWidth, y, 0.0F};
            default:
                return new float[]{0.0F, y, -halfDepth};
        }
    }

    private static void box(PoseStack.Pose pose, VertexConsumer consumer,
                            float x1, float x2, float y1, float y2, float z1, float z2, int color) {
        // 前后左右上下六面
        quad(pose, consumer, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, color);
        quad(pose, consumer, x1, y1, z2, x1, y2, z2, x2, y2, z2, x2, y1, z2, color);
        quad(pose, consumer, x1, y1, z1, x1, y2, z1, x1, y2, z2, x1, y1, z2, color);
        quad(pose, consumer, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, color);
        quad(pose, consumer, x1, y1, z1, x1, y1, z2, x2, y1, z2, x2, y1, z1, color);
        quad(pose, consumer, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, color);
    }

    private static int shadeColor(int argb, float shade) {
        int a = (argb >>> 24) & 0xFF;
        int r = Mth.clamp(Math.round(((argb >> 16) & 0xFF) * shade), 0, 255);
        int g = Mth.clamp(Math.round(((argb >> 8) & 0xFF) * shade), 0, 255);
        int b = Mth.clamp(Math.round((argb & 0xFF) * shade), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer consumer,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, int color) {
        tri(pose, consumer, x1, y1, z1, x2, y2, z2, x3, y3, z3, color);
        tri(pose, consumer, x1, y1, z1, x3, y3, z3, x4, y4, z4, color);
    }

    private static void quadGrad(PoseStack.Pose pose, VertexConsumer consumer,
                                 float x1, float y1, float z1, int c1,
                                 float x2, float y2, float z2, int c2,
                                 float x3, float y3, float z3, int c3,
                                 float x4, float y4, float z4, int c4) {
        triGrad(pose, consumer, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
        triGrad(pose, consumer, x1, y1, z1, c1, x3, y3, z3, c3, x4, y4, z4, c4);
    }

    // 双面发射，避免 dragonRays 默认背面剔除导致薄片从一侧观察消失
    private static void tri(PoseStack.Pose pose, VertexConsumer consumer,
                            float x1, float y1, float z1, float x2, float y2, float z2,
                            float x3, float y3, float z3, int color) {
        triGrad(pose, consumer, x1, y1, z1, color, x2, y2, z2, color, x3, y3, z3, color);
    }

    private static void tri(PoseStack.Pose pose, VertexConsumer consumer,
                            float x1, float y1, float z1, int c1,
                            float x2, float y2, float z2, int c2,
                            float x3, float y3, float z3, int c3) {
        triGrad(pose, consumer, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
    }

    private static void triGrad(PoseStack.Pose pose, VertexConsumer consumer,
                                float x1, float y1, float z1, int c1,
                                float x2, float y2, float z2, int c2,
                                float x3, float y3, float z3, int c3) {
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
    }

    private static int withAlpha(int argb, float mul) {
        float clamped = Mth.clamp(mul, 0.0F, 1.0F);
        int alpha = Math.round(((argb >>> 24) & 0xFF) * clamped);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
