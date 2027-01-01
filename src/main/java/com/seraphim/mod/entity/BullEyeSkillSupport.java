package com.seraphim.mod.entity;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.BullEyeShakePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 「牛眼·混沌虹蚀」BOSS 与玩家共用的服务端核心辅助：伤害/吸血计算、方块射线破坏、屏幕震动、
// 粒子与服务端几何起点。只承载两边完全一致的规则，技能阶段、索敌与移动控制仍由各自控制器负责
public final class BullEyeSkillSupport {
    public static final ResourceKey<DamageType> BULL_EYE_DAMAGE_TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "bull_eye_laser"));

    private static final DustParticleOptions BLACK_DUST =
            new DustParticleOptions(new Vector3f(0.02F, 0.02F, 0.04F), 1.35F);
    private static final DustParticleOptions DEEP_GOLD_DUST =
            new DustParticleOptions(new Vector3f(0.78F, 0.56F, 0.18F), 1.1F);

    private BullEyeSkillSupport() {}

    @FunctionalInterface
    public interface LifestealConsumer {
        void accept(float actualDamage);
    }

    // 仅清除负面效果，保留增益与自身技能增益；只在技能启动瞬间由调用方执行一次
    public static void cleanseNegativeEffects(LivingEntity owner) {
        List<MobEffectInstance> harmful = new ArrayList<>();
        for (MobEffectInstance instance : owner.getActiveEffects()) {
            MobEffect effect = instance.getEffect().value();
            if (effect.getCategory() == MobEffectCategory.HARMFUL) {
                harmful.add(instance);
            }
        }
        for (MobEffectInstance instance : harmful) {
            owner.removeEffect(instance.getEffect());
        }
    }

    // 原版伤害吸收：16 点（IV 级）封顶，不叠加、不降级覆盖其他来源更强的护盾
    public static void applyAbsorptionBuff(LivingEntity owner) {
        int duration = SeraphimStats.BULL_EYE_BUFF_DURATION_TICKS;
        int amplifier = SeraphimStats.BULL_EYE_ABSORPTION_AMPLIFIER;
        MobEffectInstance current = owner.getEffect(MobEffects.ABSORPTION);
        if (current != null) {
            if (current.getAmplifier() > amplifier) {
                return;
            }
            if (current.getAmplifier() == amplifier && current.getDuration() >= duration) {
                return;
            }
            // 与其他技能护盾兼容：保留更长的持续时间，但吸收量仍封顶 16 点
            duration = Math.max(duration, current.getDuration());
        }
        owner.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amplifier, false, true, true));
    }

    // 单次实际伤害可转化的治疗量：20% 比例，受每 10 刻 12 点上限与当前缺失生命共同约束
    public static double lifestealHealAmount(float actualDamage, double healedThisInterval, float missingHealth) {
        double heal = actualDamage * SeraphimStats.BULL_EYE_LIFESTEAL_RATIO;
        heal = Math.min(heal, SeraphimStats.BULL_EYE_LIFESTEAL_HEAL_CAP_PER_INTERVAL - healedThisInterval);
        return Math.min(heal, missingHealth);
    }

    public static DamageSource bullEyeDamageSource(ServerLevel level, Entity owner) {
        Holder<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(BULL_EYE_DAMAGE_TYPE);
        return new DamageSource(holder, owner, owner);
    }

    // 沿当前光束实际照射路径逐刻累积方块硬度破坏：硬度上限为黑曜石(50)，泥草等低硬度方块单刻即碎，黑曜石需持续照射数秒
    public static void tickBlockBreaking(ServerLevel level, Entity breaker, Vec3 origin, Vec3 dir, double length,
                                         Map<BlockPos, Float> blockBreakProgress) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            blockBreakProgress.clear();
            return;
        }
        Vec3 end = origin.add(dir.scale(length));
        double radius = SeraphimStats.BULL_EYE_BREAK_RADIUS;
        double maxHardness = SeraphimStats.BULL_EYE_BREAK_MAX_HARDNESS;
        int minX = Mth.floor(Math.min(origin.x, end.x) - radius);
        int maxX = Mth.floor(Math.max(origin.x, end.x) + radius);
        int minY = Mth.floor(Math.min(origin.y, end.y) - radius);
        int maxY = Mth.floor(Math.max(origin.y, end.y) + radius);
        int minZ = Mth.floor(Math.min(origin.z, end.z) - radius);
        int maxZ = Mth.floor(Math.max(origin.z, end.z) + radius);
        int broken = 0;
        for (BlockPos mutable : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (broken >= SeraphimStats.BULL_EYE_BREAK_MAX_BLOCKS_PER_TICK) {
                break;
            }
            BlockPos pos = mutable.immutable();
            Vec3 center = new Vec3(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            if (RoarSkillSupport.closestPointOnSegment(center, origin, end).distanceToSqr(center) > radius * radius) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !state.getFluidState().isEmpty() || state.liquid() || state.hasBlockEntity()) {
                continue;
            }
            if (state.getBlock() instanceof BaseFireBlock) {
                continue;
            }
            float hardness = state.getDestroySpeed(level, pos);
            if (hardness < 0.0F || hardness > maxHardness) {
                continue;
            }
            float next = blockBreakProgress.getOrDefault(pos, 0.0F)
                    + (float) SeraphimStats.BULL_EYE_BREAK_HARDNESS_PER_TICK;
            if (next < hardness) {
                blockBreakProgress.put(pos, next);
                continue;
            }
            if (!level.getWorldBorder().isWithinBounds(pos)) {
                continue;
            }
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, state,
                    FakePlayerFactory.getMinecraft(level));
            NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled()) {
                continue;
            }
            if (level.destroyBlock(pos, true, breaker)) {
                blockBreakProgress.remove(pos);
                ++broken;
                level.sendParticles(level.random.nextBoolean() ? BLACK_DUST : DEEP_GOLD_DUST,
                        center.x, center.y, center.z, 2, 0.25D, 0.25D, 0.25D, 0.02D);
            }
        }
    }

    // 光束伤害结算：同一间隔内每个目标至多一次；按膨胀 1.5 格的碰撞箱与截断后的光束线段相交
    public static boolean applyBeamDamage(ServerLevel level, Entity owner, Vec3 origin, Vec3 dir, double length,
                                          Set<UUID> hitThisInterval, java.util.function.Predicate<LivingEntity> targetFilter,
                                          LifestealConsumer lifesteal) {
        Vec3 end = origin.add(dir.scale(length));
        AABB search = new AABB(origin, end).inflate(SeraphimStats.BULL_EYE_BEAM_HALF_WIDTH + 2.0D);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != owner && targetFilter.test(e));
        DamageSource beamSource = bullEyeDamageSource(level, owner);
        boolean anyHit = false;
        for (LivingEntity victim : candidates) {
            if (!hitThisInterval.add(victim.getUUID())) {
                continue;
            }
            AABB expanded = victim.getBoundingBox().inflate(SeraphimStats.BULL_EYE_BEAM_HALF_WIDTH);
            double hitDistance = segmentAabbEntry(origin, dir, expanded, length);
            if (hitDistance < 0.0D) {
                continue;
            }
            float before = victim.getHealth() + victim.getAbsorptionAmount();
            boolean hurt = victim.hurt(beamSource, (float) SeraphimStats.BULL_EYE_BEAM_DAMAGE);
            if (!hurt) {
                continue;
            }
            float after = victim.isDeadOrDying() ? 0.0F : victim.getHealth() + victim.getAbsorptionAmount();
            float actual = Math.max(0.0F, before - after);
            if (actual <= 0.0F) {
                continue;
            }
            anyHit = true;
            lifesteal.accept(actual);
            Vec3 hitPos = origin.add(dir.scale(hitDistance));
            emitEntityHitParticles(level, hitPos);
        }
        return anyHit;
    }

    // 线段与膨胀后实体碰撞箱的精确 slab 相交，返回进入距离；未命中返回 -1
    public static double segmentAabbEntry(Vec3 origin, Vec3 dir, AABB box, double maxDistance) {
        double tMin = 0.0D;
        double tMax = maxDistance;
        tMin = slab(origin.x, dir.x, box.minX, box.maxX, tMin, tMax);
        if (tMin > maxDistance) {
            return -1.0D;
        }
        double tMaxX = slabMax(origin.x, dir.x, box.minX, box.maxX, tMin, tMax);
        tMax = tMaxX;
        if (tMin > tMax) {
            return -1.0D;
        }
        tMin = slab(origin.y, dir.y, box.minY, box.maxY, tMin, tMax);
        if (tMin > maxDistance) {
            return -1.0D;
        }
        tMax = slabMax(origin.y, dir.y, box.minY, box.maxY, tMin, tMax);
        if (tMin > tMax) {
            return -1.0D;
        }
        tMin = slab(origin.z, dir.z, box.minZ, box.maxZ, tMin, tMax);
        if (tMin > maxDistance) {
            return -1.0D;
        }
        tMax = slabMax(origin.z, dir.z, box.minZ, box.maxZ, tMin, tMax);
        if (tMin > tMax) {
            return -1.0D;
        }
        return tMin;
    }

    private static double slab(double o, double d, double min, double max, double tMin, double tMax) {
        if (Math.abs(d) < 1.0E-8D) {
            return (o < min || o > max) ? Double.POSITIVE_INFINITY : tMin;
        }
        double t1 = (min - o) / d;
        double t2 = (max - o) / d;
        double lo = Math.min(t1, t2);
        double hi = Math.max(t1, t2);
        return Math.max(tMin, lo);
    }

    private static double slabMax(double o, double d, double min, double max, double tMin, double tMax) {
        if (Math.abs(d) < 1.0E-8D) {
            return tMax;
        }
        double t1 = (min - o) / d;
        double t2 = (max - o) / d;
        double lo = Math.min(t1, t2);
        double hi = Math.max(t1, t2);
        return Math.min(tMax, hi);
    }

    // ===== 屏幕震动：距离衰减到 32 格内玩家，低频率脉冲发送，不在每刻全员广播 =====
    public static void broadcastShake(ServerLevel level, Entity source, float baseAmplitude, int durationTicks) {
        if (baseAmplitude <= 0.0F || durationTicks <= 0) {
            return;
        }
        AABB area = source.getBoundingBox().inflate(SeraphimStats.BULL_EYE_SHAKE_RADIUS);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area, p -> !p.isSpectator())) {
            double distance = Math.sqrt(player.distanceToSqr(source));
            float attenuation = shakeAttenuation(distance);
            float amplitude = baseAmplitude * attenuation;
            if (amplitude < 0.02F) {
                continue;
            }
            PacketDistributor.sendToPlayer(player, new BullEyeShakePayload(amplitude, durationTicks));
        }
    }

    public static void sendShakeStop(ServerLevel level, Entity source) {
        AABB area = source.getBoundingBox().inflate(SeraphimStats.BULL_EYE_SHAKE_RADIUS + 8.0D);
        for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area, p -> !p.isSpectator())) {
            PacketDistributor.sendToPlayer(player, new BullEyeShakePayload(0.0F, 0));
        }
    }

    private static float shakeAttenuation(double distance) {
        double radius = SeraphimStats.BULL_EYE_SHAKE_RADIUS;
        double near = SeraphimStats.BULL_EYE_SHAKE_NEAR_DISTANCE;
        double mid = SeraphimStats.BULL_EYE_SHAKE_MID_DISTANCE;
        if (distance >= radius) {
            return 0.0F;
        }
        if (distance <= near) {
            return 1.0F;
        }
        if (distance <= mid) {
            return Mth.lerp((float) ((distance - near) / (mid - near)), 1.0F, 0.5F);
        }
        return Mth.lerp((float) ((distance - mid) / (radius - mid)), 0.5F, 0.12F);
    }

    // 模型局部点按身体/视角朝向与俯仰变换到世界坐标，BOSS 胸口牛眼与玩家胸前偏移共用此公式
    public static Vec3 eyeOrigin(Entity owner, double localX, double localY, double localZ) {
        double pitchRad = Math.toRadians(-owner.getXRot());
        double cosX = Math.cos(pitchRad);
        double sinX = Math.sin(pitchRad);
        double y1 = localY * cosX - localZ * sinX;
        double z1 = localY * sinX + localZ * cosX;
        double yawRad = Math.toRadians(owner.getYRot());
        double angleY = Math.PI - yawRad;
        double cosY = Math.cos(angleY);
        double sinY = Math.sin(angleY);
        double x2 = localX * cosY + z1 * sinY;
        double z2 = -localX * sinY + z1 * cosY;
        return new Vec3(owner.getX() + x2, owner.getY() + y1, owner.getZ() + z2);
    }

    // ===== 服务端粒子（少量、有节制） =====
    public static void emitEyeOpenParticles(ServerLevel level, Entity owner, Vec3 eye) {
        Vec3 forward = Vec3.directionFromRotation(owner.getXRot(), owner.getYRot());
        for (int i = 0; i < 4; i++) {
            double angle = owner.tickCount * 0.45D + i * (Math.PI * 0.5D);
            double radius = 0.75D + 0.25D * Math.sin(angle * 1.7D);
            Vec3 side = Vec3.directionFromRotation(0.0F, owner.getYRot() + 90.0F);
            Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 pos = eye.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius * 0.75D))
                    .add(forward.scale(0.08D));
            level.sendParticles(level.random.nextBoolean() ? BLACK_DUST : DEEP_GOLD_DUST,
                    pos.x, pos.y, pos.z, 1, 0.02D, 0.02D, 0.02D, 0.01D);
        }
    }

    public static void emitChargingParticles(ServerLevel level, Entity owner, Vec3 eye, float progress,
                                             int animationTicks) {
        Vec3 forward = Vec3.directionFromRotation(owner.getXRot(), owner.getYRot());
        int count = 3;
        for (int i = 0; i < count; i++) {
            double angle = animationTicks * 0.55D + i * (Math.PI * 2.0D / count);
            double radius = Mth.lerp(progress, 1.7D, 0.45D);
            Vec3 side = Vec3.directionFromRotation(0.0F, owner.getYRot() + 90.0F);
            Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 pos = eye.add(forward.scale(1.2D + progress * 1.2D))
                    .add(side.scale(Math.cos(angle) * radius))
                    .add(up.scale(Math.sin(angle) * radius));
            level.sendParticles(i == 0 ? ParticleTypes.END_ROD : BLACK_DUST,
                    pos.x, pos.y, pos.z, 1, 0.01D, 0.01D, 0.01D, 0.005D);
        }
    }

    public static void emitBeamMaintenanceParticles(ServerLevel level, Entity owner, Vec3 origin, Vec3 dir,
                                                    double length, Vec3 impactPoint, boolean hitBlock) {
        Vec3 side = Vec3.directionFromRotation(0.0F, owner.getYRot() + 90.0F);
        for (int i = 0; i < 2; i++) {
            double along = 1.5D + level.random.nextDouble() * Math.max(1.0D, length - 2.0D);
            double offset = (level.random.nextDouble() * 2.0D - 1.0D) * SeraphimStats.BULL_EYE_BEAM_HALF_WIDTH * 0.8D;
            double vertical = (level.random.nextDouble() * 2.0D - 1.0D) * 0.9D;
            Vec3 pos = origin.add(dir.scale(along)).add(side.scale(offset)).add(0.0D, vertical, 0.0D);
            level.sendParticles(level.random.nextBoolean() ? BLACK_DUST : DEEP_GOLD_DUST,
                    pos.x, pos.y, pos.z, 1, 0.03D, 0.03D, 0.03D, 0.01D);
        }
        if (hitBlock) {
            level.sendParticles(BLACK_DUST, impactPoint.x, impactPoint.y, impactPoint.z,
                    3, 0.25D, 0.25D, 0.25D, 0.02D);
            level.sendParticles(ParticleTypes.END_ROD, impactPoint.x, impactPoint.y, impactPoint.z,
                    1, 0.1D, 0.1D, 0.1D, 0.01D);
        }
    }

    public static void emitEntityHitParticles(ServerLevel level, Vec3 hitPos) {
        level.sendParticles(BLACK_DUST, hitPos.x, hitPos.y, hitPos.z, 4, 0.3D, 0.3D, 0.3D, 0.02D);
        level.sendParticles(DEEP_GOLD_DUST, hitPos.x, hitPos.y, hitPos.z, 3, 0.35D, 0.35D, 0.35D, 0.02D);
    }

    public static void emitRecoveryParticles(ServerLevel level, Vec3 eye, float progress, int animationTicks) {
        double radius = 0.4D + progress * 1.6D;
        for (int i = 0; i < 3; i++) {
            double angle = animationTicks * 0.4D + i * (Math.PI * 2.0D / 3.0D);
            level.sendParticles(i == 0 ? ParticleTypes.END_ROD : BLACK_DUST,
                    eye.x + Math.cos(angle) * radius, eye.y + Math.sin(angle) * radius * 0.7D,
                    eye.z + Math.sin(angle) * radius, 1, 0.02D, 0.02D, 0.02D, 0.01D);
        }
    }
}
