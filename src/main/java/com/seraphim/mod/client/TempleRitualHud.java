package com.seraphim.mod.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

// 客户端神殿仪式界面：屏幕中央显示跳过提示，底部居中显示与时间轴同步的台词字幕
public final class TempleRitualHud {
    private static boolean active;
    private static int ticks;
    private static long lastUpdateGameTime;

    private TempleRitualHud() {}

    public static void update(boolean ritualActive, int ritualTicks) {
        active = ritualActive;
        ticks = ritualTicks;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            lastUpdateGameTime = mc.level.getGameTime();
        }
    }

    public static void clear() {
        active = false;
        ticks = 0;
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.font == null) {
            return;
        }
        // 长时间未收到仪式同步（离开神殿范围或服务器中断）时自动清理界面与残留演出音效
        if (mc.level != null && mc.level.getGameTime() - lastUpdateGameTime > 40L) {
            active = false;
            TempleRitualSounds.stopAll();
            return;
        }
        int centerX = graphics.guiWidth() / 2;

        if (ticks < 200) {
            Component hint = Component.translatable("temple.seraphim.ritual.skip_hint");
            int w = mc.font.width(hint);
            int y = graphics.guiHeight() / 2 - 12;
            graphics.fill(centerX - w / 2 - 8, y - 4, centerX + w / 2 + 8, y + 12, 0x66000000);
            graphics.drawCenteredString(mc.font, hint, centerX, y, 0xFFFFF2CC);
        }

        Component line = null;
        if (ticks >= 200 && ticks < 260) {
            line = Component.translatable("temple.seraphim.ritual.line1");
        } else if (ticks >= 260) {
            line = Component.translatable("temple.seraphim.ritual.line2");
        }
        if (line != null) {
            int w = mc.font.width(line);
            int y = graphics.guiHeight() - 78;
            graphics.fill(centerX - w / 2 - 10, y - 5, centerX + w / 2 + 10, y + 13, 0x88000000);
            graphics.drawCenteredString(mc.font, line, centerX, y, 0xFFFFFFFF);
        }
    }
}
