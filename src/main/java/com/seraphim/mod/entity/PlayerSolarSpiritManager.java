package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import com.seraphim.mod.world.SolarSpiritSavedData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 玩家太阳精灵管理：唯一性记录、召唤位置、到期清理与维度切换后的 UUID 更新。
public final class PlayerSolarSpiritManager {
    public static final int SUMMON_COOLDOWN_TICKS = 200;

    private PlayerSolarSpiritManager() {}

    public static boolean summon(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        SolarSpiritSavedData data = SolarSpiritSavedData.get(server);
        SolarSpiritSavedData.Entry existing = data.get(player.getUUID());
        if (existing != null) {
            SolarSpiritEntity active = findActive(player, existing.spiritUuid());
            if (active != null) {
                // 已加载实体以自己的到期时间为准；未到期时绝不重复召唤，也不重置其持续时间
                if (!active.isExpired(now) && active.isAlive() && !active.isRemoved()) {
                    player.displayClientMessage(
                            Component.translatable("message.seraphim.solar_spirit.already_exists"), true);
                    return false;
                }
                active.discard();
                data.remove(player.getUUID(), active.getUUID());
            } else if (existing.expiresAt() > now) {
                // 实体所在区块未加载：记录仍未到期，继续拒绝，避免卸载/重载期间复制
                player.displayClientMessage(
                        Component.translatable("message.seraphim.solar_spirit.already_exists"), true);
                return false;
            } else {
                data.remove(player.getUUID());
            }
        }

        SolarSpiritEntity spirit = new SolarSpiritEntity(ModEntities.SOLAR_SPIRIT.get(), level);
        Vec3 spawnPos = findSpawnPosition(level, player, spirit);
        if (spawnPos == null) {
            spirit.discard();
            player.displayClientMessage(
                    Component.translatable("message.seraphim.solar_spirit.no_space"), true);
            return false;
        }
        spirit.bindPlayerOwner(player);
        spirit.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        spirit.setYRot(player.getYRot());
        spirit.setYHeadRot(player.getYRot());

        // 先写入记录再生成实体，避免服务器在两步之间保存时出现“实体存在但无记录”的漏洞
        data.put(player.getUUID(), spirit.getUUID(), spirit.getExpireGameTime());
        if (!level.addFreshEntity(spirit)) {
            data.remove(player.getUUID(), spirit.getUUID());
            spirit.discard();
            return false;
        }

        ModSounds.playAt(level, spawnPos, ModSounds.SOLAR_CHARGE, 1.0F, 1.2F);
        level.sendParticles(ParticleTypes.END_ROD, spawnPos.x, spawnPos.y + 0.4D, spawnPos.z,
                16, 0.35D, 0.5D, 0.35D, 0.02D);
        level.sendParticles(ParticleTypes.GLOW, spawnPos.x, spawnPos.y + 0.4D, spawnPos.z,
                12, 0.4D, 0.5D, 0.4D, 0.01D);
        player.displayClientMessage(
                Component.translatable("message.seraphim.solar_spirit.summoned"), true);
        return true;
    }

    // 当前实体是否仍是归属于该玩家的唯一有效精灵；用于清理崩溃/旧数据造成的重复实体
    public static boolean isActive(SolarSpiritEntity spirit) {
        UUID ownerUuid = spirit.getOwnerUuid();
        MinecraftServer server = spirit.getServer();
        if (ownerUuid == null || server == null) {
            return false;
        }
        SolarSpiritSavedData.Entry entry = SolarSpiritSavedData.get(server).get(ownerUuid);
        return entry != null && entry.spiritUuid().equals(spirit.getUUID());
    }

    // 在已加载的维度中查找记录对应的玩家精灵；区块未加载时返回 null，由到期记录继续阻止重复召唤
    @Nullable
    public static SolarSpiritEntity findActive(ServerPlayer player, UUID spiritUuid) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(spiritUuid);
            if (entity instanceof SolarSpiritEntity spirit
                    && spirit.isPlayerSummoned()
                    && spirit.isOwnedBy(player.getUUID())
                    && !spirit.isRemoved()) {
                return spirit;
            }
        }
        return null;
    }

    // 实体真正被移除（到期、/kill 等）时清理记录；区块卸载和维度切换不清除
    public static void onSpiritRemoved(SolarSpiritEntity spirit) {
        if (!spirit.isPlayerSummoned()) {
            return;
        }
        UUID ownerUuid = spirit.getOwnerUuid();
        MinecraftServer server = spirit.getServer();
        if (ownerUuid == null || server == null) {
            return;
        }
        SolarSpiritSavedData.get(server).remove(ownerUuid, spirit.getUUID());
    }

    // 跨维度 changeDimension 会生成新 UUID，需要把唯一性记录改绑到新实体
    public static void updateActiveUuid(ServerPlayer player, SolarSpiritEntity spirit) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        SolarSpiritSavedData data = SolarSpiritSavedData.get(server);
        SolarSpiritSavedData.Entry entry = data.get(player.getUUID());
        long expiresAt = entry != null ? entry.expiresAt() : spirit.getExpireGameTime();
        data.put(player.getUUID(), spirit.getUUID(), expiresAt);
    }

    // 登录时清除已到期的旧记录；未到期但实体未加载的记录保留，防止重复召唤
    public static void cleanup(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        SolarSpiritSavedData data = SolarSpiritSavedData.get(server);
        SolarSpiritSavedData.Entry entry = data.get(player.getUUID());
        if (entry != null && entry.expiresAt() <= player.serverLevel().getGameTime()) {
            data.remove(player.getUUID());
        }
    }

    @Nullable
    private static Vec3 findSpawnPosition(ServerLevel level, ServerPlayer player, SolarSpiritEntity spirit) {
        List<Vec3> candidates = new ArrayList<>();
        candidates.add(SolarSpiritEntity.computeHoverAnchor(player));
        double yaw = Math.toRadians(player.getYRot());
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        for (double side : new double[]{2.0D, -2.0D, 1.6D, -1.6D}) {
            for (double forward : new double[]{0.0D, -1.2D}) {
                for (double up : new double[]{1.6D, 2.4D, 3.2D}) {
                    candidates.add(new Vec3(
                            player.getX() + rightX * side + forwardX * forward,
                            player.getY() + up,
                            player.getZ() + rightZ * side + forwardZ * forward));
                }
            }
        }
        candidates.add(player.position().add(0.0D, 3.0D, 0.0D));
        for (Vec3 candidate : candidates) {
            spirit.setPos(candidate.x, candidate.y, candidate.z);
            if (level.noCollision(spirit.getBoundingBox())) {
                return candidate;
            }
        }
        return null;
    }
}
