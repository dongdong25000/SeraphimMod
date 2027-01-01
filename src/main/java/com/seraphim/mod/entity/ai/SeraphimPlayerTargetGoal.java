package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;

// 玩家索敌：正在反击非玩家攻击者时暂不抢占目标，反击目标失效后再恢复索敌玩家
public class SeraphimPlayerTargetGoal extends NearestAttackableTargetGoal<Player> {
    private final SeraphimEntity seraphim;

    public SeraphimPlayerTargetGoal(SeraphimEntity mob, int unseenMemoryTicks) {
        super(mob, Player.class, 10, true, false, SeraphimEntity::isValidTarget);
        this.seraphim = mob;
        this.setUnseenMemoryTicks(unseenMemoryTicks);
    }

    @Override
    public boolean canUse() {
        LivingEntity current = this.seraphim.getTarget();
        if (current != null && current.isAlive() && !(current instanceof Player) && this.seraphim.canAttack(current)) {
            return false;
        }
        return super.canUse();
    }
}
