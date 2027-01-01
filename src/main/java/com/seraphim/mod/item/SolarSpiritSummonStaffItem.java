package com.seraphim.mod.item;

import com.seraphim.mod.entity.PlayerSolarSpiritManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// 太阳精灵召唤杖：右键召唤一只属于玩家的太阳精灵；200 tick 冷却由服务端物品冷却系统同步
public class SolarSpiritSummonStaffItem extends Item {
    public SolarSpiritSummonStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        // ServerPlayerGameMode 已按物品冷却拦截；这里再次校验，避免其他路径绕过
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        // 唯一性、归属、生命周期和召唤位置全部由服务端管理器处理
        if (!PlayerSolarSpiritManager.summon(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        serverPlayer.getCooldowns().addCooldown(this, PlayerSolarSpiritManager.SUMMON_COOLDOWN_TICKS);
        return InteractionResultHolder.success(stack);
    }
}
