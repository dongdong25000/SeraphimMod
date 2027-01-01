package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerDarkGoldFeathersSkill;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 玩家羽毛技能的服务端生命周期：逐刻推进施法、死亡/登出/维度切换取消、登录/重生同步冷却
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class SeraphimFeatherSkillEvents {
    private SeraphimFeatherSkillEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerDarkGoldFeathersSkill.onPlayerTick(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeraphimFlightWingsSync.clear(player.getUUID());
            PlayerDarkGoldFeathersSkill.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeraphimFlightWingsSync.clear(player.getUUID());
            PlayerDarkGoldFeathersSkill.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeraphimFlightWingsSync.clear(player.getUUID());
            PlayerDarkGoldFeathersSkill.cancel(player.getUUID());
            PlayerDarkGoldFeathersSkill.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeraphimFlightWingsSync.clear(player.getUUID());
            PlayerDarkGoldFeathersSkill.cancel(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SeraphimFlightWingsSync.clear(player.getUUID());
            PlayerDarkGoldFeathersSkill.cancel(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SeraphimFlightWingsSync.clearAll();
        PlayerDarkGoldFeathersSkill.clear();
    }
}
