package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.BloodDaggerClient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：同步鲜血匕首剑气剩余冷却；rejected 表示本次右键因冷却被拒绝
public record BloodSlashStatePayload(int remainingTicks, boolean rejected) implements CustomPacketPayload {
    public static final Type<BloodSlashStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "blood_slash_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, BloodSlashStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, BloodSlashStatePayload::remainingTicks,
                    ByteBufCodecs.BOOL, BloodSlashStatePayload::rejected,
                    BloodSlashStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(BloodSlashStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> BloodDaggerClient.setCooldown(payload.remainingTicks(), payload.rejected()));
    }
}
