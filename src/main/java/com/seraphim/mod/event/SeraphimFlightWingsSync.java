package com.seraphim.mod.event;

import com.seraphim.mod.network.PlayerWingsStatePayload;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 生存模式四件套飞行翅膀同步：仅在实际飞行且穿戴完整套装时持续显示，状态变化或每 20 刻心跳同步
public final class SeraphimFlightWingsSync {
    private static final Map<UUID, Boolean> LAST_STATE = new HashMap<>();

    private SeraphimFlightWingsSync() {}

    public static void update(ServerPlayer player) {
        boolean active = player.isAlive() && !player.isRemoved()
                && !player.isCreative() && !player.isSpectator()
                && ModItems.isWearingFullSet(player)
                && player.getAbilities().flying;
        Boolean last = LAST_STATE.get(player.getUUID());
        if (last == null || last.booleanValue() != active
                || (active && player.tickCount % 20 == 0)) {
            LAST_STATE.put(player.getUUID(), active);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new PlayerWingsStatePayload(player.getId(), active));
        }
    }

    public static void clear(UUID uuid) {
        LAST_STATE.remove(uuid);
    }

    public static void clearAll() {
        LAST_STATE.clear();
    }
}
