package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModAttachments;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 玩家核心匕首所有权与投掷/召回/取回管理：玩家附件记录当前核心匕首 UUID，实体在服务端校验。
public final class PlayerCoreDaggerManager {
    private PlayerCoreDaggerManager() {}

    public static boolean hasActive(ServerPlayer player) {
        return getActiveUuid(player) != null;
    }

    @Nullable
    public static UUID getActiveUuid(ServerPlayer player) {
        String value = player.getData(ModAttachments.ACTIVE_CORE_DAGGER);
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static boolean isActive(ServerPlayer player, UUID daggerUuid) {
        UUID active = getActiveUuid(player);
        return active != null && active.equals(daggerUuid);
    }

    public static void setActive(ServerPlayer player, @Nullable UUID daggerUuid) {
        player.setData(ModAttachments.ACTIVE_CORE_DAGGER,
                daggerUuid == null ? "" : daggerUuid.toString());
    }

    public static void clearActive(ServerPlayer player) {
        setActive(player, null);
    }

    @Nullable
    public static PlayerCoreDaggerEntity findActive(ServerPlayer player) {
        UUID active = getActiveUuid(player);
        if (active == null) {
            return null;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(active);
            if (entity instanceof PlayerCoreDaggerEntity dagger
                    && dagger.isOwnedBy(player.getUUID()) && !dagger.isRemoved()) {
                return dagger;
            }
        }
        return null;
    }

    // 投掷物阶段同样占用 ACTIVE_CORE_DAGGER；召回或上线后需要先把它实体化
    @Nullable
    public static PlayerThrownBloodDaggerEntity findThrownActive(ServerPlayer player) {
        UUID active = getActiveUuid(player);
        if (active == null) {
            return null;
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(active);
            if (entity instanceof PlayerThrownBloodDaggerEntity thrown
                    && thrown.isOwnedBy(player.getUUID()) && !thrown.isRemoved()) {
                return thrown;
            }
        }
        return null;
    }

    public static boolean throwDagger(ServerPlayer player, InteractionHand hand) {
        if (hasActive(player)) {
            player.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.already_deployed"), true);
            return false;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.is(ModItems.BLOOD_DAGGER.get())) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 spawnPos = player.getEyePosition().add(look.scale(0.6D));
        ItemStack stored = stack.copy();
        stored.setCount(1);
        PlayerThrownBloodDaggerEntity thrown = new PlayerThrownBloodDaggerEntity(level, player, spawnPos, look, stored);
        if (!level.addFreshEntity(thrown)) {
            thrown.discard();
            return false;
        }
        stack.shrink(1);
        // 飞行阶段也占用“核心匕首在外”的唯一状态；命中实体化后改绑到核心匕首实体 UUID
        setActive(player, thrown.getUUID());
        ModSounds.playAt(level, player, ModSounds.BLOOD_RELEASE, 1.0F, 1.0F);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                spawnPos.x, spawnPos.y, spawnPos.z, 8, 0.1D, 0.1D, 0.1D, 0.02D);
        return true;
    }

    public static boolean requestRecall(ServerPlayer player) {
        UUID active = getActiveUuid(player);
        if (active == null) {
            return false;
        }
        PlayerCoreDaggerEntity dagger = findActive(player);
        if (dagger == null) {
            // 仍处于投掷飞行阶段（或投掷者刚上线、投掷物处于冻结等待）：先实体化为核心匕首
            PlayerThrownBloodDaggerEntity thrown = findThrownActive(player);
            if (thrown != null && thrown.level() instanceof ServerLevel thrownLevel) {
                thrown.materializeNow(thrownLevel);
                dagger = findActive(player);
            }
        }
        if (dagger == null) {
            // 实体所在区块未加载或实体已不可用：直接归还一把匕首，清理所有权标记，避免永久丢失
            if (!returnStoredDagger(player, new ItemStack(ModItems.BLOOD_DAGGER.get()))) {
                player.displayClientMessage(
                        Component.translatable("message.seraphim.core_dagger.inventory_full"), true);
                return true;
            }
            clearActive(player);
            player.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.recovered"), true);
            return true;
        }
        if (dagger.level() != player.level()) {
            ServerLevel targetLevel = player.serverLevel();
            Vec3 spawnPos = player.getEyePosition().add(player.getLookAngle().scale(2.0D));
            DimensionTransition transition = new DimensionTransition(targetLevel, spawnPos, Vec3.ZERO,
                    player.getYRot(), player.getXRot(), DimensionTransition.DO_NOTHING);
            Entity moved = dagger.changeDimension(transition);
            if (moved instanceof PlayerCoreDaggerEntity newDagger) {
                setActive(player, newDagger.getUUID());
                newDagger.startRecall(player);
                player.displayClientMessage(
                        Component.translatable("message.seraphim.core_dagger.recalling"), true);
                return true;
            }
            // 跨维度传送失败：按物品归还处理；背包满则保留实体等待再次召回
            if (!returnStoredDagger(player, dagger.getStoredDagger())) {
                player.displayClientMessage(
                        Component.translatable("message.seraphim.core_dagger.inventory_full"), true);
                return true;
            }
            clearActive(player);
            dagger.discard();
            player.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.recovered"), true);
            return true;
        }
        dagger.startRecall(player);
        player.displayClientMessage(
                Component.translatable("message.seraphim.core_dagger.recalling"), true);
        return true;
    }

    public static boolean retrieve(ServerPlayer player, PlayerCoreDaggerEntity dagger) {
        if (!isActive(player, dagger.getUUID()) || !dagger.isOwnedBy(player.getUUID())) {
            return false;
        }
        if (dagger.isRetrieved()) {
            return false;
        }
        if (!returnStoredDagger(player, dagger.getStoredDagger())) {
            player.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.inventory_full"), true);
            return false;
        }
        if (!dagger.markRetrieved()) {
            return false;
        }
        clearActive(player);
        dagger.discard();
        ServerLevel level = player.serverLevel();
        ModSounds.playAt(level, player, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                player.getX(), player.getY() + 1.0D, player.getZ(), 12, 0.25D, 0.25D, 0.25D, 0.03D);
        player.displayClientMessage(
                Component.translatable("message.seraphim.core_dagger.retrieved"), true);
        return true;
    }

    // 由实体在召回到达玩家附近时调用；原子地标记、归还、清理
    public static void finishReturn(ServerPlayer player, PlayerCoreDaggerEntity dagger) {
        if (!isActive(player, dagger.getUUID()) || !dagger.isOwnedBy(player.getUUID())) {
            return;
        }
        if (dagger.isRetrieved()) {
            return;
        }
        if (!returnStoredDagger(player, dagger.getStoredDagger())) {
            dagger.stopRecall();
            player.displayClientMessage(
                    Component.translatable("message.seraphim.core_dagger.inventory_full"), true);
            return;
        }
        if (!dagger.markRetrieved()) {
            return;
        }
        clearActive(player);
        dagger.discard();
        ServerLevel level = player.serverLevel();
        ModSounds.playAt(level, player, ModSounds.BLOOD_IMPACT, 1.0F, 1.0F);
        level.sendParticles(BloodSlashEntity.CRIMSON_DUST,
                player.getX(), player.getY() + 1.0D, player.getZ(), 12, 0.25D, 0.25D, 0.25D, 0.03D);
        player.displayClientMessage(
                Component.translatable("message.seraphim.core_dagger.retrieved"), true);
    }

    // 返回 true 表示物品已完整放入背包；背包满时保留核心匕首实体，绝不直接丢弃武器
    private static boolean returnStoredDagger(ServerPlayer player, ItemStack stored) {
        ItemStack stack = stored.isEmpty()
                ? new ItemStack(ModItems.BLOOD_DAGGER.get()) : stored.copy();
        player.getInventory().add(stack);
        return stack.isEmpty();
    }
}
