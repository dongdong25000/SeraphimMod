package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.BullEyeSkillSupport;
import com.seraphim.mod.entity.PlayerBullEyeCastEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// 玩家「牛面头颅」技能服务端生命周期清理与剩余吸血窗口内的近战吸血结算
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class PlayerBullEyeSkillEvents {
    private PlayerBullEyeSkillEvents() {}

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerBullEyeCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerBullEyeCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PlayerBullEyeCastEntity.abortPlayer(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PlayerBullEyeCastEntity.clearAll();
    }

    // 吸血窗口内（含 100 刻射击结束后的剩余时间）玩家近战实际伤害同样触发 20% 吸血；
    // 激光伤害已由光束结算直接吸血，这里排除同伤害类型避免双算
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel)) {
            return;
        }
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim == player) {
            return;
        }
        if (event.getSource().is(BullEyeSkillSupport.BULL_EYE_DAMAGE_TYPE)) {
            return;
        }
        PlayerBullEyeCastEntity.healPlayerFromLifesteal(player, event.getNewDamage());
    }
}
