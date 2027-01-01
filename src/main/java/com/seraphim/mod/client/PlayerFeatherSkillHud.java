package com.seraphim.mod.client;

import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

// 客户端冷却 HUD：仅在穿戴完整四件套时显示，服务端数据包同步剩余/总冷却，客户端逐刻平滑递减
public final class PlayerFeatherSkillHud {
    private static int totalTicks = SeraphimStats.DARK_GOLD_FEATHERS_COOLDOWN_TICKS;
    private static int remainingTicks;

    private PlayerFeatherSkillHud() {}

    public static void setCooldown(int remaining, int total) {
        totalTicks = Math.max(1, total);
        remainingTicks = Mth.clamp(remaining, 0, totalTicks);
    }

    public static void onClientTick() {
        if (remainingTicks > 0) {
            --remainingTicks;
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.level == null) {
            return;
        }
        if (!ModItems.isWearingFullSet(mc.player)) {
            return;
        }
        // 只在冷却进行中显示；就绪时完全隐藏
        if (remainingTicks <= 0) {
            return;
        }
        int barWidth = 104;
        int barHeight = 5;
        int x = (graphics.guiWidth() - barWidth) / 2;
        int y = graphics.guiHeight() - 54;
        float ratio = 1.0F - remainingTicks / (float) totalTicks;
        ratio = Mth.clamp(ratio, 0.0F, 1.0F);

        graphics.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xA0000000);
        graphics.fill(x, y, x + barWidth, y + barHeight, 0xFF2A2014);
        graphics.fill(x, y, x + Math.round(barWidth * ratio), y + barHeight, 0xFFD9A63A);
        graphics.fill(x, y, x + Math.round(barWidth * ratio), y + 1, 0xFFFFE6A3);

        Component label = Component.translatable("hud.seraphim.feather_skill.cooldown",
                String.format("%.1f", remainingTicks / 20.0F));
        int textX = x + (barWidth - mc.font.width(label)) / 2;
        graphics.drawString(mc.font, label, textX, y - 11, 0xFFFFF2CC, true);
    }
}
