package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = SeraphimMod.MOD_ID, value = Dist.CLIENT)
public final class SeraphimClientGameEvents {
    private SeraphimClientGameEvents() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        SeraphimBossHud.onClientTick();
        SeraphimBossMusic.onClientTick();
        SolarBlindOverlay.onClientTick();
        BullEyeShakeClient.onClientTick();
        SeraphimFeatherSkillClient.onClientTick();
        PlayerFeatherSkillHud.onClientTick();
        PlayerWingAnimationClient.onClientTick();
    }

    @SubscribeEvent
    public static void onCustomizeBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (SeraphimBossHud.shouldSuppressVanillaBossBar(event.getBossEvent().getName())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        BullEyeShakeClient.applyCameraShake(event);
    }
}
