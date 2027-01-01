package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 暗金羽毛：六翼·暗金天羽主弹射物；弱追踪发光敌对目标，接触原有匕首雨下落匕首时在服务端转化为暗金匕首
public class DarkGoldFeatherEntity extends DarkGoldProjectileEntity {
    public DarkGoldFeatherEntity(EntityType<? extends DarkGoldFeatherEntity> entityType, Level level) {
        super(entityType, level);
    }

    public DarkGoldFeatherEntity(Level level, @Nullable SeraphimPhase3Entity owner, Vec3 spawnPos,
                                 Vec3 direction, @Nullable LivingEntity target) {
        super(ModEntities.DARK_GOLD_FEATHER.get(), level, owner, owner != null ? owner.getUUID() : null,
                spawnPos, direction, target, target != null ? target.getUUID() : null);
    }

    @Override
    protected double getFlightSpeed() {
        return SeraphimStats.DARK_GOLD_FEATHERS_SPEED;
    }

    @Override
    protected double getDamage() {
        return SeraphimStats.DARK_GOLD_FEATHERS_DAMAGE;
    }

    @Override
    protected int getMaxLifetimeTicks() {
        return SeraphimStats.DARK_GOLD_FEATHERS_LIFETIME_TICKS;
    }

    @Override
    protected double getMaxTurnDegreesPerTick() {
        return SeraphimStats.DARK_GOLD_FEATHERS_TRACK_TURN_DEGREES;
    }

    @Override
    protected double getMaxTrackingAngleDegrees() {
        return SeraphimStats.DARK_GOLD_FEATHERS_TRACK_MAX_ANGLE;
    }

    @Override
    protected double getMaxTrackRange() {
        return SeraphimStats.DARK_GOLD_FEATHERS_TRACK_RANGE;
    }

    @Override
    protected int getRetargetIntervalTicks() {
        return SeraphimStats.DARK_GOLD_FEATHERS_RETARGET_INTERVAL_TICKS;
    }

    // 仅识别原有匕首雨系统的下落匕首（DaggerProjectionEntity），检查速度向下且未移除，不消耗/不修改原匕首
    @Override
    protected boolean trySpecialTick(ServerLevel level, Vec3 nextPos) {
        double radius = SeraphimStats.DARK_GOLD_FEATHERS_CONVERT_RADIUS;
        Vec3 startPos = this.position();
        Vec3 segment = nextPos.subtract(startPos);
        AABB searchArea = this.getBoundingBox().expandTowards(segment).inflate(radius + 0.25D);
        DaggerProjectionEntity bestProjection = null;
        Vec3 bestClosest = null;
        double bestDistSqr = radius * radius;
        for (DaggerProjectionEntity projection : level.getEntitiesOfClass(DaggerProjectionEntity.class, searchArea,
                candidate -> !candidate.isRemoved() && candidate.isAlive()
                        && candidate.getDeltaMovement().y < -0.05D)) {
            Vec3 center = projection.getBoundingBox().getCenter();
            Vec3 closest = closestPointOnSegment(startPos, nextPos, center);
            double distSqr = closest.distanceToSqr(center);
            if (distSqr <= bestDistSqr) {
                bestDistSqr = distSqr;
                bestProjection = projection;
                bestClosest = closest;
            }
        }
        if (bestProjection == null || bestClosest == null) {
            return false;
        }
        Vec3 projectionCenter = bestProjection.getBoundingBox().getCenter();
        Vec3 convertPos = bestClosest.add(projectionCenter).scale(0.5D);
        DarkGoldDaggerEntity dagger = new DarkGoldDaggerEntity(level, this.getOwnerPhase3(), this.getOwnerUuid(),
                convertPos, this.flightDirection, this.getTrackedTarget(), this.getTrackedTargetUuid());
        if (!level.addFreshEntity(dagger)) {
            dagger.discard();
            return false;
        }
        this.spawnConvertEffect(level, convertPos);
        this.discard();
        return true;
    }

    private void spawnConvertEffect(ServerLevel level, Vec3 pos) {
        level.sendParticles(Phase3BreakdownWeaponEntity.DARK_DUST, pos.x, pos.y, pos.z,
                7, 0.22D, 0.22D, 0.22D, 0.015D);
        level.sendParticles(Phase3BreakdownWeaponEntity.GOLD_DUST, pos.x, pos.y, pos.z,
                8, 0.25D, 0.25D, 0.25D, 0.02D);
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z,
                3, 0.12D, 0.12D, 0.12D, 0.012D);
        ModSounds.playAt(level, pos, ModSounds.SOLAR_IMPACT, 0.45F, 1.45F);
    }

    private static Vec3 closestPointOnSegment(Vec3 start, Vec3 end, Vec3 point) {
        Vec3 segment = end.subtract(start);
        double lengthSqr = segment.lengthSqr();
        if (lengthSqr < 1.0E-8D) {
            return start;
        }
        double t = Mth.clamp(point.subtract(start).dot(segment) / lengthSqr, 0.0D, 1.0D);
        return start.add(segment.scale(t));
    }
}
