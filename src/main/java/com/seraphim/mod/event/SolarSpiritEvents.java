package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerSolarSpiritManager;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// 玩家登录时清理已经到期的太阳精灵唯一性记录；未到期的记录保留以防重复召唤
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class SolarSpiritEvents {
    private SolarSpiritEvents() {}

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerSolarSpiritManager.cleanup(player);
        }
    }
}
