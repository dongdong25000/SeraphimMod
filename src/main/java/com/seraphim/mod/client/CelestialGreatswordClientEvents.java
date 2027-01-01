package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.GreatswordSneakAttackPayload;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// 客户端潜行+左键：主手持有天体圣骑士巨剑时拦截该次攻击/挖掘输入并请求服务端释放神圣重斩，避免同时打出普攻或破坏方块
@EventBusSubscriber(modid = SeraphimMod.MOD_ID, value = Dist.CLIENT)
public final class CelestialGreatswordClientEvents {
    private CelestialGreatswordClientEvents() {}

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (!mc.player.isShiftKeyDown()) {
            return;
        }
        if (!mc.player.getMainHandItem().is(ModItems.CELESTIAL_PALADIN_GREATSWORD.get())) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        PacketDistributor.sendToServer(new GreatswordSneakAttackPayload());
    }
}
