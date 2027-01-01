package com.seraphim.mod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ViewportEvent;

// 仅客户端：牛眼·混沌虹蚀屏幕震动（只修改相机渲染角度，不移动玩家实体，不写配置）
public final class BullEyeShakeClient {
    private static float amplitude;
    private static float initialAmplitude;
    private static int durationTicks;
    private static int remainingTicks;

    private BullEyeShakeClient() {}

    public static void trigger(float newAmplitude, int newDurationTicks) {
        if (newDurationTicks <= 0 || newAmplitude <= 0.0F) {
            // 服务端可发送空脉冲作为显式停止（技能中断/结束）
            reset();
            return;
        }
        if (newAmplitude >= amplitude * currentEnvelope()) {
            amplitude = newAmplitude;
            initialAmplitude = newAmplitude;
            durationTicks = newDurationTicks;
            remainingTicks = newDurationTicks;
        } else if (newDurationTicks > remainingTicks) {
            remainingTicks = Math.max(remainingTicks, newDurationTicks);
            durationTicks = Math.max(durationTicks, newDurationTicks);
        }
    }

    public static void reset() {
        amplitude = 0.0F;
        initialAmplitude = 0.0F;
        durationTicks = 0;
        remainingTicks = 0;
    }

    public static void onClientTick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            reset();
            return;
        }
        if (remainingTicks > 0) {
            --remainingTicks;
        }
    }

    private static float currentEnvelope() {
        if (remainingTicks <= 0 || durationTicks <= 0) {
            return 0.0F;
        }
        float linear = remainingTicks / (float) durationTicks;
        return linear * linear;
    }

    public static void applyCameraShake(ViewportEvent.ComputeCameraAngles event) {
        float envelope = currentEnvelope();
        if (envelope <= 0.0001F) {
            return;
        }
        float degrees = initialAmplitude * envelope;
        float t = (float) ((System.nanoTime() % 1_000_000_000_000L) / 1_000_000_000.0D);
        float yawOffset = Mth.sin(t * 47.0F) * 0.75F + Mth.sin(t * 83.0F + 1.3F) * 0.25F;
        float pitchOffset = Mth.sin(t * 59.0F + 0.7F) * 0.80F + Mth.sin(t * 97.0F + 2.1F) * 0.20F;
        float rollOffset = Mth.sin(t * 41.0F + 2.4F) * 0.60F;
        event.setYaw(event.getYaw() + yawOffset * degrees);
        event.setPitch(event.getPitch() + pitchOffset * degrees);
        event.setRoll(event.getRoll() + rollOffset * degrees);
    }
}
