package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

// 「狮首·神威战吼」共享核心：BOSS 第三阶段与玩家狮面首头颅共用速度-伤害公式、狮首路径碰撞、
// 沿途方块破坏与暗金粒子特效，避免两套独立实现产生判定偏差
public final class RoarSkillSupport {
    private static final DustParticleOptions DARK_GOLD_DUST =
            new DustParticleOptions(new Vector3f(0.72F, 0.52F, 0.16F), 1.35F);
    private static final DustParticleOptions BRIGHT_GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0F, 0.84F, 0.40F), 1.1F);

    private RoarSkillSupport() {}

    // 速度-伤害公式：D = base + k * max(0, v - threshold)，v 为实际位移速度（格/刻），上限封顶
    public static double computeChargeDamage(double actualSpeed) {
        double bonus = Math.max(0.0D, actualSpeed - SeraphimStats.ROAR_DAMAGE_SPEED_THRESHOLD)
                * SeraphimStats.ROAR_DAMAGE_SPEED_K;
        return Math.min(SeraphimStats.ROAR_DAMAGE_CAP, SeraphimStats.ROAR_DAMAGE_BASE + bonus);
    }

    // 以狮首中心扫过的胶囊形路径判定命中：同一段连续碰撞内每个目标只结算一次，
    // 调用方通过清空 hitThisSegment 决定何时允许重新命中（BOSS 每次冲锋、玩家每次主动冲锋）
    public static void applyPathDamage(ServerLevel level, LivingEntity attacker, Vec3 from, Vec3 to, double actualSpeed,
                                       Predicate<LivingEntity> validTarget, Set<UUID> hitThisSegment) {
        if (from.distanceToSqr(to) < 1.0E-6D) {
            return;
        }
        double radius = SeraphimStats.ROAR_LION_HALF_WIDTH;
        AABB box = new AABB(
                Math.min(from.x, to.x) - radius, Math.min(from.y, to.y) - radius, Math.min(from.z, to.z) - radius,
                Math.max(from.x, to.x) + radius, Math.max(from.y, to.y) + radius, Math.max(from.z, to.z) + radius);
        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != attacker && !hitThisSegment.contains(e.getUUID()) && validTarget.test(e));
        if (candidates.isEmpty()) {
            return;
        }
        float damage = (float) computeChargeDamage(actualSpeed);
        for (LivingEntity victim : candidates) {
            Vec3 closest = closestPointOnSegment(victim.getBoundingBox().getCenter(), from, to);
            if (victim.getBoundingBox().distanceToSqr(closest) > radius * radius) {
                continue;
            }
            hitThisSegment.add(victim.getUUID());
            boolean hurt = victim.hurt(attacker.damageSources().mobAttack(attacker), damage);
            level.sendParticles(DARK_GOLD_DUST,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    8, 0.45D, 0.45D, 0.45D, 0.04D);
            level.sendParticles(BRIGHT_GOLD_DUST,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    6, 0.35D, 0.35D, 0.35D, 0.05D);
            if (hurt) {
                Vec3 away = victim.position().subtract(attacker.position());
                double horizontal = Math.hypot(away.x, away.z);
                if (horizontal > 1.0E-4D) {
                    victim.knockback(0.65D, away.x / horizontal, away.z / horizontal);
                }
                ModSounds.playAt(level, victim, ModSounds.DIVINE_IMPACT, 0.5F, 1.12F);
            }
        }
    }

    // 沿途方块破坏：宽度与狮首一致，仅破坏硬度不超过原版深板岩的方块，遵守 mobGriefing 与方块破坏保护事件
    public static void breakBlocksAlongPath(ServerLevel level, Entity destroyer, Player eventPlayer,
                                            Vec3 from, Vec3 to) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            return;
        }
        double radius = SeraphimStats.ROAR_LION_HALF_WIDTH;
        double down = SeraphimStats.ROAR_BLOCK_BREAK_DOWN;
        double up = SeraphimStats.ROAR_BLOCK_BREAK_UP;
        int minX = Mth.floor(Math.min(from.x, to.x) - radius);
        int maxX = Mth.floor(Math.max(from.x, to.x) + radius);
        int minY = Mth.floor(Math.min(from.y, to.y) - down);
        int maxY = Mth.floor(Math.max(from.y, to.y) + up);
        int minZ = Mth.floor(Math.min(from.z, to.z) - radius);
        int maxZ = Mth.floor(Math.max(from.z, to.z) + radius);
        float maxHardness = Blocks.DEEPSLATE.defaultBlockState().getDestroySpeed(level, BlockPos.ZERO);
        int broken = 0;
        for (BlockPos mutable : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (broken >= SeraphimStats.ROAR_BLOCK_BREAK_MAX_PER_TICK) {
                break;
            }
            BlockPos pos = mutable.immutable();
            Vec3 center = new Vec3(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
            Vec3 closest = closestPointOnSegment(center, from, to);
            double dx = center.x - closest.x;
            double dz = center.z - closest.z;
            if (dx * dx + dz * dz > radius * radius) {
                continue;
            }
            if (center.y < closest.y - down || center.y > closest.y + up) {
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
            if (!level.getWorldBorder().isWithinBounds(pos)) {
                continue;
            }
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, state, eventPlayer);
            NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled()) {
                continue;
            }
            if (level.destroyBlock(pos, true, destroyer)) {
                ++broken;
                level.sendParticles(DARK_GOLD_DUST,
                        center.x, center.y, center.z, 3, 0.25D, 0.25D, 0.25D, 0.02D);
            }
        }
    }

    // BOSS 版沿用原逻辑：破坏事件使用假玩家，破坏归属实体为 BOSS 自身
    public static void breakBlocksAlongPath(ServerLevel level, Entity destroyer, Vec3 from, Vec3 to) {
        breakBlocksAlongPath(level, destroyer, FakePlayerFactory.getMinecraft(level), from, to);
    }

    public static Vec3 closestPointOnSegment(Vec3 point, Vec3 from, Vec3 to) {
        Vec3 segment = to.subtract(from);
        double lengthSqr = segment.lengthSqr();
        if (lengthSqr < 1.0E-9D) {
            return from;
        }
        double t = Mth.clamp(point.subtract(from).dot(segment) / lengthSqr, 0.0D, 1.0D);
        return from.add(segment.scale(t));
    }

    // ===== 服务端粒子与冲击波视觉（数量克制，仅由附近客户端接收） =====
    public static void emitRoarParticles(ServerLevel level, Vec3 center, int stateTicks) {
        float progress = Mth.clamp((stateTicks + 1) / (float) SeraphimStats.ROAR_ROAR_TICKS, 0.0F, 1.0F);
        double radius = 1.0D + 2.8D * progress;
        for (int i = 0; i < 6; ++i) {
            double angle = (Math.PI * 2.0D) * (i / 6.0D) + stateTicks * 0.16D;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            DustParticleOptions option = (i % 3 == 0) ? BRIGHT_GOLD_DUST : DARK_GOLD_DUST;
            level.sendParticles(option, x, center.y + 0.2D * Math.sin(progress * Math.PI), z,
                    1, 0.04D, 0.06D, 0.04D, 0.0D);
        }
        if (stateTicks % 3 == 0) {
            level.sendParticles(BRIGHT_GOLD_DUST, center.x, center.y, center.z,
                    2, 0.35D, 0.35D, 0.35D, 0.02D);
        }
    }

    public static void emitChargeTrailParticles(ServerLevel level, Vec3 center, Vec3 dir, int effectTicks) {
        if (dir.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 horizontal = new Vec3(dir.x, 0.0D, dir.z);
        Vec3 right = horizontal.lengthSqr() > 1.0E-6D
                ? new Vec3(-horizontal.normalize().z, 0.0D, horizontal.normalize().x)
                : new Vec3(1.0D, 0.0D, 0.0D);
        double side = (effectTicks % 4 == 0) ? 1.0D : -1.0D;
        Vec3 trail = center.subtract(dir.scale(1.15D)).add(right.scale(1.45D * side));
        level.sendParticles(DARK_GOLD_DUST, trail.x, trail.y, trail.z,
                3, 0.35D, 0.35D, 0.35D, 0.015D);
        level.sendParticles(BRIGHT_GOLD_DUST, trail.x, trail.y + 0.35D, trail.z,
                1, 0.2D, 0.2D, 0.2D, 0.01D);
        Vec3 front = center.add(dir.scale(1.35D));
        level.sendParticles(ParticleTypes.END_ROD, front.x, front.y, front.z,
                1, 0.12D, 0.12D, 0.12D, 0.0D);
    }

    public static void emitPauseParticles(ServerLevel level, Vec3 center, int effectTicks) {
        for (int i = 0; i < 4; ++i) {
            double angle = effectTicks * 0.35D + i * (Math.PI * 0.5D);
            double radius = 1.7D + 0.25D * Math.sin(effectTicks * 0.5D + i);
            level.sendParticles(i % 2 == 0 ? BRIGHT_GOLD_DUST : DARK_GOLD_DUST,
                    center.x + Math.cos(angle) * radius,
                    center.y + 0.4D * Math.sin(angle * 1.3D),
                    center.z + Math.sin(angle) * radius,
                    1, 0.05D, 0.05D, 0.05D, 0.0D);
        }
    }

    public static void emitImpactEffects(ServerLevel level, Entity owner, Vec3 center) {
        Vec3 ground = new Vec3(owner.getX(), owner.getY() + 0.05D, owner.getZ());
        DivineShockwaveEntity.spawnVisualBurst(level, owner, ground.x, ground.y, ground.z);
        for (int i = 0; i < 18; ++i) {
            double angle = (Math.PI * 2.0D) * (i / 18.0D);
            double radius = 1.4D;
            level.sendParticles(i % 2 == 0 ? DARK_GOLD_DUST : BRIGHT_GOLD_DUST,
                    center.x + Math.cos(angle) * radius, center.y + 0.1D * (i % 3), center.z + Math.sin(angle) * radius,
                    1, 0.08D, 0.08D, 0.08D, 0.02D);
        }
        ModSounds.playAt(level, owner, ModSounds.LION_ROAR, 0.45F, 0.82F);
    }

    public static void emitEndParticles(ServerLevel level, Vec3 center, int stateTicks) {
        float progress = Mth.clamp(stateTicks / (float) SeraphimStats.ROAR_END_TICKS, 0.0F, 1.0F);
        double radius = 2.4D * (1.0D - progress * 0.75D);
        for (int i = 0; i < 4; ++i) {
            double angle = stateTicks * 0.3D + i * (Math.PI * 0.5D);
            level.sendParticles(i % 2 == 0 ? BRIGHT_GOLD_DUST : DARK_GOLD_DUST,
                    center.x + Math.cos(angle) * radius,
                    center.y + 0.7D * Math.sin(angle * 1.7D),
                    center.z + Math.sin(angle) * radius,
                    1, 0.04D, 0.04D, 0.04D, 0.0D);
        }
    }
}
