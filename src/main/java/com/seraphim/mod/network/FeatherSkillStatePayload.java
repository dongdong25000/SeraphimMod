package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.PlayerFeatherSkillHud;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：同步「六翼·暗金天羽」剩余冷却与总冷却，供 HUD 显示
public record FeatherSkillStatePayload(int remainingTicks, int totalTicks) implements CustomPacketPayload {
    public static final Type<FeatherSkillStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "feather_skill_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FeatherSkillStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, FeatherSkillStatePayload::remainingTicks,
                    ByteBufCodecs.VAR_INT, FeatherSkillStatePayload::totalTicks,
                    FeatherSkillStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FeatherSkillStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> PlayerFeatherSkillHud.setCooldown(payload.remainingTicks(), payload.totalTicks()));
    }
}
