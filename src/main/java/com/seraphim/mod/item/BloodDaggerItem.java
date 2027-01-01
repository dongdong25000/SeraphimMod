package com.seraphim.mod.item;

import com.seraphim.mod.entity.BloodDaggerSkills;
import com.seraphim.mod.entity.PlayerCoreDaggerManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.level.Level;

// 鲜血匕首：单手近战武器；普通右键释放第二阶段剑气，潜行右键投掷核心匕首，核心匕首在外时右键召回
public class BloodDaggerItem extends SwordItem {
    public BloodDaggerItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResultHolder.success(stack);
        }
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer serverPlayer) {
                boolean thrown = PlayerCoreDaggerManager.throwDagger(serverPlayer, hand);
                return thrown ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            // 核心匕首尚未取回时，右键优先召回，不释放剑气
            if (PlayerCoreDaggerManager.hasActive(serverPlayer)) {
                PlayerCoreDaggerManager.requestRecall(serverPlayer);
                return InteractionResultHolder.success(stack);
            }
            boolean cast = BloodDaggerSkills.castBloodSlash(serverLevel, serverPlayer);
            return cast ? InteractionResultHolder.success(stack) : InteractionResultHolder.fail(stack);
        }
        return InteractionResultHolder.fail(stack);
    }
}
