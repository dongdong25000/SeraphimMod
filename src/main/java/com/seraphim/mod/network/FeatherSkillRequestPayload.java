package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerDarkGoldFeathersSkill;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 客户端 -> 服务端：请求释放「六翼·暗金天羽」；套装与冷却全部由服务端复核
public record FeatherSkillRequestPayload() implements CustomPacketPayload {
    public static final Type<FeatherSkillRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "feather_skill_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FeatherSkillRequestPayload> STREAM_CODEC =
            StreamCodec.unit(new FeatherSkillRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FeatherSkillRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                PlayerDarkGoldFeathersSkill.requestCast(player);
            }
        });
    }
}
