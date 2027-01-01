package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.PlayerWingAnimationClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：同步玩家是否处于「四件套飞行」状态，用于持续显示/隐藏翅膀
public record PlayerWingsStatePayload(int entityId, boolean active) implements CustomPacketPayload {
    public static final Type<PlayerWingsStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "player_wings_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerWingsStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, PlayerWingsStatePayload::entityId,
                    ByteBufCodecs.BOOL, PlayerWingsStatePayload::active,
                    PlayerWingsStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PlayerWingsStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> PlayerWingAnimationClient.setPersistent(payload.entityId(), payload.active()));
    }
}
