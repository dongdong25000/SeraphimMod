package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.BloodDaggerSkills;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 鲜血匕首：近战命中后触发第二阶段小型匕首雨，并同步剑气冷却
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class BloodDaggerEvents {
    private static final Map<UUID, Long> LAST_RAIN_TICK = new HashMap<>();

    private BloodDaggerEvents() {}

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        if (event.getNewDamage() <= 0.0F) {
            return;
        }
        if (!(event.getSource().getDirectEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getEntity() == player || !(event.getEntity() instanceof LivingEntity target)) {
            return;
        }
        ItemStack main = player.getMainHandItem();
        boolean mainDagger = main.is(ModItems.BLOOD_DAGGER.get());
        boolean offhandDagger = player.getOffhandItem().is(ModItems.BLOOD_DAGGER.get());
        // 主手鲜血匕首，或主手空手且副手鲜血匕首时才判定为“使用鲜血匕首攻击”
        if (!mainDagger && !(main.isEmpty() && offhandDagger)) {
            return;
        }
        long now = level.getGameTime();
        Long lastTick = LAST_RAIN_TICK.get(player.getUUID());
        if (lastTick != null && lastTick == now) {
            return;
        }
        LAST_RAIN_TICK.put(player.getUUID(), now);
        BloodDaggerSkills.summonDaggerRain(level, player, target);
    }

    @SubscribeEvent
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BloodDaggerSkills.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BloodDaggerSkills.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BloodDaggerSkills.syncCooldown(player);
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LAST_RAIN_TICK.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        LAST_RAIN_TICK.clear();
    }
}
