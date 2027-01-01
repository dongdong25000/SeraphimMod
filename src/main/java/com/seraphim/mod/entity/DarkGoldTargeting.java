package com.seraphim.mod.entity;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;

// 暗金天羽弹射物共用的目标判定：复用第三阶段炽天使既有敌对筛选，并叠加本技能的发光追踪条件
public final class DarkGoldTargeting {
    private DarkGoldTargeting() {}

    public static boolean isHostileTarget(@Nullable SeraphimPhase3Entity owner, @Nullable LivingEntity target) {
        if (target == null || target.isRemoved() || !target.isAlive() || target.isSpectator()) {
            return false;
        }
        if (target instanceof SeraphimEntity || target instanceof SeraphimPhase3Entity
                || target instanceof SolarSpiritEntity || target instanceof CoreDaggerEntity) {
            return false;
        }
        if (owner != null) {
            if (target == owner) {
                return false;
            }
            return SeraphimPhase3Entity.isValidTarget(target) && owner.canAttack(target);
        }
        return SeraphimPhase3Entity.isValidTarget(target);
    }

    public static boolean isTrackableTarget(@Nullable SeraphimPhase3Entity owner, @Nullable LivingEntity target) {
        return isHostileTarget(owner, target) && target.hasEffect(MobEffects.GLOWING);
    }

    // 主动技能索敌优先级：玩家优先；其次是已经攻击/锁定炽天使的生物；最后才是未挑衅的其他敌对生物
    public static int targetPriority(@Nullable SeraphimPhase3Entity owner, LivingEntity target) {
        if (target instanceof Player) {
            return 0;
        }
        if (owner != null) {
            if (target.getLastHurtByMob() == owner) {
                return 1;
            }
            if (target instanceof Mob mob && (mob.getTarget() == owner || mob.getLastHurtMob() == owner)) {
                return 1;
            }
        }
        return 2;
    }
}
