package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.DaggerProjectionEntity;
import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.item.BloodDaggerBadgeItem;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 鲜血匕首徽章：放在物品栏（背包或副手）中即被动生效，只要有一枚处于开启状态就自动周期性召唤匕首雨。
// 每枚徽章的开关独立保存在自身 CUSTOM_DATA 中；同一玩家共享一个 20 刻计时器，计时到点时每枚开启的徽章各召唤一整批
// 第三阶段原始刀雨（数量 20～30/枚），多枚徽章数量叠加；关闭的徽章不参与计数。
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class BloodDaggerBadgeEvents {
    private static final Map<UUID, Integer> RAIN_TIMERS = new HashMap<>();
    // 统计已存活刀雨时使用的扫描范围：刀雨从玩家上方 20 格生成并下落，玩家高速飞行时也可能离开生成点，
    // 以玩家为中心取较大的立方体范围，确保旧刀雨在 100 刻寿命内仍被计入上限
    private static final double ACTIVE_SCAN_RADIUS = 64.0D;

    private BloodDaggerBadgeEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID playerUuid = player.getUUID();
        if (!player.isAlive() || player.isSpectator()) {
            RAIN_TIMERS.remove(playerUuid);
            return;
        }
        int activeBadges = countActiveBadges(player);
        if (activeBadges <= 0) {
            RAIN_TIMERS.remove(playerUuid);
            return;
        }
        int ticks = RAIN_TIMERS.getOrDefault(playerUuid, 0) + 1;
        if (ticks < SeraphimStats.PHASE3_DAGGER_RAIN_INTERVAL_TICKS) {
            RAIN_TIMERS.put(playerUuid, ticks);
            return;
        }
        RAIN_TIMERS.put(playerUuid, 0);
        summonBadgeDaggerRains(player.serverLevel(), player, activeBadges);
    }

    // 统计背包与副手中处于开启状态的徽章数量；每枚徽章堆叠数为 1，但按 getCount() 计入以兼容后续堆叠调整
    private static int countActiveBadges(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        int active = 0;
        for (ItemStack stack : inventory.items) {
            if (stack.is(ModItems.BLOOD_DAGGER_BADGE.get()) && BloodDaggerBadgeItem.isRainEnabled(stack)) {
                active += stack.getCount();
            }
        }
        for (ItemStack stack : inventory.offhand) {
            if (stack.is(ModItems.BLOOD_DAGGER_BADGE.get()) && BloodDaggerBadgeItem.isRainEnabled(stack)) {
                active += stack.getCount();
            }
        }
        return active;
    }

    // 与 SeraphimPhase3Entity.tickPassiveDaggerRain 保持完全一致的单批数量/范围/高度/速度/伤害与实体类型；
    // 每枚开启的徽章各召唤一批，但受单玩家存活刀雨上限约束，达到上限后停止生成本轮的剩余批次
    private static void summonBadgeDaggerRains(ServerLevel level, ServerPlayer player, int activeBadges) {
        int existing = countActiveBadgeProjections(level, player);
        int remainingBudget = SeraphimStats.BADGE_RAIN_MAX_ACTIVE_PER_PLAYER - existing;
        if (remainingBudget <= 0) {
            return;
        }
        int minCount = SeraphimStats.PHASE3_DAGGER_RAIN_MIN_COUNT;
        int maxCount = SeraphimStats.PHASE3_DAGGER_RAIN_MAX_COUNT;
        double halfExtent = SeraphimStats.PHASE3_DAGGER_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int badge = 0; badge < activeBadges && remainingBudget > 0; badge++) {
            int count = minCount + player.getRandom().nextInt(maxCount - minCount + 1);
            for (int i = 0; i < count && remainingBudget > 0; i++) {
                double offsetX = (player.getRandom().nextDouble() * 2.0D - 1.0D) * halfExtent;
                double offsetZ = (player.getRandom().nextDouble() * 2.0D - 1.0D) * halfExtent;
                Vec3 spawnPos = new Vec3(player.getX() + offsetX,
                        player.getY() + SeraphimStats.PHASE3_DAGGER_RAIN_HEIGHT_OFFSET,
                        player.getZ() + offsetZ);
                DaggerProjectionEntity projection = new DaggerProjectionEntity(level, player, spawnPos,
                        new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D), true);
                level.addFreshEntity(projection);
                remainingBudget--;
            }
        }
    }

    // 只统计该玩家自己由徽章生成且尚未消失的刀雨，其他来源（BOSS/核心匕首/普通鲜血匕首刀雨）不占用徽章上限
    private static int countActiveBadgeProjections(ServerLevel level, ServerPlayer player) {
        AABB area = player.getBoundingBox().inflate(ACTIVE_SCAN_RADIUS);
        UUID ownerUuid = player.getUUID();
        return level.getEntitiesOfClass(DaggerProjectionEntity.class, area,
                projection -> projection.isBadgeRain() && projection.isOwnedBy(ownerUuid)).size();
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RAIN_TIMERS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RAIN_TIMERS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            RAIN_TIMERS.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RAIN_TIMERS.clear();
    }
}
