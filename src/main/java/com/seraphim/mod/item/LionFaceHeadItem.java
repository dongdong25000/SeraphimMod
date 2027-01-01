package com.seraphim.mod.item;

import com.seraphim.mod.entity.PlayerRoarCastEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.List;

// 狮面首头颅：由愤怒头颅 + 8 个混沌虹晶合成；按住右键蓄力，满 24 刻后松开才自动激活「狮首·神威战吼」320 刻。
// 激活期间普通右键消耗 1 次主动冲锋（最多 3 次），潜行+右键随时（激活前后均可）切换方块破坏开关；结束后进入 320 刻冷却。
public class LionFaceHeadItem extends Item {
    public static final int USE_DURATION_TICKS = 72000;
    private static final String BLOCK_BREAK_TAG = "BlockBreakEnabled";

    public LionFaceHeadItem(Properties properties) {
        super(properties);
    }

    public static boolean isBlockBreakEnabled(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return true;
        }
        CompoundTag tag = data.copyTag();
        return !tag.contains(BLOCK_BREAK_TAG) || tag.getBoolean(BLOCK_BREAK_TAG);
    }

    private static boolean toggleBlockBreak(ItemStack stack) {
        boolean next = !isBlockBreakEnabled(stack);
        CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = data.copyTag();
        tag.putBoolean(BLOCK_BREAK_TAG, next);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return next;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 潜行+右键只切换方块破坏开关（激活前后都生效），不蓄力、不触发冲锋、不消耗冲锋次数
        if (player.isShiftKeyDown()) {
            if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                boolean enabled = toggleBlockBreak(stack);
                PlayerRoarCastEntity active = PlayerRoarCastEntity.getActiveOnServer(serverPlayer);
                if (active != null) {
                    active.setBlockBreakEnabled(enabled);
                }
                serverPlayer.displayClientMessage(Component.translatable(enabled
                        ? "message.seraphim.lion_face_head.block_break_on"
                        : "message.seraphim.lion_face_head.block_break_off"), true);
            }
            return InteractionResultHolder.success(stack);
        }
        PlayerRoarCastEntity active = PlayerRoarCastEntity.findActive(player);
        if (active != null) {
            if (!active.isSkillActive()) {
                // 正在蓄力中，不允许重复触发
                return InteractionResultHolder.fail(stack);
            }
            if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                active.triggerManualCharge(serverPlayer);
            }
            return InteractionResultHolder.success(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player.isUsingItem()) {
            return InteractionResultHolder.fail(stack);
        }
        // 双端进入原版弓使用状态，客户端据此播放蓄力动画与姿势；服务端在此刻生成蓄力狮首实体
        player.startUsingItem(hand);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            PlayerRoarCastEntity.startCharge(serverLevel, serverPlayer);
        }
        return InteractionResultHolder.consume(stack);
    }

    // 对空气或方块右键行为一致：确保潜行+右键切换可在看向方块时生效
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        return this.use(context.getLevel(), player, context.getHand()).getResult();
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    // 松开右键才判定：按住累计达到 24 刻后松开即激活技能；不足 24 刻松开或中途切换物品均取消本次蓄力
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity livingEntity, int timeLeft) {
        if (!(level instanceof ServerLevel serverLevel) || !(livingEntity instanceof ServerPlayer player)) {
            return;
        }
        int chargeTicks = this.getUseDuration(stack, player) - timeLeft;
        PlayerRoarCastEntity active = PlayerRoarCastEntity.getActiveOnServer(player);
        // 兼容服务端实体/玩家刻更新顺序造成的 1 刻误差：蓄力渲染已满 24 刻时也允许松手激活
        boolean charged = chargeTicks >= PlayerRoarCastEntity.CHARGE_TICKS - 1
                || (active != null && active.getRoarStateTicks() >= PlayerRoarCastEntity.CHARGE_TICKS);
        if (!charged) {
            return;
        }
        if (active == null) {
            active = PlayerRoarCastEntity.startCharge(serverLevel, player);
        }
        active.activate(serverLevel);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents,
                                TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tooltip.seraphim.lion_face_head.charge")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.lion_face_head.active")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.lion_face_head.toggle")
                .withStyle(ChatFormatting.GRAY));
    }
}
