package com.seraphim.mod.item;

import com.seraphim.mod.entity.TriHeadBeamEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

// 三首头颅道具（悲伤/冷面/愤怒）：复用 BOSS 第二阶段三首协同审判的对应颜色光束。
// 使用机制沿用原版弓的 UseAnim.BOW 蓄力动画与持有姿势，但固定蓄力 20 tick（1 秒）后由服务端自动发射，
// 不需要松开右键；松开或切换物品会走原版 releaseUsing/stopUsingItem 取消路径，本类不重写 releaseUsing，因此不会误发射。
public class TriHeadBeamItem extends Item {
    public static final int CHARGE_TICKS = 20;
    // 原版物品冷却：发射成功后进入 300 tick（15 秒）冷却，客户端显示冷却遮罩并阻止冷却期间再次蓄力
    public static final int COOLDOWN_TICKS = 300;

    private final int beamType;

    public TriHeadBeamItem(int beamType, Properties properties) {
        super(properties);
        this.beamType = beamType;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        // 双端都进入使用状态，客户端才能同步播放弓蓄力动画与姿势；真正生成光束只在服务端 onUseTick 中进行
        player.startUsingItem(hand);
        return InteractionResultHolder.success(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return CHARGE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    // remainingUseDuration 每服务端 tick 递减：从 20 数到 1 时正好是第 20 次更新（约 1 秒），在 remaining == 1 的第 20 刻发射；
    // 本次 onUseTick 返回后原版 updateUsingItem 会把剩余时间减到 0，并在非 useOnRelease 物品上自动 completeUsingItem 结束使用状态，
    // 因此发射后不会卡在蓄力动画，也不会再调用任何发射逻辑。客户端在此直接返回，避免双端重复生成光束。
    @Override
    public void onUseTick(Level level, LivingEntity livingEntity, ItemStack stack, int remainingUseDuration) {
        if (!(level instanceof ServerLevel serverLevel) || !(livingEntity instanceof ServerPlayer player)) {
            return;
        }
        if (remainingUseDuration > 1) {
            return;
        }
        TriHeadBeamEntity.spawnFromCaster(serverLevel, player, this.beamType);
        // 冷却从真正发射时开始计算，蓄力中途取消不触发冷却；原版系统会把冷却同步给客户端
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
    }
}
