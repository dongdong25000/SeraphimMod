package com.seraphim.mod.client;

import com.seraphim.mod.entity.PlayerRoarCastEntity;
import com.seraphim.mod.entity.SeraphimPhase3RoarSkillController.RoarState;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

// 仅客户端：狮面首头颅技能激活期间屏幕四周一圈金色光晕。
// 剩余时间越少亮度/饱和度越低，最后 FINAL_BLINK_TICKS（3 秒）开始闪烁且越接近结束越快；
// 闪烁周期下限 LOCK_MIN_BLINK_PERIOD_TICKS=10 刻（0.5 秒），防止过快闪烁带来光敏风险。
public final class PlayerRoarScreenOverlay {
    private static final int FINAL_BLINK_TICKS = 60;
    private static final float BLINK_SLOW_PERIOD_TICKS = 20.0F;
    private static final float BLINK_FAST_PERIOD_TICKS = 10.0F;

    private PlayerRoarScreenOverlay() {}

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        PlayerRoarCastEntity active = PlayerRoarCastEntity.findActive(player);
        if (active == null) {
            return;
        }
        RoarState state = active.getRoarState();
        if (state == RoarState.IDLE || state == RoarState.ROAR) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        float timeTicks = player.tickCount + partial;
        float remaining = Mth.clamp(active.getDurationTicksLeft(), 0, PlayerRoarCastEntity.DURATION_TICKS);
        float remainingFraction = remaining / PlayerRoarCastEntity.DURATION_TICKS;
        float strength;
        float colorFraction;
        if (state == RoarState.END) {
            // 结束阶段平滑淡出
            strength = 0.75F * (1.0F - Mth.clamp(active.getRoarStateTicks()
                    / (float) SeraphimStats.ROAR_END_TICKS, 0.0F, 1.0F));
            colorFraction = 0.0F;
        } else {
            colorFraction = remainingFraction;
            // 一开始最亮，随时间推进逐渐变暗；保留轻微呼吸避免完全死板
            strength = Mth.lerp(remainingFraction, 0.52F, 1.0F);
            strength *= 0.94F + 0.06F * Mth.sin(timeTicks * 0.11F);
            if (remaining <= FINAL_BLINK_TICKS && remaining > 0.0F) {
                float urgency = 1.0F - remaining / (float) FINAL_BLINK_TICKS;
                // 闪烁周期由 20 刻（1 秒）逐渐缩短，但绝不低于 10 刻（0.5 秒一次）
                float period = Math.max(BLINK_FAST_PERIOD_TICKS,
                        Mth.lerp(urgency, BLINK_SLOW_PERIOD_TICKS, BLINK_FAST_PERIOD_TICKS));
                float phase = (timeTicks % period) / period;
                float wave = 0.5F + 0.5F * Mth.cos(phase * Mth.TWO_PI);
                // 暗相位保留 30% 强度形成明显闪烁，同时避免长时间全黑影响可读性
                strength *= Mth.lerp(wave, 0.30F, 1.0F);
            }
            if (state.isCharge()) {
                strength = Math.min(1.0F, strength * 1.15F);
            }
        }
        if (strength <= 0.01F) {
            return;
        }

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int verticalBand = Math.max(18, Math.round(height * 0.16F));
        int horizontalBand = Math.max(18, Math.round(width * 0.14F));
        // 起始高饱和亮金 -> 临近结束转为较淡的灰金，配合亮度下降直观体现剩余时间
        int red = Math.round(Mth.lerp(colorFraction, 222.0F, 255.0F));
        int green = Math.round(Mth.lerp(colorFraction, 204.0F, 194.0F));
        int blue = Math.round(Mth.lerp(colorFraction, 154.0F, 58.0F));
        int edgeAlpha = Math.round(108.0F * strength);
        int clear = FastColor.ARGB32.color(0, red, green, blue);
        int edge = FastColor.ARGB32.color(edgeAlpha, red, green, blue);

        graphics.fillGradient(0, 0, width, verticalBand, edge, clear);
        graphics.fillGradient(0, height - verticalBand, width, height, clear, edge);
        drawHorizontalGlow(graphics, 0, 0, horizontalBand, height, edgeAlpha, 0, red, green, blue);
        drawHorizontalGlow(graphics, width - horizontalBand, 0, width, height, 0, edgeAlpha, red, green, blue);
    }

    private static void drawHorizontalGlow(GuiGraphics graphics, int left, int top, int right, int bottom,
                                           int leftAlpha, int rightAlpha, int red, int green, int blue) {
        int width = right - left;
        if (width <= 0 || bottom <= top) {
            return;
        }
        int strips = Math.min(16, width);
        for (int i = 0; i < strips; ++i) {
            int sx0 = left + width * i / strips;
            int sx1 = left + width * (i + 1) / strips;
            if (sx1 <= sx0) {
                continue;
            }
            float f = (i + 0.5F) / strips;
            int alpha = Math.round(leftAlpha + (rightAlpha - leftAlpha) * f);
            graphics.fill(sx0, top, sx1, bottom, FastColor.ARGB32.color(alpha, red, green, blue));
        }
    }
}
