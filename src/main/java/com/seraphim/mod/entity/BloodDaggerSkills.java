package com.seraphim.mod.entity;

import com.seraphim.mod.network.BloodSlashStatePayload;
import com.seraphim.mod.registry.ModAttachments;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// 鲜血匕首技能：右键剑气与普通攻击小型匕首雨；全部由服务端执行
public final class BloodDaggerSkills {
    private BloodDaggerSkills() {}

    public static boolean castBloodSlash(ServerLevel level, ServerPlayer player) {
        long now = level.getGameTime();
        long cooldownUntil = player.getData(ModAttachments.BLOOD_SLASH_COOLDOWN_UNTIL);
        if (now < cooldownUntil) {
            sendState(player, (int) Math.min(Integer.MAX_VALUE, cooldownUntil - now), true);
            return false;
        }
        Vec3 look = player.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0D, look.z);
        if (forward.lengthSqr() < 1.0E-4D) {
            forward = look.multiply(1.0D, 0.0D, 1.0D);
        }
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0.0D, forward.x);
        Vec3 origin = player.getEyePosition()
                .add(forward.scale(SeraphimStats.BLOOD_SLASH_SPAWN_FORWARD))
                .add(right.scale(SeraphimStats.BLOOD_SLASH_SPAWN_RIGHT))
                .add(0.0D, SeraphimStats.BLOOD_SLASH_SPAWN_UP, 0.0D);
        Vec3 direction = look.normalize();
        // 玩家剑气强制使用第二阶段强化形态：3 倍判定/视觉与沿路径破块，与 BOSS 第二阶段一致
        BloodSlashEntity slash = new BloodSlashEntity(level, player, origin, direction,
                SeraphimStats.BLOOD_SLASH_SPEED, true);
        if (!level.addFreshEntity(slash)) {
            slash.discard();
            return false;
        }
        player.setData(ModAttachments.BLOOD_SLASH_COOLDOWN_UNTIL,
                now + SeraphimStats.BLOOD_SLASH_COOLDOWN_TICKS);
        ModSounds.playAt(level, player, ModSounds.BLOOD_RELEASE, 1.0F, 1.0F);
        sendState(player, SeraphimStats.BLOOD_SLASH_COOLDOWN_TICKS, false);
        return true;
    }

    // 与 SeraphimEntity.summonNormalAttackBloodRain 完全一致的数量/范围/高度/速度；仅把 owner 换成玩家
    public static void summonDaggerRain(ServerLevel level, ServerPlayer player, LivingEntity target) {
        int count = SeraphimStats.NORMAL_ATTACK_RAIN_MIN_COUNT
                + player.getRandom().nextInt(SeraphimStats.NORMAL_ATTACK_RAIN_MAX_COUNT
                - SeraphimStats.NORMAL_ATTACK_RAIN_MIN_COUNT + 1);
        double halfExtent = SeraphimStats.NORMAL_ATTACK_RAIN_HORIZONTAL_HALF_EXTENT;
        for (int i = 0; i < count; i++) {
            double offsetX = (player.getRandom().nextDouble() * 2.0D - 1.0D) * halfExtent;
            double offsetZ = (player.getRandom().nextDouble() * 2.0D - 1.0D) * halfExtent;
            Vec3 spawnPos = new Vec3(target.getX() + offsetX,
                    target.getY() + SeraphimStats.BLOOD_RAIN_HEIGHT_OFFSET,
                    target.getZ() + offsetZ);
            DaggerProjectionEntity projection = new DaggerProjectionEntity(level, player, spawnPos,
                    new Vec3(0.0D, -SeraphimStats.BLOOD_RAIN_DAGGER_SPEED, 0.0D));
            level.addFreshEntity(projection);
        }
    }

    public static void syncCooldown(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        long cooldownUntil = player.getData(ModAttachments.BLOOD_SLASH_COOLDOWN_UNTIL);
        int remaining = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, cooldownUntil - now));
        sendState(player, remaining, false);
    }

    private static void sendState(ServerPlayer player, int remainingTicks, boolean rejected) {
        PacketDistributor.sendToPlayer(player,
                new BloodSlashStatePayload(remainingTicks, rejected));
    }
}
