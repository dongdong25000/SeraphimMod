package com.seraphim.mod.item;

import com.seraphim.mod.entity.SeraphimStats;
import com.seraphim.mod.entity.SolarOrbEntity;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// 太阳权杖：右键释放炽天使第二阶段「光之裁决」能量弹；服务端生成，冷却 110 tick（5.5 秒）
public class SolarScepterItem extends Item {
    public static final int COOLDOWN_TICKS = 110;

    public SolarScepterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        // 服务端核对冷却；原版 ServerPlayerGameMode 也会在进入 use 前拦截，双重保证无法快速点击绕过
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        Vec3 look = serverPlayer.getLookAngle().normalize();
        // 前方偏移与向上偏移分别计算，生成点位于玩家视线前方 1.6 格、眼高上方 0.5 格
        Vec3 spawnPos = serverPlayer.getEyePosition()
                .add(look.scale(SeraphimStats.SOLAR_ORB_SPAWN_FORWARD))
                .add(0.0D, SeraphimStats.SOLAR_ORB_SPAWN_UP, 0.0D);
        SolarOrbEntity orb = new SolarOrbEntity(serverLevel, serverPlayer, spawnPos,
                look.scale(SeraphimStats.SOLAR_ORB_SPEED));
        if (!serverLevel.addFreshEntity(orb)) {
            orb.discard();
            return InteractionResultHolder.fail(stack);
        }
        // 原版 ServerItemCooldowns 会把该冷却同步给客户端，并显示物品冷却遮罩
        serverPlayer.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        ModSounds.playAt(serverLevel, serverPlayer, ModSounds.SOLAR_RELEASE, 1.0F, 1.0F);
        return InteractionResultHolder.success(stack);
    }
}
