package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.FeatherSkillRequestPayload;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

// 客户端按键处理：完整四件套时发送技能请求；服务端仍会再次校验套装与冷却
public final class SeraphimFeatherSkillClient {
    private SeraphimFeatherSkillClient() {}

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        while (SeraphimClientEvents.FEATHER_SKILL.consumeClick()) {
            if (mc.player == null || mc.screen != null) {
                continue;
            }
            LocalPlayer player = mc.player;
            if (!ModItems.isWearingFullSet(player)) {
                player.displayClientMessage(
                        Component.translatable("message.seraphim.feather_skill.requires_full_set"), true);
                continue;
            }
            PacketDistributor.sendToServer(new FeatherSkillRequestPayload());
        }
    }
}
