package com.seraphim.mod.temple;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

// 「失落的天界圣殿」固定布局：所有坐标均为相对神殿中心（局部原点 y=0 为地基块层，可行走地面 y=1）的偏移。
// 主体 61×61（约 60×60）、高度 62（外墙高 48 + 阶梯屋顶与尖顶）；隐藏房间允许超出主体范围。
public final class TempleLayout {
    private TempleLayout() {}

    public static final int RADIUS = 30;
    public static final int FLOOR2_Y = 13;
    public static final int WALL_TOP_Y = 48;
    public static final int ROOF_Y = 49;
    public static final int HEIGHT = 62;
    public static final int STRUCTURE_SPACING_CHUNKS = 40;
    public static final int STRUCTURE_SEPARATION_CHUNKS = 20;
    public static final int GENERATION_CHECK_RADIUS_CHUNKS = 3;

    // 三个圣印底座（位于中央祭坛周围的三角形）
    public static final int[][] PEDESTALS = {{0, 1, -8}, {-8, 1, 5}, {8, 1, 5}};
    // 六根巨型石柱
    public static final int[][] PILLARS = {{15, 0}, {8, 13}, {-8, 13}, {-15, 0}, {-8, -13}, {8, -13}};
    // 三个净化控制台（位于二层救赎大厅西侧墙面），索引 0=羽翼、1=圣滴、2=圣辉
    public static final int[][] CONSOLES = {{-27, 14, -6}, {-27, 14, 0}, {-27, 14, 6}};
    // 救赎谜题固定答案：三台均需处于状态 3（完全展开 / 纯净 / 完全绽放），线索改为救赎大厅北墙三幅 5×5 画作
    public static final int[] CONSOLE_ANSWER = {3, 3, 3};
    public static final int CONSOLE_STATES = 4;
    // 三幅原版画作（Painting 实体，自定义 Painting Variant）：完全展开羽翼 / 纯净圣滴 / 完全绽放圣辉
    public static final String[] REDEMPTION_PAINTINGS = {
            "wing_purification_full", "teardrop_purification_pure", "radiance_purification_bloom"
    };
    // 画作中心格（5×5，贴于救赎大厅北墙 z=-10 面向南），左=羽翼、中=圣滴、右=圣辉
    public static final int[][] REDEMPTION_PAINTING_POS = {{-26, 18, -10}, {-21, 18, -10}, {-16, 18, -10}};
    public static final int CENTER_MECH_X = -21;
    public static final int CENTER_MECH_Y = 14;
    public static final int CENTER_MECH_Z = 0;

    // 7 个普通宝箱固定位置（索引 6 为远古宝藏室的独特固定奖励宝箱）
    public static final int[][] CHESTS = {
            {9, 1, -26},
            {-24, 1, -18},
            {-24, 1, 18},
            {20, 14, -22},
            {-4, 14, -34},
            {-35, 14, 16},
            {4, 14, 36}
    };
    public static final int ANCIENT_CHEST_INDEX = 6;
    public static final int[] GALLERY_CHEST_INDEX = {3};
    public static final int[] HIDDEN_CHEST_INDEX = {4, 5, 6};

    // 隐藏墙壁机关位置与秘密通道清空范围 [minX,minY,minZ][maxX,maxY,maxZ]（局部坐标）
    public static final int[][] SECRET_MECHANISMS = {
            {0, 15, -29},   // 圣辉回廊北侧隐藏机关 -> 圣辉密室
            {-29, 15, 20},  // 圣辉回廊西侧隐藏机关 -> 失落档案室
            {0, 15, 29}     // 圣辉回廊南侧隐藏机关 -> 远古宝藏室
    };
    // 三处机关正面朝向（面向各自隐藏房间的通道方向）
    public static final Direction[] SECRET_MECHANISM_FACINGS = {
            Direction.NORTH, Direction.WEST, Direction.SOUTH
    };
    // 通道需贯穿主殿 2 格厚外墙（±30、±31 两层）直到隐藏房间内部边界，否则会与房间差一格无法通行
    public static final int[][][] SECRET_PASSAGES = {
            {{-1, 14, -31}, {1, 16, -29}},
            {{-31, 14, 19}, {-29, 16, 21}},
            {{-1, 14, 29}, {1, 16, 31}}
    };
    // 三个隐藏房间内部的圣印/奖励展示点（观测圣印、救赎圣印）
    public static final int[] HOLY_SEAL_DISPLAY = {0, 15, -33};
    public static final int[] REDEMPTION_SEAL_DISPLAY = {-21, 15, 0};
    public static final int[][] HOLY_CHAMBER_BOUNDS = {{-5, 14, -35}, {5, 20, -31}};
    public static final int[][] ARCHIVE_BOUNDS = {{-36, 14, 15}, {-31, 20, 25}};
    public static final int[][] TREASURE_BOUNDS = {{-6, 14, 31}, {6, 20, 37}};
    public static final int[][] REDEMPTION_HALL_BOUNDS = {{-28, 14, -10}, {-13, 22, 10}};
    public static final int[][] JUDGMENT_HALL_BOUNDS = {{13, 1, -10}, {28, 15, 10}};
    public static final int[] PALADIN_SPAWN = {23, 1, 0};
    public static final int[] ALTAR_SUMMON = {0, 6, 0};
    public static final double FIGHT_RADIUS = 64.0D;
    public static final int EMPTY_RESET_TICKS = 6000;
    public static final int RITUAL_TICKS = 300;

    public static BlockPos world(BlockPos center, int lx, int ly, int lz) {
        return center.offset(lx, ly, lz);
    }

    public static BlockPos pedestalPos(BlockPos center, int index) {
        int[] p = PEDESTALS[index];
        return world(center, p[0], p[1], p[2]);
    }

    public static BlockPos pedestalDisplayPos(BlockPos center, int index) {
        int[] p = PEDESTALS[index];
        return world(center, p[0], p[1] + 1, p[2]);
    }

    public static BlockPos altarCenter(BlockPos center) {
        return world(center, ALTAR_SUMMON[0], ALTAR_SUMMON[1], ALTAR_SUMMON[2]);
    }

    public static BlockPos paladinSpawn(BlockPos center) {
        return world(center, PALADIN_SPAWN[0], PALADIN_SPAWN[1], PALADIN_SPAWN[2]);
    }

    public static BlockPos consolePos(BlockPos center, int index) {
        int[] c = CONSOLES[index];
        return world(center, c[0], c[1], c[2]);
    }

    public static BlockPos centerMechanismPos(BlockPos center) {
        return world(center, CENTER_MECH_X, CENTER_MECH_Y, CENTER_MECH_Z);
    }

    public static BlockPos holySealDisplayPos(BlockPos center) {
        return world(center, HOLY_SEAL_DISPLAY[0], HOLY_SEAL_DISPLAY[1], HOLY_SEAL_DISPLAY[2]);
    }

    public static BlockPos redemptionSealDisplayPos(BlockPos center) {
        return world(center, REDEMPTION_SEAL_DISPLAY[0], REDEMPTION_SEAL_DISPLAY[1], REDEMPTION_SEAL_DISPLAY[2]);
    }

    public static BlockPos chestPos(BlockPos center, int index) {
        int[] c = CHESTS[index];
        return world(center, c[0], c[1], c[2]);
    }

    public static BlockPos secretMechanismPos(BlockPos center, int index) {
        int[] m = SECRET_MECHANISMS[index];
        return world(center, m[0], m[1], m[2]);
    }

    public static boolean matchesLocal(BlockPos center, BlockPos pos, int lx, int ly, int lz) {
        return pos.getX() - center.getX() == lx && pos.getY() - center.getY() == ly && pos.getZ() - center.getZ() == lz;
    }

    public static boolean inWorldBox(BlockPos center, int[][] bounds, BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dy = pos.getY() - center.getY();
        int dz = pos.getZ() - center.getZ();
        int[] min = bounds[0];
        int[] max = bounds[1];
        return dx >= min[0] && dx <= max[0] && dy >= min[1] && dy <= max[1] && dz >= min[2] && dz <= max[2];
    }

    public static boolean inTempleArea(BlockPos center, BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dy = pos.getY() - center.getY();
        int dz = pos.getZ() - center.getZ();
        return dx >= -38 && dx <= 38 && dz >= -38 && dz <= 38 && dy >= -2 && dy <= 64;
    }

    public static boolean inPaladinHall(BlockPos center, BlockPos pos) {
        return inWorldBox(center, JUDGMENT_HALL_BOUNDS, pos);
    }

    public static AABB hallBox(BlockPos center, int[][] bounds) {
        int[] min = bounds[0];
        int[] max = bounds[1];
        return new AABB(
                center.getX() + min[0], center.getY() + min[1], center.getZ() + min[2],
                center.getX() + max[0] + 1.0D, center.getY() + max[1] + 1.0D, center.getZ() + max[2] + 1.0D);
    }

    public static boolean inFightRadius(BlockPos center, Player player) {
        BlockPos altar = altarCenter(center);
        double dx = player.getX() - (altar.getX() + 0.5D);
        double dy = player.getY() - altar.getY();
        double dz = player.getZ() - (altar.getZ() + 0.5D);
        return dx * dx + dy * dy + dz * dz <= FIGHT_RADIUS * FIGHT_RADIUS;
    }
}
