package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.SolarBlindOverlay;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：通知被太阳权杖爆炸波及的玩家启动白色渐变致盲遮罩
public record SolarBlindPayload(int durationTicks) implements CustomPacketPayload {
    public static final Type<SolarBlindPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "solar_blind"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SolarBlindPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, SolarBlindPayload::durationTicks, SolarBlindPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SolarBlindPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> SolarBlindOverlay.trigger(payload.durationTicks()));
    }
}
