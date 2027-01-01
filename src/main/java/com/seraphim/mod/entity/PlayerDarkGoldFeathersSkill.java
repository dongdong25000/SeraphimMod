package com.seraphim.mod.entity;

import com.seraphim.mod.network.FeatherSkillStatePayload;
import com.seraphim.mod.network.FeatherWingAnimationPayload;
import com.seraphim.mod.registry.ModAttachments;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 玩家「六翼·暗金天羽」：完全独立的发射控制器，复制第三阶段原始节奏与数值，不调用/不修改 BOSS 的羽毛类
public final class PlayerDarkGoldFeathersSkill {
    // 第三阶段实体高度（ModEntities 中 sized(5.8F, 5.5F)），用于把翼部偏移缩放到玩家体型
    private static final double PHASE3_MODEL_HEIGHT = 5.5D;
    private static final double MIN_PLAYER_SCALE = 0.25D;
    private static final double MAX_PLAYER_SCALE = 0.60D;

    private static final Map<UUID, CastState> ACTIVE_CASTS = new HashMap<>();

    private PlayerDarkGoldFeathersSkill() {}

    public static void requestCast(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) {
            return;
        }
        if (!ModItems.isWearingFullSet(player)) {
            player.displayClientMessage(
                    Component.translatable("message.seraphim.feather_skill.requires_full_set"), true);
            sendState(player, 0);
            return;
        }
        long now = player.serverLevel().getGameTime();
        long cooldownUntil = player.getData(ModAttachments.FEATHER_COOLDOWN_UNTIL);
        if (now < cooldownUntil) {
            sendState(player, (int) Math.min(Integer.MAX_VALUE, cooldownUntil - now));
            return;
        }
        if (ACTIVE_CASTS.containsKey(player.getUUID())) {
            return;
        }
        // 与 BOSS 一致：冷却从施法开始时刻起算
        player.setData(ModAttachments.FEATHER_COOLDOWN_UNTIL,
                now + SeraphimStats.DARK_GOLD_FEATHERS_COOLDOWN_TICKS);
        ACTIVE_CASTS.put(player.getUUID(), new CastState(player.level().dimension()));
        ModSounds.playAt(player.serverLevel(), player, ModSounds.WING_SPREAD, 1.15F, 1.08F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new FeatherWingAnimationPayload(player.getId(), SeraphimStats.DARK_GOLD_FEATHERS_CAST_TICKS));
        sendState(player, SeraphimStats.DARK_GOLD_FEATHERS_COOLDOWN_TICKS);
    }

    public static void onPlayerTick(ServerPlayer player) {
        CastState state = ACTIVE_CASTS.get(player.getUUID());
        if (state == null) {
            return;
        }
        if (player.isRemoved() || !player.isAlive()
                || !player.level().dimension().equals(state.dimension)) {
            ACTIVE_CASTS.remove(player.getUUID());
            return;
        }
        ServerLevel level = player.serverLevel();
        ++state.ticks;
        while (state.nextBatch < SeraphimStats.DARK_GOLD_FEATHERS_BATCH_COUNT
                && state.ticks >= SeraphimStats.DARK_GOLD_FEATHERS_BATCH_FIRST_TICK
                + state.nextBatch * SeraphimStats.DARK_GOLD_FEATHERS_BATCH_INTERVAL_TICKS) {
            fireBatch(level, player, state.nextBatch);
            ++state.nextBatch;
        }
        if (state.ticks >= SeraphimStats.DARK_GOLD_FEATHERS_CAST_TICKS) {
            ACTIVE_CASTS.remove(player.getUUID());
        }
    }

    // 与原 BOSS 完全相同的三批六翼扇形；仅按玩家体型缩放位置偏移，方向角度/数量/速度/伤害不变
    private static void fireBatch(ServerLevel level, Player player, int batchIndex) {
        double scale = Mth.clamp(player.getBbHeight() / PHASE3_MODEL_HEIGHT,
                MIN_PLAYER_SCALE, MAX_PLAYER_SCALE);
        int layers = SeraphimStats.DARK_GOLD_FEATHERS_WING_Y.length;
        int layer = Mth.clamp(batchIndex, 0, layers - 1);
        double layerY = SeraphimStats.DARK_GOLD_FEATHERS_WING_Y[layer] * scale;
        double layerZ = SeraphimStats.DARK_GOLD_FEATHERS_WING_Z[layer] * scale;
        double pitchMin = SeraphimStats.DARK_GOLD_FEATHERS_PITCH_MIN[layer];
        double pitchMax = SeraphimStats.DARK_GOLD_FEATHERS_PITCH_MAX[layer];
        for (int sideIndex = 0; sideIndex < 2; ++sideIndex) {
            double side = sideIndex == 0 ? 1.0D : -1.0D;
            for (int i = 0; i < SeraphimStats.DARK_GOLD_FEATHERS_PER_BATCH_PER_SIDE; ++i) {
                double localX = side * scale * (SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MIN
                        + player.getRandom().nextDouble()
                        * (SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MAX
                        - SeraphimStats.DARK_GOLD_FEATHERS_WING_X_MIN));
                double localY = layerY + (player.getRandom().nextDouble() - 0.5D) * 0.55D * scale;
                double localZ = layerZ + (player.getRandom().nextDouble() - 0.5D) * 0.35D * scale;
                Vec3 spawnPos = localModelToWorld(player, localX, localY, localZ);

                double yawOffset = side * SeraphimStats.DARK_GOLD_FEATHERS_SIDE_FAN_BIAS
                        + (player.getRandom().nextDouble() * 2.0D - 1.0D)
                        * SeraphimStats.DARK_GOLD_FEATHERS_FAN_HALF_ANGLE;
                double pitchOffset = Mth.lerp(player.getRandom().nextDouble(), pitchMin, pitchMax)
                        + (player.getRandom().nextDouble() * 2.0D - 1.0D) * 3.0D;
                float launchYaw = player.getYRot() + (float) yawOffset;
                float launchPitch = Mth.clamp(player.getXRot() + (float) pitchOffset, -80.0F, 80.0F);
                Vec3 direction = Vec3.directionFromRotation(launchPitch, launchYaw);

                PlayerDarkGoldFeatherEntity feather =
                        new PlayerDarkGoldFeatherEntity(level, player, spawnPos, direction);
                if (level.addFreshEntity(feather)) {
                    level.sendParticles(Phase3BreakdownWeaponEntity.DARK_DUST,
                            spawnPos.x, spawnPos.y, spawnPos.z, 1, 0.08D, 0.08D, 0.08D, 0.012D);
                    if ((i & 1) == 0) {
                        level.sendParticles(Phase3BreakdownWeaponEntity.GOLD_DUST,
                                spawnPos.x, spawnPos.y, spawnPos.z, 1, 0.06D, 0.06D, 0.06D, 0.01D);
                    }
                }
            }
        }
    }

    // 与第三阶段模型局部坐标一致：模型 +X 对应世界 -X，模型前方为局部 -Z
    private static Vec3 localModelToWorld(Player player, double localX, double localY, double localZ) {
        double radians = Math.toRadians(player.getYRot());
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        double worldX = -localX * cos + localZ * sin;
        double worldZ = -localX * sin - localZ * cos;
        return new Vec3(player.getX() + worldX, player.getY() + localY, player.getZ() + worldZ);
    }

    public static void syncCooldown(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long cooldownUntil = player.getData(ModAttachments.FEATHER_COOLDOWN_UNTIL);
        int remaining = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, cooldownUntil - now));
        sendState(player, remaining);
    }

    private static void sendState(ServerPlayer player, int remainingTicks) {
        PacketDistributor.sendToPlayer(player,
                new FeatherSkillStatePayload(remainingTicks, SeraphimStats.DARK_GOLD_FEATHERS_COOLDOWN_TICKS));
    }

    public static void cancel(UUID uuid) {
        ACTIVE_CASTS.remove(uuid);
    }

    public static void clear() {
        ACTIVE_CASTS.clear();
    }

    private static final class CastState {
        private final ResourceKey<Level> dimension;
        private int ticks;
        private int nextBatch;

        private CastState(ResourceKey<Level> dimension) {
            this.dimension = dimension;
        }
    }
}
