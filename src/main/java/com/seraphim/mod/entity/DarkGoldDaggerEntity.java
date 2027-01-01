package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 暗金匕首：仅由暗金羽毛接触原有匕首雨下落匕首后转化生成，继承原目标并继续弱追踪，不再触发任何转化
public class DarkGoldDaggerEntity extends DarkGoldProjectileEntity {
    public DarkGoldDaggerEntity(EntityType<? extends DarkGoldDaggerEntity> entityType, Level level) {
        super(entityType, level);
    }

    public DarkGoldDaggerEntity(Level level, @Nullable SeraphimPhase3Entity owner, @Nullable UUID ownerUuid,
                                Vec3 spawnPos, Vec3 direction,
                                @Nullable LivingEntity target, @Nullable UUID targetUuid) {
        super(ModEntities.DARK_GOLD_DAGGER.get(), level, owner, ownerUuid, spawnPos, direction, target, targetUuid);
    }

    @Override
    protected double getFlightSpeed() {
        return SeraphimStats.DARK_GOLD_DAGGER_SPEED;
    }

    @Override
    protected double getDamage() {
        return SeraphimStats.DARK_GOLD_DAGGER_DAMAGE;
    }

    @Override
    protected int getMaxLifetimeTicks() {
        return SeraphimStats.DARK_GOLD_DAGGER_LIFETIME_TICKS;
    }

    @Override
    protected double getMaxTurnDegreesPerTick() {
        return SeraphimStats.DARK_GOLD_DAGGER_TRACK_TURN_DEGREES;
    }

    @Override
    protected double getMaxTrackingAngleDegrees() {
        return SeraphimStats.DARK_GOLD_DAGGER_TRACK_MAX_ANGLE;
    }

    @Override
    protected double getMaxTrackRange() {
        return SeraphimStats.DARK_GOLD_DAGGER_TRACK_RANGE;
    }

    @Override
    protected int getRetargetIntervalTicks() {
        return SeraphimStats.DARK_GOLD_DAGGER_RETARGET_INTERVAL_TICKS;
    }
}
