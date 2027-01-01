package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.client.TempleRitualHud;
import com.seraphim.mod.client.TempleRitualSounds;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 服务端 -> 客户端：神殿召唤仪式状态同步（跳过提示、字幕时间轴、分阶段演出音效）
public record TempleRitualPayload(boolean active, int ticks, int event, int x, int y, int z)
        implements CustomPacketPayload {
    public static final Type<TempleRitualPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "temple_ritual"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TempleRitualPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, TempleRitualPayload::active,
                    ByteBufCodecs.VAR_INT, TempleRitualPayload::ticks,
                    ByteBufCodecs.VAR_INT, TempleRitualPayload::event,
                    ByteBufCodecs.VAR_INT, TempleRitualPayload::x,
                    ByteBufCodecs.VAR_INT, TempleRitualPayload::y,
                    ByteBufCodecs.VAR_INT, TempleRitualPayload::z,
                    TempleRitualPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TempleRitualPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            TempleRitualHud.update(payload.active(), payload.ticks());
            TempleRitualSounds.handle(payload);
        });
    }
}
