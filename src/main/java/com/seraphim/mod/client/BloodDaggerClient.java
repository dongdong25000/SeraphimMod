package com.seraphim.mod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

// 客户端鲜血剑气冷却状态：服务端同步剩余刻数；被冷却拒绝时给出动作栏提示
public final class BloodDaggerClient {
    private static int remainingTicks;

    private BloodDaggerClient() {}

    public static void setCooldown(int remaining, boolean rejected) {
        remainingTicks = Math.max(0, remaining);
        if (rejected && Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(
                    Component.translatable("message.seraphim.blood_slash.cooldown",
                            String.format("%.1f", remainingTicks / 20.0F)), true);
        }
    }
}
