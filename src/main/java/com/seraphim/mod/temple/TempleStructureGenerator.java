package com.seraphim.mod.temple;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// 自然生成「失落的天界圣殿」：按下界区块区域（间距 40、分离 20）确定性选取候选中心，
// 仅在完整 7×7 区块已加载时检测真实基岩天花板并搭建，绝不破坏基岩或超出 Y=256。
public final class TempleStructureGenerator {
    private TempleStructureGenerator() {}

    public static void tickNether(ServerLevel level, TempleSavedData data) {
        if (level.dimension() != Level.NETHER) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            int pcx = player.chunkPosition().x;
            int pcz = player.chunkPosition().z;
            int regionX = Math.floorDiv(pcx, TempleLayout.STRUCTURE_SPACING_CHUNKS);
            int regionZ = Math.floorDiv(pcz, TempleLayout.STRUCTURE_SPACING_CHUNKS);
            for (int rx = regionX - 2; rx <= regionX + 2; rx++) {
                for (int rz = regionZ - 2; rz <= regionZ + 2; rz++) {
                    int[] candidate = candidateChunk(rx, rz);
                    int cx = candidate[0];
                    int cz = candidate[1];
                    if (Math.abs(cx - pcx) > 8 || Math.abs(cz - pcz) > 8) {
                        continue;
                    }
                    String id = HeavenlyTempleBuilder.templeIdForChunk(cx, cz);
                    if (data.get(id) != null || data.isRejected(id)) {
                        continue;
                    }
                    if (!chunksLoaded(level, cx, cz)) {
                        continue;
                    }
                    tryGenerate(level, data, id, cx, cz);
                }
            }
        }
    }

    // 区域格 [rx*40, rx*40+39] 内取 0..20 的固定偏移，保证相邻神殿至少相隔 20 个区块
    public static int[] candidateChunk(int regionX, int regionZ) {
        int cell = TempleLayout.STRUCTURE_SPACING_CHUNKS;
        int spread = cell - TempleLayout.STRUCTURE_SEPARATION_CHUNKS;
        int h1 = regionX * 73856093 ^ regionZ * 19349663 ^ 0x5f3759df;
        int h2 = regionX * 83492791 ^ regionZ * 297121507 ^ 0x1b873593;
        int ox = Math.floorMod(h1, spread + 1);
        int oz = Math.floorMod(h2, spread + 1);
        return new int[]{regionX * cell + ox, regionZ * cell + oz};
    }

    private static boolean chunksLoaded(ServerLevel level, int cx, int cz) {
        int r = TempleLayout.GENERATION_CHECK_RADIUS_CHUNKS;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!level.hasChunk(cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean tryGenerate(ServerLevel level, TempleSavedData data, String id, int cx, int cz) {
        int centerX = cx * 16 + 8;
        int centerZ = cz * 16 + 8;
        int margin = 42;
        int maxTop = Integer.MIN_VALUE;
        for (int x = centerX - margin; x <= centerX + margin; x++) {
            for (int z = centerZ - margin; z <= centerZ + margin; z++) {
                int top = topSolidY(level, x, z);
                if (top < 0) {
                    data.reject(id);
                    return false;
                }
                BlockState topState = level.getBlockState(new BlockPos(x, top, z));
                if (!topState.is(Blocks.BEDROCK)) {
                    data.reject(id);
                    return false;
                }
                if (top > maxTop) {
                    maxTop = top;
                }
            }
        }
        int baseY = maxTop + 1;
        // 建筑最高局部 y=60（加高后屋顶尖顶），HEIGHT=62 已留余量；不得超出世界建筑高度
        if (baseY + TempleLayout.HEIGHT + 1 > 256) {
            data.reject(id);
            return false;
        }
        // 确认基岩天花板上方存在完整连续空间（扫描范围内没有高于天花板的方块）
        for (int x = centerX - margin; x <= centerX + margin; x++) {
            for (int z = centerZ - margin; z <= centerZ + margin; z++) {
                for (int y = baseY; y <= baseY + TempleLayout.HEIGHT + 2 && y <= 255; y++) {
                    if (!level.getBlockState(new BlockPos(x, y, z)).isAir()) {
                        data.reject(id);
                        return false;
                    }
                }
            }
        }
        BlockPos center = new BlockPos(centerX, baseY, centerZ);
        TempleState state = data.create(id, center);
        HeavenlyTempleBuilder.build(level, state);
        data.put(state);
        data.markDirtyNow();
        return true;
    }

    // 指令定位用：从指定位置寻找最近的可用候选并强制加载对应 7×7 区块后生成；失败返回 null
    public static BlockPos forceGenerateNearest(ServerLevel level, TempleSavedData data, BlockPos source) {
        int pcx = source.getX() >> 4;
        int pcz = source.getZ() >> 4;
        int baseRx = Math.floorDiv(pcx, TempleLayout.STRUCTURE_SPACING_CHUNKS);
        int baseRz = Math.floorDiv(pcz, TempleLayout.STRUCTURE_SPACING_CHUNKS);
        List<int[]> candidates = new ArrayList<>();
        int regionRadius = 6;
        for (int rx = baseRx - regionRadius; rx <= baseRx + regionRadius; rx++) {
            for (int rz = baseRz - regionRadius; rz <= baseRz + regionRadius; rz++) {
                candidates.add(candidateChunk(rx, rz));
            }
        }
        double sx = source.getX();
        double sz = source.getZ();
        candidates.sort(Comparator.comparingDouble(c -> {
            double dx = (c[0] * 16.0D + 8.0D) - sx;
            double dz = (c[1] * 16.0D + 8.0D) - sz;
            return dx * dx + dz * dz;
        }));
        int attempts = 0;
        for (int[] candidate : candidates) {
            int cx = candidate[0];
            int cz = candidate[1];
            String id = HeavenlyTempleBuilder.templeIdForChunk(cx, cz);
            if (data.get(id) != null || data.isRejected(id)) {
                continue;
            }
            int r = TempleLayout.GENERATION_CHECK_RADIUS_CHUNKS;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    level.getChunk(cx + dx, cz + dz);
                }
            }
            if (tryGenerate(level, data, id, cx, cz)) {
                TempleState state = data.get(id);
                if (state != null) {
                    return state.center;
                }
            }
            attempts++;
            if (attempts >= 16) {
                break;
            }
        }
        return null;
    }

    // 取实际基岩天花板顶部（非空气、非液体、流体以上的最高方块）
    private static int topSolidY(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 160; y >= 96; y--) {
            pos.set(x, y, z);
            BlockState bs = level.getBlockState(pos);
            if (!bs.isAir() && bs.getFluidState().isEmpty()) {
                return y;
            }
        }
        return -1;
    }
}
