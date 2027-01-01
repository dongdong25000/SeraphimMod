package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerCoreDaggerManager;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 客户端 -> 服务端：空手右键空气，请求召回自己投掷的核心匕首
public record RecallCoreDaggerPayload() implements CustomPacketPayload {
    public static final Type<RecallCoreDaggerPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "recall_core_dagger"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RecallCoreDaggerPayload> STREAM_CODEC =
            StreamCodec.unit(new RecallCoreDaggerPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(RecallCoreDaggerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                PlayerCoreDaggerManager.requestRecall(player);
            }
        });
    }
}
