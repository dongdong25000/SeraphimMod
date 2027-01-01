package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.PlayerWingAnimationClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：通知附近客户端为该玩家播放六翼展开/扇动/淡出动画
public record FeatherWingAnimationPayload(int entityId, int durationTicks) implements CustomPacketPayload {
    public static final Type<FeatherWingAnimationPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "feather_wing_animation"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FeatherWingAnimationPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, FeatherWingAnimationPayload::entityId,
                    ByteBufCodecs.VAR_INT, FeatherWingAnimationPayload::durationTicks,
                    FeatherWingAnimationPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FeatherWingAnimationPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> PlayerWingAnimationClient.start(payload.entityId(), payload.durationTicks()));
    }
}
