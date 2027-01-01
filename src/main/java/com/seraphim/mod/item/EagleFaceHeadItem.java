package com.seraphim.mod.item;

import com.seraphim.mod.entity.PlayerEagleEyeCastEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

// 鹰面头颅：由开心头颅与八方混沌虹晶合成；普通右键释放与 BOSS 第三阶段一致的「鹰首·万目天视」，
// 潜行右键循环切换该枚头颅自身的索敌模式（敌对 → 中立+敌对 → 所有生物），模式独立保存在物品 CUSTOM_DATA 中
public class EagleFaceHeadItem extends Item {
    private static final String TARGET_MODE_TAG = "TargetMode";
    public static final int COOLDOWN_TICKS = 400;

    public EagleFaceHeadItem(Properties properties) {
        super(properties);
    }

    public static int getTargetMode(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return PlayerEagleEyeCastEntity.MODE_HOSTILE;
        }
        CompoundTag tag = data.copyTag();
        int mode = tag.getInt(TARGET_MODE_TAG);
        return mode >= 0 && mode < PlayerEagleEyeCastEntity.MODE_COUNT
                ? mode : PlayerEagleEyeCastEntity.MODE_HOSTILE;
    }

    public static int cycleTargetMode(ItemStack stack) {
        int next = (getTargetMode(stack) + 1) % PlayerEagleEyeCastEntity.MODE_COUNT;
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        tag.putInt(TARGET_MODE_TAG, next);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return next;
    }

    private static String modeTranslationKey(int mode) {
        return switch (mode) {
            case PlayerEagleEyeCastEntity.MODE_NEUTRAL_HOSTILE -> "tooltip.seraphim.eagle_face_head.mode.neutral_hostile";
            case PlayerEagleEyeCastEntity.MODE_ALL -> "tooltip.seraphim.eagle_face_head.mode.all";
            default -> "tooltip.seraphim.eagle_face_head.mode.hostile";
        };
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 潜行右键优先切换索敌模式，绝不触发技能释放
        if (player.isShiftKeyDown()) {
            if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                int mode = cycleTargetMode(stack);
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.seraphim.eagle_face_head.mode",
                        Component.translatable(modeTranslationKey(mode))), true);
            }
            return InteractionResultHolder.success(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        // 同一玩家同一时间只允许一个万目天视施法实例，避免重复叠加技能
        if (PlayerEagleEyeCastEntity.hasActiveCast(serverLevel, serverPlayer)) {
            return InteractionResultHolder.fail(stack);
        }
        PlayerEagleEyeCastEntity.spawn(serverLevel, serverPlayer, getTargetMode(stack));
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        return InteractionResultHolder.success(stack);
    }

    // 对着方块右键时同样生效：潜行右键仍只切换模式，普通右键仍释放技能
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        return this.use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents,
                                TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tooltip.seraphim.eagle_face_head.target_mode",
                Component.translatable(modeTranslationKey(getTargetMode(stack)))).withStyle(ChatFormatting.GOLD));
    }
}
