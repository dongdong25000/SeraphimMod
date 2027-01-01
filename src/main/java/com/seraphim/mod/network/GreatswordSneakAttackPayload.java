package com.seraphim.mod.network;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.CelestialGreatswordSkills;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// 客户端 -> 服务端：请求释放天体圣骑士巨剑「神圣重斩」（潜行+左键）；潜行、手持武器与冷却全部由服务端复核
public record GreatswordSneakAttackPayload() implements CustomPacketPayload {
    public static final Type<GreatswordSneakAttackPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "greatsword_sneak_attack"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GreatswordSneakAttackPayload> STREAM_CODEC =
            StreamCodec.unit(new GreatswordSneakAttackPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GreatswordSneakAttackPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.isShiftKeyDown()) {
                CelestialGreatswordSkills.tryCast(player, CelestialPaladinEntity.SKILL_HEAVY, InteractionHand.MAIN_HAND);
            }
        });
    }
}
