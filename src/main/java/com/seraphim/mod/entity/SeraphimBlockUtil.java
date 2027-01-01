package com.seraphim.mod.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

// 第二阶段技能方块破坏通用逻辑：以草方块实际硬度为上限，排除空气与硬度为负的不可破坏方块，限定范围
public final class SeraphimBlockUtil {
    private SeraphimBlockUtil() {}

    private static float grassHardness(ServerLevel level) {
        return Blocks.GRASS_BLOCK.defaultBlockState().getDestroySpeed(level, BlockPos.ZERO);
    }

    private static boolean canBreak(ServerLevel level, BlockPos pos, float maxHardness) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0.0F || hardness > maxHardness) {
            return false;
        }
        return true;
    }

    public static void breakAlongSegment(ServerLevel level, Vec3 from, Vec3 to, double radius) {
        double radiusSqr = radius * radius;
        float maxHardness = grassHardness(level);
        AABB box = new AABB(
                Math.min(from.x, to.x), Math.min(from.y, to.y), Math.min(from.z, to.z),
                Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z)).inflate(radius);
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (distanceToSegmentSqr(Vec3.atCenterOf(pos), from, to) > radiusSqr) {
                continue;
            }
            if (canBreak(level, pos, maxHardness)) {
                targets.add(pos.immutable());
            }
        }
        for (BlockPos pos : targets) {
            level.destroyBlock(pos, true);
        }
    }

    public static void breakSphere(ServerLevel level, Vec3 center, double radius) {
        double radiusSqr = radius * radius;
        float maxHardness = grassHardness(level);
        AABB box = new AABB(center, center).inflate(radius);
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        List<BlockPos> targets = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (Vec3.atCenterOf(pos).distanceToSqr(center) > radiusSqr) {
                continue;
            }
            if (canBreak(level, pos, maxHardness)) {
                targets.add(pos.immutable());
            }
        }
        for (BlockPos pos : targets) {
            level.destroyBlock(pos, true);
        }
    }

    private static double distanceToSegmentSqr(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double lengthSqr = ab.lengthSqr();
        if (lengthSqr < 1.0E-8D) {
            return p.distanceToSqr(a);
        }
        double t = p.subtract(a).dot(ab) / lengthSqr;
        t = Math.max(0.0D, Math.min(1.0D, t));
        Vec3 closest = a.add(ab.scale(t));
        return p.distanceToSqr(closest);
    }
}
