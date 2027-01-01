package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.BullEyeShakeClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：牛眼·混沌虹蚀屏幕震动脉冲（振幅已按距离衰减，持续若干刻后自动衰减归零）
public record BullEyeShakePayload(float amplitude, int durationTicks) implements CustomPacketPayload {
    public static final Type<BullEyeShakePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "bull_eye_shake"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BullEyeShakePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT, BullEyeShakePayload::amplitude,
                    ByteBufCodecs.VAR_INT, BullEyeShakePayload::durationTicks,
                    BullEyeShakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BullEyeShakePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> BullEyeShakeClient.trigger(payload.amplitude, payload.durationTicks));
    }
}
