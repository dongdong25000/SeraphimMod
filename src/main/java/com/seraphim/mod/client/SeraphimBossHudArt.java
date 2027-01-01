package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// 炽天使 BOSS HUD 纯几何绘制层：所有纹章/边框/裂纹均为运行时几何与预编译静态图案缓存，不新增贴图或模型资源
final class SeraphimBossHudArt {
    static final int TRANSITION_INTRO = 1;
    static final int TRANSITION_P1_P2 = 2;
    static final int TRANSITION_P2_P3 = 3;
    static final int HIT_WAVE_TICKS = 20;

    private static final int[] IRIDESCENT = {0x8FE8FF, 0xD7B0FF, 0xFFB6D9, 0xA8FFD8};

    private static final float[] CRACK_DX = {-14F, -9F, -4F, 5F, 10F, 15F, -7F, 8F};
    private static final float[] CRACK_DY = {-2.5F, -4F, -1F, 2F, 4F, 2.5F, 3.5F, -3.5F};
    private static final float[] OUTLINE_X = {0.0F, 1.0F, 0.0F, -1.0F};
    private static final float[] OUTLINE_Y = {-1.0F, 0.0F, 1.0F, 0.0F};

    private SeraphimBossHudArt() {}

    private static final class Theme {
        final int primary;
        final int secondary;
        final int accent;
        final int bright;
        final int dark;
        final int bg;
        final int barLeft;
        final int barRight;
        final int frame;
        final int frameBright;
        final int text;
        final int subText;
        final int emblem;

        Theme(int primary, int secondary, int accent, int bright, int dark, int bg,
              int barLeft, int barRight, int frame, int frameBright,
              int text, int subText, int emblem) {
            this.primary = primary;
            this.secondary = secondary;
            this.accent = accent;
            this.bright = bright;
            this.dark = dark;
            this.bg = bg;
            this.barLeft = barLeft;
            this.barRight = barRight;
            this.frame = frame;
            this.frameBright = frameBright;
            this.text = text;
            this.subText = subText;
            this.emblem = emblem;
        }
    }

    private static final Theme PHASE1_THEME = new Theme(
            0xF4F0E4, 0xD7DCE4, 0xE8D5A3, 0xFFFDF5, 0x6E7480, 0x1B1D24,
            0xFFF8E8, 0xE6CD8F, 0xCED4DE, 0xFFFFFF,
            0xFFF7E4, 0xD8DDE6, 0xE8D9B0);
    private static final Theme PHASE2_THEME = new Theme(
            0xFFD36A, 0x9A6A1E, 0xFFF0C2, 0xFFF8DC, 0x4A3517, 0x1C1408,
            0xFFE08A, 0xB97A1F, 0xD9A542, 0xFFF3C4,
            0xFFE9A8, 0xD8B46A, 0xFFCF5E);
    private static final Theme PHASE3_THEME = new Theme(
            0xB58A3C, 0x2A2116, 0xF0E4C8, 0xFFE7A0, 0x0B0906, 0x0E0B08,
            0x7A5C28, 0x2B2012, 0x8C6A2A, 0xF4D48A,
            0xF6E8C8, 0xC7A45E, 0xC49A4C);

    private static Theme themeFor(int phase) {
        if (phase == 2) {
            return PHASE2_THEME;
        }
        if (phase == 3) {
            return PHASE3_THEME;
        }
        return PHASE1_THEME;
    }

    static int barYFor(int top) {
        return top + 22;
    }

    private static int barHeightFor(int phase) {
        if (phase == 3) {
            return 16;
        }
        return phase == 2 ? 14 : 12;
    }

    // ===== 颜色与基础几何工具 =====

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }

    private static float smooth(float value) {
        float t = clamp01(value);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float easeIn(float value) {
        float t = clamp01(value);
        return t * t;
    }

    private static float easeOut(float value) {
        float t = clamp01(value);
        float inv = 1.0F - t;
        return 1.0F - inv * inv;
    }

    private static float easeInOut(float value) {
        float t = clamp01(value);
        return t < 0.5F ? 2.0F * t * t : 1.0F - 2.0F * (1.0F - t) * (1.0F - t);
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.round(clamp01(alpha) * 255.0F);
        if (a <= 0) {
            return 0;
        }
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int scaleRgb(int rgb, float brightness) {
        float b = brightness < 0.0F ? 0.0F : brightness;
        int r = Math.min(255, Math.round(((rgb >> 16) & 0xFF) * b));
        int g = Math.min(255, Math.round(((rgb >> 8) & 0xFF) * b));
        int bl = Math.min(255, Math.round((rgb & 0xFF) * b));
        return (r << 16) | (g << 8) | bl;
    }

    private static void fillHorizontalGradient(GuiGraphics g, int x, int y, int w, int h,
                                               int leftArgb, int rightArgb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int a1 = (leftArgb >>> 24) & 0xFF;
        int r1 = (leftArgb >> 16) & 0xFF;
        int g1 = (leftArgb >> 8) & 0xFF;
        int b1 = leftArgb & 0xFF;
        int a2 = (rightArgb >>> 24) & 0xFF;
        int r2 = (rightArgb >> 16) & 0xFF;
        int g2 = (rightArgb >> 8) & 0xFF;
        int b2 = rightArgb & 0xFF;
        int step = w > 120 ? 2 : 1;
        for (int i = 0; i < w; i += step) {
            int end = Math.min(w, i + step);
            float t = (i + step * 0.5F) / w;
            int a = Math.round(a1 + (a2 - a1) * t);
            int r = Math.round(r1 + (r2 - r1) * t);
            int gr = Math.round(g1 + (g2 - g1) * t);
            int b = Math.round(b1 + (b2 - b1) * t);
            g.fill(x + i, y, x + end, y + h, (a << 24) | (r << 16) | (gr << 8) | b);
        }
    }

    private static void fillSegment(GuiGraphics g, float x1, float y1, float x2, float y2,
                                    float thickness, int color) {
        if (((color >>> 24) & 0xFF) <= 0) {
            return;
        }
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.05F) {
            return;
        }
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x1, y1, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        int th = Math.max(1, Math.round(thickness));
        int y0 = -(th / 2);
        g.fill(0, y0, Math.max(1, Math.round(len)), y0 + th, color);
        pose.popPose();
    }

    private static void fillRotatedRect(GuiGraphics g, float cx, float cy, float w, float h,
                                        float angleDeg, int color) {
        if (((color >>> 24) & 0xFF) <= 0) {
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(angleDeg));
        int hw = Math.max(1, Math.round(w * 0.5F));
        int hh = Math.max(1, Math.round(h * 0.5F));
        g.fill(-hw, -hh, hw, hh, color);
        pose.popPose();
    }

    private static void fillDiamond(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        if (((color >>> 24) & 0xFF) <= 0 || rx <= 0.0F || ry <= 0.0F) {
            return;
        }
        int icx = Math.round(cx);
        int icy = Math.round(cy);
        int irx = Math.max(1, Math.round(rx));
        int iry = Math.max(1, Math.round(ry));
        for (int dy = -iry; dy <= iry; dy++) {
            float f = 1.0F - Math.abs(dy) / (float) iry;
            int half = Math.round(irx * f);
            g.fill(icx - half, icy + dy, icx + half + 1, icy + dy + 1, color);
        }
    }

    private static void drawCenteredScaledText(GuiGraphics g, Font font, String text, int centerX,
                                               int y, int rgb, float alpha, boolean shadow, float scale) {
        if (text == null || text.isEmpty() || alpha <= 0.02F) {
            return;
        }
        int color = argb(rgb, alpha);
        if ((color >>> 24) <= 3) {
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(centerX, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        g.drawString(font, text, -font.width(text) / 2, 0, color, shadow);
        pose.popPose();
    }

    private static void drawWingPair(GuiGraphics g, int centerX, int width, int barY, int barH,
                                     int phase, Theme theme, float alpha, float brightness) {
        int barX = centerX - width / 2;
        float available = Math.max(0.0F, barX - 4.0F);
        float maxLen = Math.min(phase == 2 ? 44.0F : (phase == 3 ? 38.0F : 36.0F), available);
        if (maxLen < 8.0F) {
            return;
        }
        float scale = maxLen / 38.0F;
        int originY = barY + barH / 2;
        int mainColor = argb(scaleRgb(theme.frame, brightness), alpha);
        int highlightColor = argb(scaleRgb(theme.frameBright, brightness), alpha * 0.78F);
        drawWing(g, barX, originY, -1, scale, mainColor, highlightColor, phase);
        drawWing(g, barX + width, originY, 1, scale, mainColor, highlightColor, phase);
    }

    private static void drawWing(GuiGraphics g, int originX, int originY, int dir, float scale,
                                 int mainColor, int highlightColor, int phase) {
        int feathers = phase == 1 ? 5 : (phase == 2 ? 7 : 6);
        float baseLen = phase == 2 ? 38.0F : (phase == 3 ? 33.0F : 30.0F);
        for (int i = 0; i < feathers; i++) {
            float frac = feathers > 1 ? i / (float) (feathers - 1) : 0.5F;
            float rightAngle = phase == 3 ? (-40.0F + 56.0F * frac) : (-34.0F + 48.0F * frac);
            float angle = dir > 0 ? rightAngle : 180.0F - rightAngle;
            float len = baseLen * scale
                    * (0.58F + 0.42F * (float) Math.sin(Math.PI * (0.15F + 0.7F * frac)));
            float rad = (float) Math.toRadians(angle);
            float ex = originX + (float) Math.cos(rad) * len;
            float ey = originY + (float) Math.sin(rad) * len;
            fillSegment(g, originX, originY, ex, ey,
                    phase == 2 ? 2.2F : (phase == 3 ? 2.3F : 1.7F), mainColor);
            fillSegment(g, originX, originY, originX + (ex - originX) * 0.64F,
                    originY + (ey - originY) * 0.64F, 1.0F, highlightColor);
            if (phase == 2) {
                fillDiamond(g, ex, ey, 1.6F, 1.6F, highlightColor);
            }
        }
    }

    // ===== 主主题渲染 =====

    static void renderTheme(GuiGraphics g, Font font, int centerX, int top, int width,
                            int phase, String title, String healthText,
                            float mainRatio,
                            float alpha, float frameAlpha, float textAlpha,
                            float brightness, float hitFlash, float hitPos, int hitAge,
                            float timeSec) {
        if (alpha <= 0.01F || width <= 4) {
            return;
        }
        Theme theme = themeFor(phase);
        int titleY = top + 1;
        int barY = barYFor(top);
        int barH = barHeightFor(phase);
        int barX = centerX - width / 2;
        int innerX = barX + 3;
        int innerY = barY + 3;
        int innerW = Math.max(2, width - 6);
        int innerH = Math.max(2, barH - 6);

        float globalFrame = clamp01(alpha * frameAlpha);
        float globalText = clamp01(alpha * textAlpha);
        // 受击时短暂增强边框/羽翼亮度
        float borderBrightness = brightness + hitFlash * 0.7F;

        // 两侧羽翼 / 纹饰（置于血条后方）
        drawWingPair(g, centerX, width, barY, barH, phase, theme, globalFrame, borderBrightness);
        if (phase == 3) {
            drawPhase3SideGeometry(g, barX, barY, width, barH, theme, globalFrame, borderBrightness, timeSec);
        }

        // 血条边框、底槽、唯一主血条
        drawBarFrame(g, barX, barY, width, barH, phase, theme, alpha, globalFrame, borderBrightness, timeSec);
        float mainClamped = clamp01(mainRatio);
        int fillW = Math.round(innerW * mainClamped);
        if (fillW > 0) {
            int leftColor = argb(scaleRgb(theme.barLeft, brightness), alpha);
            int rightColor = argb(scaleRgb(theme.barRight, brightness), alpha);
            fillHorizontalGradient(g, innerX, innerY, fillW, innerH, leftColor, rightColor);
            g.fill(innerX, innerY, innerX + fillW, innerY + 1,
                    argb(scaleRgb(theme.frameBright, brightness), alpha * 0.52F));
            g.fill(innerX, innerY + innerH - 1, innerX + fillW, innerY + innerH,
                    argb(scaleRgb(theme.dark, brightness), alpha * 0.42F));
            if (phase == 2 && fillW > 14) {
                float pos = (timeSec * 0.19F) % 1.0F;
                int sx = innerX + Math.round(pos * (fillW - 12));
                int ex = Math.min(innerX + fillW, sx + 14);
                g.fill(sx, innerY + 1, ex, innerY + innerH - 1,
                        argb(theme.frameBright, alpha * 0.16F));
                g.fill(sx + 5, innerY + 1, Math.min(ex, sx + 8), innerY + innerH - 1,
                        argb(theme.bright, alpha * 0.22F));
            }
            if (phase == 3 && fillW > 10) {
                for (int i = 0; i < 3; i++) {
                    float pos = (timeSec * 0.055F + i * 0.31F) % 1.0F;
                    int fx = innerX + Math.round(pos * Math.max(1, fillW - 2));
                    int rgb = IRIDESCENT[(i + (int) (timeSec * 0.8F)) & 3];
                    g.fill(fx, innerY + 1, Math.min(innerX + fillW, fx + 2), innerY + 3,
                            argb(rgb, alpha * 0.52F));
                }
            }
        }

        // 受击反馈
        drawHitEffects(g, phase, theme, barX, barY, width, barH, innerX, innerY, innerW, innerH,
                alpha, brightness, hitFlash, hitPos, hitAge, timeSec);

        // 边框角部装饰
        drawPhaseCorners(g, phase, theme, barX, barY, width, barH, globalFrame, borderBrightness, timeSec);

        // 生命值数字固定在主血条内部正中，最后绘制避免被边框遮挡
        drawBarHealthText(g, font, healthText, centerX, barY, barH, theme, alpha);

        // 顶部装饰线与单行「BOSS 名称 · 阶段名称」同处最上方，装饰宽度随标题文字自适应
        float titleScale = Math.min(1.15F, Math.max(0.74F,
                (width + 110.0F) / Math.max(1, font.width(title))));
        float titleHalf = font.width(title) * titleScale * 0.5F;
        drawLabelOrnament(g, theme, centerX, titleY, titleScale, titleHalf,
                phase, globalFrame, borderBrightness);
        drawCenteredScaledText(g, font, title, centerX, titleY, theme.text, globalText, true, titleScale);
    }

    private static void drawBarHealthText(GuiGraphics g, Font font, String text, int centerX,
                                          int barY, int barH, Theme theme, float alpha) {
        if (text == null || text.isEmpty() || alpha <= 0.02F) {
            return;
        }
        float scale = 0.74F;
        int y = barY + barH / 2 - 3;
        int color = argb(theme.bright, alpha);
        if ((color >>> 24) <= 3) {
            return;
        }
        int outline = argb(0x0B0906, alpha * 0.88F);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(centerX, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        int x = -font.width(text) / 2;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    g.drawString(font, text, x + dx, dy, outline, false);
                }
            }
        }
        g.drawString(font, text, x, 0, color, true);
        pose.popPose();
    }

    private static void drawLabelOrnament(GuiGraphics g, Theme theme, int centerX, int titleY,
                                          float titleScale, float titleHalf,
                                          int phase, float alpha, float brightness) {
        int color = argb(scaleRgb(theme.frame, brightness), alpha * 0.65F);
        int bright = argb(scaleRgb(theme.frameBright, brightness), alpha * 0.8F);
        int y = titleY + Math.round(4.5F * titleScale);
        float inner = titleHalf + 8.0F;
        if (phase == 3) {
            fillSegment(g, centerX - inner - 30, y, centerX - inner, y, 1, color);
            fillSegment(g, centerX + inner, y, centerX + inner + 30, y, 1, color);
            fillDiamond(g, centerX - inner - 32, y, 2.4F, 2.4F, bright);
            fillDiamond(g, centerX + inner + 32, y, 2.4F, 2.4F, bright);
            fillDiamond(g, centerX - inner - 21, y, 1.2F, 1.2F, color);
            fillDiamond(g, centerX + inner + 21, y, 1.2F, 1.2F, color);
        } else if (phase == 2) {
            fillSegment(g, centerX - inner - 28, y, centerX - inner, y, 1.5F, color);
            fillSegment(g, centerX + inner, y, centerX + inner + 28, y, 1.5F, color);
            fillDiamond(g, centerX - inner - 30, y, 2.2F, 2.2F, bright);
            fillDiamond(g, centerX + inner + 30, y, 2.2F, 2.2F, bright);
            fillDiamond(g, centerX - inner - 20, y, 1.2F, 1.2F, color);
            fillDiamond(g, centerX + inner + 20, y, 1.2F, 1.2F, color);
        } else {
            fillSegment(g, centerX - inner - 22, y, centerX - inner, y, 1, color);
            fillSegment(g, centerX + inner, y, centerX + inner + 22, y, 1, color);
            fillDiamond(g, centerX - inner - 23, y, 1.8F, 1.8F, bright);
            fillDiamond(g, centerX + inner + 23, y, 1.8F, 1.8F, bright);
        }
    }

    private static void drawBarFrame(GuiGraphics g, int barX, int barY, int width, int barH,
                                     int phase, Theme theme, float alpha, float frameAlpha,
                                     float brightness, float timeSec) {
        float fa = clamp01(alpha * frameAlpha);
        int frameColor = argb(scaleRgb(theme.frame, brightness), fa);
        int brightColor = argb(scaleRgb(theme.frameBright, brightness), fa);
        int darkColor = argb(scaleRgb(theme.dark, brightness), fa);
        int bgColor = argb(theme.bg, alpha * 0.94F);

        g.fill(barX - 5, barY - 4, barX + width + 5, barY + barH + 4,
                argb(theme.frame, alpha * 0.10F * brightness));

        if (phase == 3) {
            // 黑金复合边框：外黑、金线、暗缝、内金线
            g.fill(barX - 3, barY - 3, barX + width + 3, barY + barH + 3,
                    argb(theme.dark, fa));
            g.fill(barX - 2, barY - 2, barX + width + 2, barY + barH + 2, frameColor);
            g.fill(barX - 1, barY - 1, barX + width + 1, barY + barH + 1,
                    argb(theme.bg, fa * 0.95F));
            g.fill(barX, barY, barX + width, barY + barH, frameColor);
        } else if (phase == 2) {
            g.fill(barX - 2, barY - 2, barX + width + 2, barY + barH + 2, frameColor);
            g.fill(barX - 1, barY - 1, barX + width + 1, barY + barH + 1,
                    argb(scaleRgb(theme.secondary, brightness), fa));
        } else {
            g.fill(barX - 2, barY - 2, barX + width + 2, barY + barH + 2, frameColor);
            g.fill(barX - 1, barY - 1, barX + width + 1, barY + barH + 1,
                    darkColor);
        }

        g.fill(barX + 1, barY + 1, barX + width - 1, barY + barH - 1, darkColor);
        g.fill(barX + 2, barY + 2, barX + width - 2, barY + barH - 2, bgColor);
        // 内衬顶部白金高光
        g.fill(barX + 2, barY + 2, barX + width - 2, barY + 3,
                argb(scaleRgb(theme.frameBright, brightness), alpha * 0.42F));

        if (phase == 2) {
            // 黄金浮雕铆钉
            int step = Math.max(22, width / 8);
            for (int x = barX + step / 2; x < barX + width - 6; x += step) {
                fillDiamond(g, x, barY - 2, 1.8F, 1.8F, brightColor);
                fillDiamond(g, x, barY + barH + 1, 1.8F, 1.8F, brightColor);
            }
        } else if (phase == 3) {
            // 缓慢流动的暗金光效
            int flow = Math.max(22, width / 4);
            int travel = Math.max(1, width - flow - 8);
            for (int i = 0; i < 3; i++) {
                float pos = (timeSec * 0.10F + i / 3.0F) % 1.0F;
                int px = barX + 4 + Math.round(pos * travel);
                int peak = argb(0xFFE7A0, alpha * 0.62F * clamp01(frameAlpha));
                int dim = argb(0xE6C374, alpha * 0.30F * clamp01(frameAlpha));
                g.fill(px, barY - 2, px + flow, barY - 1, dim);
                g.fill(px + flow / 3, barY - 2, px + flow * 2 / 3, barY - 1, peak);
                g.fill(px, barY + barH + 1, px + flow, barY + barH + 2, dim);
                g.fill(px + flow / 3, barY + barH + 1, px + flow * 2 / 3, barY + barH + 2, peak);
            }
        }

        if (phase == 1) {
            // 银白精致内边
            g.fill(barX - 1, barY - 3, barX + width + 1, barY - 2,
                    argb(theme.accent, fa * 0.45F));
            g.fill(barX - 1, barY + barH + 2, barX + width + 1, barY + barH + 3,
                    argb(theme.accent, fa * 0.35F));
        }
    }

    // ===== 受击反馈 =====

    private static void drawHitEffects(GuiGraphics g, int phase, Theme theme,
                                       int barX, int barY, int width, int barH,
                                       int innerX, int innerY, int innerW, int innerH,
                                       float alpha, float brightness,
                                       float hitFlash, float hitPos, int hitAge, float timeSec) {
        if (hitFlash <= 0.01F && hitAge < 0) {
            return;
        }
        int hitX = innerX + Math.round(innerW * clamp01(hitPos));
        int centerY = barY + barH / 2;
        if (phase == 1) {
            if (hitFlash > 0.01F) {
                // 白金色闪光覆盖在血条亮面与受击点
                g.fill(innerX, innerY, innerX + innerW, innerY + innerH,
                        argb(0xFFF6DD, alpha * hitFlash * 0.18F));
                float flare = hitFlash;
                int whiteGold = argb(0xFFFDF2, alpha * flare * 0.9F);
                fillDiamond(g, hitX, centerY, 3.0F + 3.0F * (1.0F - flare),
                        4.0F + 3.0F * (1.0F - flare), whiteGold);
                fillSegment(g, hitX - 9.0F, centerY, hitX + 9.0F, centerY, 1.0F,
                        argb(0xFFE9B8, alpha * flare * 0.65F));
                fillSegment(g, hitX, centerY - 6.0F, hitX, centerY + 6.0F, 1.0F,
                        argb(0xFFF6DD, alpha * flare * 0.7F));
            }
            return;
        }
        if (phase == 2) {
            if (hitAge >= 0) {
                float p = clamp01(hitAge / (float) HIT_WAVE_TICKS);
                float eased = 1.0F - (1.0F - p) * (1.0F - p);
                float fade = 1.0F - p;
                int spread = Math.round(innerW * 0.55F * eased) + 4;
                int lx = Math.max(barX, hitX - spread);
                int rx = Math.min(barX + width, hitX + spread);
                g.fill(lx, barY, rx, barY + barH, argb(0xFFD36A, alpha * fade * 0.16F));
                int edgeColor = argb(0xFFF2C0, alpha * fade * 0.78F);
                g.fill(lx, barY - 2, Math.min(lx + 2, barX + width), barY + barH + 2, edgeColor);
                g.fill(Math.max(rx - 2, barX), barY - 2, rx, barY + barH + 2, edgeColor);
                for (int i = 0; i < 6; i++) {
                    float ang = (float) Math.toRadians(-70.0F + i * 28.0F);
                    float dist = 7.0F + eased * 26.0F;
                    float sx = hitX + (float) Math.cos(ang) * dist;
                    float sy = centerY + (float) Math.sin(ang) * dist * 0.65F;
                    fillDiamond(g, sx, sy, 1.8F, 1.8F, argb(0xFFE08A, alpha * fade * 0.8F));
                }
            }
            if (hitFlash > 0.01F) {
                g.fill(innerX, innerY, innerX + innerW, innerY + innerH,
                        argb(0xFFE9A8, alpha * hitFlash * 0.24F));
                fillDiamond(g, hitX, centerY, 4.5F, 5.0F, argb(0xFFF8DC, alpha * hitFlash * 0.9F));
            }
            return;
        }
        // 第三阶段：暗金裂纹 + 短促虹彩边框闪烁 + 轻微空间错位
        if (hitAge >= 0 && hitAge <= 10) {
            float p = hitAge / 10.0F;
            float fade = 1.0F - p;
            int crackAlphaColor = argb(0xE6C374, alpha * fade * 0.55F);
            int crackDarkColor = argb(0x0B0906, alpha * fade * 0.95F);
            for (int i = 0; i < CRACK_DX.length; i++) {
                float dx = CRACK_DX[i];
                float dy = CRACK_DY[i] * (barH / 16.0F) * 1.5F;
                float x1 = Mth.clamp(hitX + dx * 0.12F, barX + 2.0F, barX + width - 2.0F);
                float y1 = centerY + dy * 0.12F;
                float x2 = Mth.clamp(hitX + dx, barX + 2.0F, barX + width - 2.0F);
                float y2 = Mth.clamp(centerY + dy, barY + 1.0F, barY + barH - 1.0F);
                fillSegment(g, x1, y1, x2, y2, 2.2F, crackAlphaColor);
                fillSegment(g, x1, y1, x2, y2, 1.0F, crackDarkColor);
            }
            int shift = Math.round((float) Math.sin(hitAge * 1.9F) * hitFlash * 1.6F);
            for (int i = 0; i < 3; i++) {
                int rgb = IRIDESCENT[(i + hitAge) & 3];
                int x = Mth.clamp(hitX + (i - 1) * 9 + shift, barX, barX + width - 1);
                g.fill(x, barY - 2, x + 1, barY + barH + 2, argb(rgb, alpha * fade * 0.48F));
            }
        }
        if (hitFlash > 0.01F) {
            for (int i = 0; i < 4; i++) {
                int rgb = IRIDESCENT[(i + (int) (timeSec * 6.0F)) & 3];
                int c = argb(rgb, alpha * hitFlash * 0.64F);
                int seg = Math.max(10, width / 9);
                int x = barX + (i % 2 == 0 ? i * 5 : width - seg - i * 5);
                g.fill(x, barY - 2, x + seg, barY - 1, c);
                g.fill(x, barY + barH + 1, x + seg, barY + barH + 2, c);
            }
        }
    }

    // ===== 各阶段边框角饰与底纹 =====

    private static void drawPhaseCorners(GuiGraphics g, int phase, Theme theme,
                                         int barX, int barY, int width, int barH,
                                         float frameAlpha, float brightness, float timeSec) {
        if (frameAlpha <= 0.01F) {
            return;
        }
        int main = argb(scaleRgb(theme.frame, brightness), frameAlpha);
        int bright = argb(scaleRgb(theme.frameBright, brightness), frameAlpha);
        int left = barX;
        int right = barX + width;
        int top = barY;
        int bottom = barY + barH;
        if (phase == 1) {
            drawBracket(g, left, top, 1, 1, 9, 2, main);
            drawBracket(g, right, top, -1, 1, 9, 2, main);
            drawBracket(g, left, bottom, 1, -1, 9, 2, main);
            drawBracket(g, right, bottom, -1, -1, 9, 2, main);
            fillDiamond(g, left - 2, top - 2, 2.4F, 2.4F, bright);
            fillDiamond(g, right + 2, top - 2, 2.4F, 2.4F, bright);
            fillDiamond(g, left - 2, bottom + 2, 2.4F, 2.4F, bright);
            fillDiamond(g, right + 2, bottom + 2, 2.4F, 2.4F, bright);
        } else if (phase == 2) {
            drawBracket(g, left, top, 1, 1, 13, 3, main);
            drawBracket(g, right, top, -1, 1, 13, 3, main);
            drawBracket(g, left, bottom, 1, -1, 13, 3, main);
            drawBracket(g, right, bottom, -1, -1, 13, 3, main);
            drawCornerRelief(g, left - 3, top - 3, main, bright);
            drawCornerRelief(g, right + 3, top - 3, main, bright);
            drawCornerRelief(g, left - 3, bottom + 3, main, bright);
            drawCornerRelief(g, right + 3, bottom + 3, main, bright);
            // 向外延伸的金色装饰
            fillSegment(g, left - 6, top + barH * 0.5F, left - 26, top + barH * 0.5F, 1.5F, main);
            fillSegment(g, right + 6, top + barH * 0.5F, right + 26, top + barH * 0.5F, 1.5F, main);
            fillDiamond(g, left - 28, top + barH * 0.5F, 2.0F, 2.0F, bright);
            fillDiamond(g, right + 28, top + barH * 0.5F, 2.0F, 2.0F, bright);
        } else {
            // 局部不对称但整体平衡的黑金几何角饰
            drawBracket(g, left, top, 1, 1, 16, 3, main);
            drawBracket(g, right, top, -1, 1, 10, 2, main);
            drawBracket(g, left, bottom, 1, -1, 10, 2, main);
            drawBracket(g, right, bottom, -1, -1, 16, 3, main);
            fillDiamond(g, left - 3, top - 3, 3.2F, 3.2F, main);
            fillDiamond(g, left - 3, top - 3, 1.5F, 1.5F, bright);
            fillDiamond(g, right + 3, top - 3, 2.0F, 2.0F, main);
            fillDiamond(g, left - 3, bottom + 3, 2.0F, 2.0F, main);
            fillDiamond(g, right + 3, bottom + 3, 3.2F, 3.2F, main);
            fillDiamond(g, right + 3, bottom + 3, 1.5F, 1.5F, bright);
            int irid = argb(IRIDESCENT[(int) (timeSec * 1.3F) & 3], frameAlpha * 0.75F);
            fillDiamond(g, left - 9, top - 3, 1.2F, 1.2F, irid);
            fillDiamond(g, right + 9, bottom + 3, 1.2F, 1.2F, irid);
            // 不对称平衡的延伸几何线
            fillSegment(g, left - 8, top - 3, left - 25, top - 3, 1.2F, main);
            fillSegment(g, right + 8, bottom + 3, right + 25, bottom + 3, 1.2F, main);
            fillDiamond(g, left - 27, top - 3, 1.8F, 1.8F, bright);
            fillDiamond(g, right + 27, bottom + 3, 1.8F, 1.8F, bright);
        }
    }

    private static void drawBracket(GuiGraphics g, int x, int y, int dx, int dy, int len,
                                    float thickness, int color) {
        fillSegment(g, x, y, x + dx * len, y, thickness, color);
        fillSegment(g, x, y, x, y + dy * len, thickness, color);
    }

    private static void drawCornerRelief(GuiGraphics g, int x, int y, int main, int bright) {
        fillDiamond(g, x, y, 4.0F, 4.0F, main);
        fillDiamond(g, x, y, 2.2F, 2.2F, argb(0x1C1408, 0.9F));
        fillDiamond(g, x, y, 1.1F, 1.1F, bright);
        fillDiamond(g, x - 7, y, 1.4F, 1.4F, main);
        fillDiamond(g, x, y - 7, 1.4F, 1.4F, main);
    }

    private static void drawPhase3SideGeometry(GuiGraphics g, int barX, int barY, int width,
                                               int barH, Theme theme, float alpha,
                                               float brightness, float timeSec) {
        if (alpha <= 0.01F) {
            return;
        }
        int main = argb(scaleRgb(theme.frame, brightness), alpha * 0.72F);
        int dim = argb(theme.emblem, alpha * 0.45F);
        int y = barY + barH / 2;
        // 左侧：高几何竖纹；右侧：低位折角纹，整体平衡
        fillSegment(g, barX - 4, y - 15, barX - 4, y - 5, 1.2F, main);
        fillSegment(g, barX - 4, y + 5, barX - 4, y + 15, 1.2F, main);
        fillDiamond(g, barX - 4, y - 18, 2.0F, 3.0F, main);
        fillDiamond(g, barX - 9, y - 12, 1.4F, 2.6F, dim);
        fillDiamond(g, barX - 2, y + 18, 1.8F, 2.6F, main);
        int rx = barX + width;
        fillSegment(g, rx + 4, y - 15, rx + 4, y - 5, 1.2F, main);
        fillSegment(g, rx + 4, y + 5, rx + 4, y + 15, 1.2F, main);
        fillDiamond(g, rx + 4, y + 18, 2.0F, 3.0F, main);
        fillDiamond(g, rx + 9, y + 12, 1.4F, 2.6F, dim);
        fillDiamond(g, rx + 2, y - 18, 1.8F, 2.6F, main);
        float pulse = 0.55F + 0.35F * (float) Math.sin(timeSec * 1.8F);
        int irid = argb(IRIDESCENT[(int) (timeSec * 1.1F) & 3], alpha * pulse * 0.6F);
        fillDiamond(g, barX - 4, y, 1.4F, 1.4F, irid);
        fillDiamond(g, rx + 4, y, 1.4F, 1.4F, irid);
    }

    // ===== 阶段过渡动画 =====

    static void renderTransition(GuiGraphics g, Font font, int centerX, int top, int fullWidth,
                                 int oldPhase, String oldTitle, String oldHealthText, float oldMain,
                                 int newPhase, String newTitle, String newHealthText, float newMain,
                                 int type, float t, float hitFlash, float hitPos, int hitAge,
                                 float timeSec) {
        t = clamp01(t);
        if (type == TRANSITION_P1_P2) {
            if (t < 0.36F) {
                float u = clamp01(t / 0.34F);
                float alpha = 1.0F - smooth(u);
                float ws = 1.0F - 0.22F * easeIn(u);
                if (alpha > 0.01F) {
                    renderTheme(g, font, centerX, top, Math.round(fullWidth * ws),
                            oldPhase, oldTitle, oldHealthText, oldMain,
                            alpha, alpha, alpha, 1.0F - 0.25F * u,
                            0.0F, hitPos, -1, timeSec);
                }
            }
            float fx = clamp01((t - 0.10F) / 0.55F);
            if (fx > 0.0F && fx < 1.0F) {
                drawGoldAwakeningFx(g, centerX, top, fullWidth, t, fx, timeSec);
            }
            if (t > 0.26F) {
                float r = clamp01((t - 0.26F) / 0.74F);
                float ws = 0.16F + 0.84F * easeOut(r);
                float alpha = clamp01(r * 1.8F);
                float textA = smooth(clamp01((r - 0.48F) / 0.42F));
                renderTheme(g, font, centerX, top, Math.round(fullWidth * ws),
                        newPhase, newTitle, newHealthText, newMain,
                        alpha, 1.0F, textA, 1.0F,
                        0.0F, hitPos, -1, timeSec);
            }
            if (fx > 0.0F && fx < 1.0F) {
                drawGoldAwakeningParticles(g, centerX, top, fullWidth, t);
            }
            return;
        }
        if (type == TRANSITION_P2_P3) {
            if (t < 0.32F) {
                float u = clamp01(t / 0.30F);
                float alpha = 1.0F - smooth(u);
                float ws = 1.0F - 0.34F * easeIn(u);
                float dim = 1.0F - 0.5F * u;
                if (alpha > 0.01F) {
                    renderTheme(g, font, centerX, top, Math.round(fullWidth * ws),
                            oldPhase, oldTitle, oldHealthText, oldMain,
                            alpha, alpha, alpha, dim,
                            0.0F, hitPos, -1, timeSec);
                }
            }
            float sig = clamp01((t - 0.10F) / 0.45F);
            if (sig > 0.0F && sig < 1.0F) {
                drawDarkGoldSigil(g, centerX, top, fullWidth, t, sig, timeSec);
            }
            if (t > 0.40F) {
                float r = clamp01((t - 0.40F) / 0.60F);
                float ws = 0.10F + 0.90F * easeOut(r);
                float alpha = smooth(clamp01(r / 0.35F));
                float textA = smooth(clamp01((r - 0.50F) / 0.35F));
                renderTheme(g, font, centerX, top, Math.round(fullWidth * ws),
                        newPhase, newTitle, newHealthText, newMain,
                        alpha, 1.0F, textA, 1.0F,
                        0.0F, hitPos, -1, timeSec);
            }
        }
    }

    private static void drawGoldAwakeningFx(GuiGraphics g, int centerX, int top, int fullWidth,
                                            float t, float fx, float timeSec) {
        float intensity = (float) Math.sin(Math.PI * fx);
        if (intensity <= 0.01F) {
            return;
        }
        int cy = barYFor(top) + 8;
        for (int i = 0; i < 14; i++) {
            float ang = (float) Math.toRadians(i * (360.0F / 14.0F) + timeSec * 24.0F);
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            float r0 = 14.0F + fx * 12.0F;
            float r1 = r0 + (20.0F + fx * 46.0F) * ((i % 2 == 0) ? 1.0F : 0.65F);
            fillSegment(g, centerX + cos * r0, cy + sin * r0 * 0.7F,
                    centerX + cos * r1, cy + sin * r1 * 0.7F,
                    i % 2 == 0 ? 1.7F : 1.1F,
                    argb(0xFFE08A, intensity * (i % 2 == 0 ? 0.55F : 0.35F)));
        }
        int spread = Math.round(fullWidth * 0.16F * fx);
        g.fill(centerX - spread, cy - 1, centerX + spread, cy + 1,
                argb(0xFFF3C4, intensity * 0.5F));
    }

    private static void drawGoldAwakeningParticles(GuiGraphics g, int centerX, int top,
                                                   int fullWidth, float t) {
        for (int i = 0; i < 18; i++) {
            float a = ((i * 37 + 11) % 100) / 100.0F;
            float b = ((i * 53 + 29) % 100) / 100.0F;
            float start = 0.10F + a * 0.34F;
            float q = clamp01((t - start) / 0.45F);
            if (q <= 0.0F || q >= 1.0F) {
                continue;
            }
            float alpha = (float) Math.sin(Math.PI * q);
            float x = centerX + (a - 0.5F) * fullWidth * 0.92F;
            float y = barYFor(top) - 4.0F + b * 66.0F - q * 24.0F;
            int color = (i % 3 == 0) ? argb(0xFFF8DC, alpha * 0.85F)
                    : argb(0xFFD36A, alpha * 0.72F);
            fillDiamond(g, x, y, 1.4F + (i % 3) * 0.5F, 1.4F + (i % 3) * 0.5F, color);
            if (i % 4 == 0) {
                fillSegment(g, x - 4.0F, y, x + 4.0F, y, 1.0F, argb(0xFFF3C4, alpha * 0.55F));
            }
        }
    }

    private static void drawDarkGoldSigil(GuiGraphics g, int centerX, int top, int fullWidth,
                                          float t, float sig, float timeSec) {
        float alpha = (float) Math.sin(Math.PI * sig);
        if (alpha <= 0.01F) {
            return;
        }
        int cy = barYFor(top) + 8;
        int main = argb(0xB58A3C, alpha * 0.85F);
        int bright = argb(0xE6C374, alpha * 0.75F);
        float r1 = 24.0F + sig * 18.0F;
        float rot = timeSec * 22.0F + t * 90.0F;
        drawDiamondOutline(g, centerX, cy, r1, r1 * 0.72F, rot, 1.6F, main);
        drawDiamondOutline(g, centerX, cy, r1 * 0.68F, r1 * 0.48F, -rot * 1.3F, 1.2F, bright);
        drawDiamondOutline(g, centerX, cy, r1 * 0.38F, r1 * 0.28F, rot * 0.7F, 1.1F, main);
        float cos = (float) Math.cos(Math.toRadians(rot));
        float sin = (float) Math.sin(Math.toRadians(rot));
        fillDiamond(g, centerX + cos * r1, cy + sin * r1 * 0.72F, 2.0F, 2.0F, bright);
        fillDiamond(g, centerX - cos * r1, cy - sin * r1 * 0.72F, 2.0F, 2.0F, bright);
        int irid = argb(IRIDESCENT[(int) (timeSec * 2.0F) & 3], alpha * 0.7F);
        fillDiamond(g, centerX, cy, 1.8F, 1.8F, irid);
        // 细长几何光线
        fillSegment(g, centerX - 32, cy, centerX - 18, cy, 1.0F, main);
        fillSegment(g, centerX + 18, cy, centerX + 32, cy, 1.0F, main);
        fillSegment(g, centerX, cy - 24, centerX, cy - 15, 1.0F, main);
    }

    private static void drawDiamondOutline(GuiGraphics g, float cx, float cy, float rx, float ry,
                                           float angleDeg, float thickness, int color) {
        float rad = (float) Math.toRadians(angleDeg);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        // 四个顶点（复用静态局部菱形坐标，按 angleDeg 旋转）
        float prevX = 0.0F;
        float prevY = 0.0F;
        for (int i = 0; i <= 4; i++) {
            int idx = i & 3;
            float lx = OUTLINE_X[idx] * rx;
            float ly = OUTLINE_Y[idx] * ry;
            float px = cx + lx * cos - ly * sin;
            float py = cy + lx * sin + ly * cos;
            if (i > 0) {
                fillSegment(g, prevX, prevY, px, py, thickness, color);
            }
            prevX = px;
            prevY = py;
        }
    }

    // ===== 第三阶段死亡演出 =====

    static void renderFinalDeath(GuiGraphics g, Font font, int centerX, int top, int fullWidth,
                                 int phase, String title, String healthText,
                                 float mainRatio,
                                 float p, float hitFlash, float hitPos, int hitAge, float timeSec) {
        float progress = clamp01(p);
        // 血条在前段从两侧向中央收缩，数字/标题先淡出，余下时间由碎裂装饰伴随实体死亡演出直至结束
        float contract = easeOut(clamp01(progress / 0.38F));
        float alpha = 1.0F - smooth(clamp01((progress - 0.58F) / 0.42F));
        float textA = 1.0F - smooth(clamp01(progress / 0.48F));
        float ws = 1.0F - 0.86F * contract;
        int width = Math.max(8, Math.round(fullWidth * ws));
        if (alpha > 0.01F) {
            renderTheme(g, font, centerX, top, width, phase, title, healthText,
                    mainRatio, alpha, alpha, textA, 1.0F,
                    hitFlash, hitPos, hitAge, timeSec);
        }
        drawShatterShards(g, centerX, top, fullWidth, progress);
    }

    private static void drawShatterShards(GuiGraphics g, int centerX, int top, int fullWidth,
                                          float p) {
        float fade = 1.0F - smooth(clamp01((p - 0.35F) / 0.65F));
        if (fade <= 0.01F) {
            return;
        }
        Theme theme = PHASE3_THEME;
        for (int i = 0; i < 26; i++) {
            float fx = ((i * 37) % 101) / 100.0F - 0.5F;
            float fy = ((i * 61) % 53) / 100.0F;
            float dist = 12.0F + p * 74.0F;
            float x = centerX + fx * fullWidth + fx * dist * 1.5F;
            float y = barYFor(top) - 12.0F + fy * 88.0F + (fy - 0.2F) * dist * 1.6F;
            float localAlpha = fade * (0.45F + 0.55F * ((i % 3) / 2.0F));
            int rgb;
            if (i % 5 == 0) {
                rgb = IRIDESCENT[(i / 5) & 3];
            } else if (i % 2 == 0) {
                rgb = scaleRgb(theme.frameBright, 1.0F);
            } else {
                rgb = scaleRgb(theme.emblem, 0.9F);
            }
            float size = 1.6F + (i % 3) * 1.0F;
            fillRotatedRect(g, x, y, size * 1.8F, size, i * 47.0F + p * 190.0F,
                    argb(rgb, localAlpha * 0.85F));
            if (i % 4 == 0) {
                fillDiamond(g, x, y, 1.6F, 1.6F, argb(theme.frameBright, localAlpha * 0.8F));
            }
        }
    }
}
