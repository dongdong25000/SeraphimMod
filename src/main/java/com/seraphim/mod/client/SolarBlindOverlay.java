package com.seraphim.mod.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

// 仅客户端：太阳权杖爆炸致盲屏幕遮罩（纯 HUD 渐变绘制，不修改 gamma / FOV / 画面配置）
public final class SolarBlindOverlay {
    private static int totalTicks;
    private static int remainingTicks;
    private static ResourceKey<Level> lastDimension;

    private SolarBlindOverlay() {}

    public static void trigger(int durationTicks) {
        if (durationTicks <= 0) {
            return;
        }
        totalTicks = durationTicks;
        remainingTicks = durationTicks;
    }

    public static void clear() {
        totalTicks = 0;
        remainingTicks = 0;
    }

    public static void onClientTick() {
        Minecraft minecraft = Minecraft.getInstance();
        // 退出、死亡或切换维度时立即清理，避免遮罩残留
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            clear();
            lastDimension = null;
            return;
        }
        ResourceKey<Level> dimension = minecraft.player.level().dimension();
        if (lastDimension != null && !lastDimension.equals(dimension)) {
            clear();
        }
        lastDimension = dimension;
        if (remainingTicks > 0) {
            --remainingTicks;
            if (remainingTicks <= 0) {
                totalTicks = 0;
            }
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (remainingTicks <= 0 || totalTicks <= 0) {
            return;
        }
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        float progress = Mth.clamp((totalTicks - remainingTicks) / (float) totalTicks, 0.0F, 1.0F);

        float expand = Mth.clamp(progress / 0.30F, 0.0F, 1.0F);
        expand = 1.0F - (1.0F - expand) * (1.0F - expand);
        float appear = Mth.clamp(progress / 0.06F, 0.0F, 1.0F);
        float fade = 1.0F - Mth.clamp((progress - 0.25F) / 0.75F, 0.0F, 1.0F);
        float strength = appear * fade;
        if (strength <= 0.004F) {
            return;
        }

        int halfW = Math.round(width * 0.5F * (1.0F - expand));
        int halfH = Math.round(height * 0.5F * (1.0F - expand));
        int x0 = width / 2 - halfW;
        int x1 = width / 2 + halfW;
        int y0 = height / 2 - halfH;
        int y1 = height / 2 + halfH;

        int edgeA = Math.round(240.0F * strength);
        int innerA = Math.round(110.0F * strength);
        int edgeColor = FastColor.ARGB32.color(edgeA, 255, 255, 255);
        int innerColor = FastColor.ARGB32.color(innerA, 255, 255, 255);

        if (y0 > 0) {
            graphics.fillGradient(0, 0, width, y0, edgeColor, innerColor);
            graphics.fillGradient(0, height - y0, width, height, innerColor, edgeColor);
        }
        if (x0 > 0) {
            drawHorizontalGradient(graphics, 0, y0, x0, y1, edgeA, innerA, 24);
        }
        if (x1 < width) {
            drawHorizontalGradient(graphics, x1, y0, width, y1, innerA, edgeA, 24);
        }
        float centerFill = Mth.clamp((expand - 0.5F) / 0.5F, 0.0F, 1.0F);
        int centerA = Math.round(210.0F * strength * centerFill);
        if (centerA > 0 && x1 > x0 && y1 > y0) {
            graphics.fill(x0, y0, x1, y1, FastColor.ARGB32.color(centerA, 255, 255, 255));
        }
    }

    private static void drawHorizontalGradient(GuiGraphics graphics, int left, int top, int right, int bottom,
                                               int leftAlpha, int rightAlpha, int columns) {
        int width = right - left;
        if (width <= 0 || bottom <= top) {
            return;
        }
        int strips = Math.min(columns, width);
        for (int i = 0; i < strips; i++) {
            int sx0 = left + width * i / strips;
            int sx1 = left + width * (i + 1) / strips;
            if (sx1 <= sx0) {
                continue;
            }
            float f = (i + 0.5F) / strips;
            int alpha = Math.round(leftAlpha + (rightAlpha - leftAlpha) * f);
            graphics.fill(sx0, top, sx1, bottom, FastColor.ARGB32.color(alpha, 255, 255, 255));
        }
    }
}
