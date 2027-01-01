package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.RecallCoreDaggerPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// 客户端：双手空手右键空气时请求召回核心匕首；服务端负责所有权与状态校验
@EventBusSubscriber(modid = SeraphimMod.MOD_ID, value = Dist.CLIENT)
public final class PlayerCoreDaggerClientEvents {
    private PlayerCoreDaggerClientEvents() {}

    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        Player player = event.getEntity();
        if (player == null || !player.level().isClientSide()) {
            return;
        }
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return;
        }
        PacketDistributor.sendToServer(new RecallCoreDaggerPayload());
    }
}
