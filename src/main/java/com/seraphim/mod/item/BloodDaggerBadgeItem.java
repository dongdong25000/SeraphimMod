package com.seraphim.mod.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

// 鲜血匕首徽章：放在物品栏中被动触发匕首雨；手持右键切换该枚徽章的开关。
// 开关状态存放在每枚徽章自己的 CUSTOM_DATA 中，因此多枚徽章的开关互不影响。
public class BloodDaggerBadgeItem extends Item {
    private static final String RAIN_ENABLED_TAG = "RainEnabled";

    public BloodDaggerBadgeItem(Properties properties) {
        super(properties);
    }

    public static boolean isRainEnabled(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return true;
        }
        CompoundTag tag = data.copyTag();
        return !tag.contains(RAIN_ENABLED_TAG) || tag.getBoolean(RAIN_ENABLED_TAG);
    }

    public static void setRainEnabled(ItemStack stack, boolean enabled) {
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        tag.putBoolean(RAIN_ENABLED_TAG, enabled);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        boolean enabled = isRainEnabled(stack);
        setRainEnabled(stack, !enabled);
        serverPlayer.displayClientMessage(
                Component.translatable(!enabled
                        ? "message.seraphim.blood_dagger_badge.enabled"
                        : "message.seraphim.blood_dagger_badge.disabled"), true);
        return InteractionResultHolder.success(stack);
    }

    // 对着方块右键时也允许切换，避免玩家看向地面时无法关闭匕首雨
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        return this.use(context.getLevel(), player, context.getHand()).getResult();
    }
}
