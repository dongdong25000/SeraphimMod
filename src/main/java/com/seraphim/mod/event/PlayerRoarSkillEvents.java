package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerRoarCastEntity;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// 玩家「狮面首头颅」技能的服务端生命周期清理：死亡/登出/维度切换/服务器停止时异常中断技能，
// 确保不会残留移动速度加成、碰撞判定或方块破坏状态
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class PlayerRoarSkillEvents {
    private PlayerRoarSkillEvents() {}

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerRoarCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerRoarCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerRoarCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PlayerRoarCastEntity.clearAll();
    }
}
