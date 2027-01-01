package com.seraphim.mod.item;

import com.seraphim.mod.entity.PlayerBullEyeCastEntity;
import com.seraphim.mod.entity.SeraphimPhase3BullEyeSkillController.BullEyeState;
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

// 牛面头颅：五种头颅 + 4 个混沌虹晶无序合成；按住右键蓄力 45 刻自动释放玩家版「牛首·混沌虹蚀」，
// 无需松开；潜行+右键随时切换方块破坏开关（按 ItemStack 持久化），结束后进入 520 刻冷却
public class BullFaceHeadItem extends Item {
    public static final int USE_DURATION_TICKS = 72000;
    private static final String BLOCK_BREAK_TAG = "BlockBreakEnabled";

    public BullFaceHeadItem(Properties properties) {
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
        // 潜行+右键只切换方块破坏开关：不蓄力、不消耗/重置冷却、不改变技能阶段
        if (player.isShiftKeyDown()) {
            if (level instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
                boolean enabled = toggleBlockBreak(stack);
                PlayerBullEyeCastEntity active = PlayerBullEyeCastEntity.getActiveOnServer(serverPlayer);
                if (active != null) {
                    active.setBlockBreakEnabled(enabled);
                }
                serverPlayer.displayClientMessage(Component.translatable(enabled
                        ? "message.seraphim.bull_face_head.block_break_on"
                        : "message.seraphim.bull_face_head.block_break_off"), true);
            }
            return InteractionResultHolder.success(stack);
        }
        if (PlayerBullEyeCastEntity.findActive(player) != null) {
            return InteractionResultHolder.fail(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player.isUsingItem()) {
            return InteractionResultHolder.fail(stack);
        }
        // 双端进入原版弓使用状态驱动蓄力姿势；服务端生成技能实体并在 45 刻自动释放
        player.startUsingItem(hand);
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            PlayerBullEyeCastEntity.startCharge(serverLevel, serverPlayer);
        }
        return InteractionResultHolder.consume(stack);
    }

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

    // 不采用松开右键发射逻辑：未满 45 刻松开只取消蓄力；若松开时恰好已满刻则交由实体完成自动释放
    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity livingEntity, int timeLeft) {
        if (!(level instanceof ServerLevel serverLevel) || !(livingEntity instanceof ServerPlayer player)) {
            return;
        }
        PlayerBullEyeCastEntity active = PlayerBullEyeCastEntity.getActiveOnServer(player);
        if (active == null || active.getBullEyeState() != BullEyeState.CHARGING) {
            return;
        }
        int chargeTicks = this.getUseDuration(stack, player) - timeLeft;
        if (chargeTicks >= PlayerBullEyeCastEntity.CHARGE_TICKS) {
            active.completeCharge(serverLevel);
        } else {
            active.cancelCharge(serverLevel);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents,
                                TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tooltip.seraphim.bull_face_head.charge")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.bull_face_head.toggle")
                .withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.translatable(isBlockBreakEnabled(stack)
                        ? "tooltip.seraphim.bull_face_head.block_break_on"
                        : "tooltip.seraphim.bull_face_head.block_break_off")
                .withStyle(isBlockBreakEnabled(stack) ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
