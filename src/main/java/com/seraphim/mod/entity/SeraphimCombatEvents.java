package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;

// 炽天使激光类伤害可被盾牌抵挡一半：保留盾牌耐久消耗与格挡反馈，但不再完全无视盾牌
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class SeraphimCombatEvents {
    private static final float LASER_SHIELD_BLOCK_RATIO = 0.5F;

    @SubscribeEvent
    public static void onLivingShieldBlock(LivingShieldBlockEvent event) {
        DamageSource source = event.getDamageSource();
        if (!isLaserDamage(source)) {
            return;
        }
        LivingEntity blocker = event.getEntity();
        if (!blocker.isBlocking() || !blocker.getUseItem().is(Items.SHIELD)) {
            return;
        }
        if (!isFacingLaser(blocker, source)) {
            return;
        }
        float blocked = event.getOriginalBlockedDamage() * LASER_SHIELD_BLOCK_RATIO;
        event.setBlocked(true);
        event.setBlockedDamage(blocked);
        event.setShieldDamage(blocked);
    }

    private static boolean isLaserDamage(DamageSource source) {
        if (source.is(SeraphimPhase3BullEyeSkillController.BULL_EYE_DAMAGE_TYPE)) {
            return true;
        }
        if (source.getDirectEntity() instanceof TriHeadBeamEntity) {
            return true;
        }
        // 第三阶段鹰眼射线：直接伤害来源为本体且使用间接魔法伤害类型，项目内无其他同类调用
        return source.getDirectEntity() instanceof SeraphimPhase3Entity
                && source.is(DamageTypes.INDIRECT_MAGIC);
    }

    // 与盾牌原版判定一致：只抵挡来自身前的激光，背后命中不生效
    private static boolean isFacingLaser(LivingEntity blocker, DamageSource source) {
        Vec3 sourcePos = source.getSourcePosition();
        if (sourcePos == null) {
            return true;
        }
        Vec3 toSource = sourcePos.subtract(blocker.position());
        Vec3 flatToSource = new Vec3(toSource.x, 0.0D, toSource.z);
        if (flatToSource.lengthSqr() < 1.0E-4D) {
            return true;
        }
        Vec3 look = blocker.getViewVector(1.0F);
        Vec3 flatLook = new Vec3(look.x, 0.0D, look.z);
        return flatLook.lengthSqr() > 1.0E-6D
                && flatToSource.normalize().dot(flatLook.normalize()) > 0.0D;
    }
}