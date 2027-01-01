package com.seraphim.mod.temple;

import com.seraphim.mod.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// 根据固定布局在基岩天花板上方的真实地形基准高度上一次性搭建神殿主体与隐藏房间；
// 随机装饰使用神殿 ID 派生的固定种子，生成后写入方块与存档，不会因区块重载重新随机。
public final class HeavenlyTempleBuilder {
    private HeavenlyTempleBuilder() {}

    private static final BlockState WALL = Blocks.QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState FLOOR = Blocks.QUARTZ_BRICKS.defaultBlockState();
    private static final BlockState FLOOR_ALT = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState TRIM = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState GOLD = Blocks.GOLD_BLOCK.defaultBlockState();
    private static final BlockState YELLOW_TERRA = Blocks.YELLOW_TERRACOTTA.defaultBlockState();
    private static final BlockState PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState();
    private static final BlockState LIGHT = Blocks.SEA_LANTERN.defaultBlockState();
    private static final BlockState GLASS = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
    private static final BlockState BROKEN = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    private static final BlockState ERODE_RED = Blocks.RED_CONCRETE.defaultBlockState();
    private static final BlockState ERODE_DARK = Blocks.BLACKSTONE.defaultBlockState();
    private static final BlockState ERODE_TERRA = Blocks.RED_TERRACOTTA.defaultBlockState();

    public static String templeIdForChunk(int cx, int cz) {
        return "temple_" + cx + "_" + cz;
    }

    public static void build(ServerLevel level, TempleState state) {
        BlockPos center = state.center;
        Random random = new Random(center.getX() * 341873128712L ^ center.getZ() * 132897987541L ^ 0x5E4A9F1DL);
        int r = TempleLayout.RADIUS;

        // 主体地基与一层地面
        fill(level, center, -r, 0, -r, r, 0, r, FLOOR);
        // 外圈底座装饰
        ring(level, center, r + 1, 0, TRIM);

        // 外墙（2 格厚，y=1..38）
        int wallTop = TempleLayout.WALL_TOP_Y;
        for (int y = 1; y <= wallTop; y++) {
            for (int i = -r; i <= r; i++) {
                set(level, center, i, y, -r, WALL);
                set(level, center, i, y, -r - 1, WALL);
                set(level, center, i, y, r, WALL);
                set(level, center, i, y, r + 1, WALL);
                set(level, center, -r, y, i, WALL);
                set(level, center, -r - 1, y, i, WALL);
                set(level, center, r, y, i, WALL);
                set(level, center, r + 1, y, i, WALL);
            }
        }
        // 外墙金色腰线与窗带（加高后分三层高窗，层间以金色腰带分隔）
        for (int i = -r; i <= r; i++) {
            for (int side = 0; side < 4; side++) {
                int wx = sideCoordX(side, i, r + 1);
                int wz = sideCoordZ(side, i, r + 1);
                set(level, center, wx, 8, wz, GOLD);
                set(level, center, wx, 27, wz, GOLD);
                set(level, center, wx, 37, wz, GOLD);
                set(level, center, wx, 47, wz, GOLD);
                if (Math.abs(i) % 6 < 2 && Math.abs(i) > 3) {
                    int ix = sideCoordX(side, i, r);
                    int iz = sideCoordZ(side, i, r);
                    for (int y = 15; y <= 24; y++) {
                        set(level, center, ix, y, iz, GLASS);
                    }
                    for (int y = 29; y <= 35; y++) {
                        set(level, center, ix, y, iz, GLASS);
                    }
                    for (int y = 40; y <= 46; y++) {
                        set(level, center, ix, y, iz, GLASS);
                    }
                }
            }
        }

        // 二层楼板：中央 [-10,10] 挑空 + 东侧审判大厅挑空 + 南侧楼梯井挑空
        for (int x = -r + 1; x <= r - 1; x++) {
            for (int z = -r + 1; z <= r - 1; z++) {
                boolean centralHole = Math.abs(x) <= 10 && Math.abs(z) <= 10;
                boolean judgmentHole = x >= 12 && z >= -11 && z <= 11;
                boolean stairWest = x >= -25 && x <= -23 && z >= 12 && z <= 25;
                boolean stairEast = x >= 23 && x <= 25 && z >= 12 && z <= 25;
                if (!centralHole && !judgmentHole && !stairWest && !stairEast) {
                    set(level, center, x, TempleLayout.FLOOR2_Y, z, ((x + z) & 7) == 0 ? FLOOR_ALT : FLOOR);
                }
            }
        }
        // 二层回廊栏杆（围绕中央挑空，留出通道缺口）
        for (int i = -10; i <= 10; i++) {
            if (Math.abs(i) > 3) {
                set(level, center, i, 14, -11, TRIM);
                set(level, center, i, 14, 11, TRIM);
                set(level, center, -11, 14, i, TRIM);
                set(level, center, 11, 14, i, TRIM);
            }
        }

        // 屋顶多层阶梯式结构（随墙体加高整体上移）
        fill(level, center, -r - 1, TempleLayout.ROOF_Y, -r - 1, r + 1, TempleLayout.ROOF_Y, r + 1, WALL);
        fill(level, center, -28, 50, -28, 28, 50, 28, FLOOR);
        fill(level, center, -23, 51, -23, 23, 51, 23, WALL);
        fill(level, center, -17, 52, -17, 17, 52, 17, FLOOR);
        fill(level, center, -11, 53, -11, 11, 53, 11, WALL);
        fill(level, center, -6, 54, -6, 6, 54, 6, FLOOR);
        fill(level, center, -3, 55, -3, 3, 55, 3, GOLD);
        // 中央金色装饰尖顶
        for (int y = 56; y <= 60; y++) {
            set(level, center, 0, y, -1, GOLD);
            set(level, center, 0, y, 0, GOLD);
            set(level, center, 0, y, 1, GOLD);
        }
        set(level, center, 0, 60, 0, LIGHT);

        // 六根巨型石柱
        for (int[] p : TempleLayout.PILLARS) {
            for (int y = 1; y <= 22; y++) {
                set(level, center, p[0], y, p[1], PILLAR);
                set(level, center, p[0] + (p[0] > 0 ? 1 : -1) * (p[1] == 0 ? 0 : 0), y, p[1], PILLAR);
            }
            set(level, center, p[0], 1, p[1], GOLD);
            set(level, center, p[0], 12, p[1], GOLD);
            set(level, center, p[0], 22, p[1], GOLD);
            // 柱顶灯
            set(level, center, p[0], 22, p[1] + 1, LIGHT);
            set(level, center, p[0], 22, p[1] - 1, LIGHT);
        }

        // 中央圆形阶梯祭坛
        for (int y = 1; y <= 5; y++) {
            int radius = 7 - y;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + z * z <= radius * radius) {
                        BlockState bs = (x * x + z * z == radius * radius) ? TRIM : (y >= 4 ? FLOOR_ALT : FLOOR);
                        set(level, center, x, y, z, bs);
                    }
                }
            }
        }
        set(level, center, 0, 5, 0, GOLD);
        // 祭坛四角金柱灯
        for (int[] c : new int[][]{{-5, -5}, {5, -5}, {-5, 5}, {5, 5}}) {
            set(level, center, c[0], 2, c[1], PILLAR);
            set(level, center, c[0], 3, c[1], GOLD);
            set(level, center, c[0], 4, c[1], LIGHT);
        }

        // 三个圣印底座：专用黑白机械方块 + 金边
        BlockState pedestalState = ModBlocks.SEAL_PEDESTAL.get().defaultBlockState();
        for (int[] p : TempleLayout.PEDESTALS) {
            set(level, center, p[0], 1, p[2], pedestalState);
            set(level, center, p[0] + 1, 1, p[2], GOLD);
            set(level, center, p[0] - 1, 1, p[2], GOLD);
            set(level, center, p[0], 1, p[2] + 1, GOLD);
            set(level, center, p[0], 1, p[2] - 1, GOLD);
        }

        // 主入口大厅（北侧）：侧墙、门洞、侧翼
        for (int z = -28; z <= -13; z++) {
            for (int y = 1; y <= 12; y++) {
                if (!(z >= -16 && y <= 7)) {
                    set(level, center, -11, y, z, WALL);
                }
                set(level, center, 11, y, z, WALL);
            }
        }
        // 入口与中央大厅之间的隔墙，中间 7 格宽门洞
        for (int x = -11; x <= 11; x++) {
            for (int y = 1; y <= 12; y++) {
                if (!(Math.abs(x) <= 3 && y <= 7)) {
                    set(level, center, x, y, -13, WALL);
                }
            }
        }
        // 正门门洞（北外墙 z=-29/-30）
        for (int x = -3; x <= 3; x++) {
            for (int y = 1; y <= 7; y++) {
                set(level, center, x, y, -r, Blocks.AIR.defaultBlockState());
                set(level, center, x, y, -r - 1, Blocks.AIR.defaultBlockState());
            }
        }
        // 正门框与门廊
        for (int x = -4; x <= 4; x++) {
            for (int y = 1; y <= 9; y++) {
                if (Math.abs(x) == 4 || y == 8 || y == 9) {
                    set(level, center, x, y, -r - 1, y >= 8 ? GOLD : TRIM);
                }
            }
        }
        // 正门外宏伟阶梯与平台（不向下破坏任何地形，只在已确认基岩上方的空间搭建）
        fill(level, center, -10, 0, -r - 1, 10, 0, -r - 7, FLOOR);
        for (int i = 0; i <= 3; i++) {
            fill(level, center, -8 + i, 0, -r - 8 - i, 8 - i, 0, -r - 8 - i, TRIM);
        }
        // 正门两侧金柱
        for (int sx : new int[]{-8, 8}) {
            for (int y = 1; y <= 8; y++) {
                set(level, center, sx, y, -r - 1, y == 8 ? GOLD : PILLAR);
            }
            set(level, center, sx, 9, -r - 1, LIGHT);
        }

        // 审判大厅（东侧一层，双层挑空 15 高）
        int hallCeil = 16;
        fill(level, center, 12, hallCeil, -11, r, hallCeil, 11, WALL);
        for (int z = -11; z <= 11; z++) {
            for (int y = 1; y <= 15; y++) {
                boolean door = Math.abs(z) <= 3 && y <= 6;
                if (!door) {
                    set(level, center, 12, y, z, WALL);
                }
            }
        }
        for (int x = 12; x <= r; x++) {
            for (int y = 1; y <= 15; y++) {
                set(level, center, x, y, -11, WALL);
                set(level, center, x, y, 11, WALL);
            }
        }
        // 审判大厅内部石柱、战斗圆环与圣骑士守护区
        for (int z : new int[]{-6, 6}) {
            for (int y = 1; y <= 15; y++) {
                set(level, center, 17, y, z, PILLAR);
                set(level, center, 26, y, z, PILLAR);
            }
            set(level, center, 17, 1, z, GOLD);
            set(level, center, 26, 1, z, GOLD);
        }
        for (int x = 15; x <= 27; x++) {
            for (int z = -8; z <= 8; z++) {
                double dx = x - 22.0D;
                double dz = z;
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 6.5 && d >= 5.6) {
                    set(level, center, x, 1, z, GOLD);
                } else if (d <= 5.6 && ((x + z) & 3) == 0) {
                    set(level, center, x, 1, z, FLOOR_ALT);
                }
            }
        }
        // 圣骑士守护王座基座
        fill(level, center, 26, 1, -2, 27, 1, 2, TRIM);
        set(level, center, 27, 2, 0, GOLD);
        set(level, center, 26, 2, -2, LIGHT);
        set(level, center, 26, 2, 2, LIGHT);
        // 大厅壁画与旗帜感装饰
        for (int z = -9; z <= 9; z += 3) {
            set(level, center, r, 10, z, GOLD);
            set(level, center, r, 11, z, GOLD);
            set(level, center, r, 9, z, LIGHT);
        }

        // 西侧一层侧廊与隔墙
        for (int z = -11; z <= 11; z++) {
            for (int y = 1; y <= 12; y++) {
                boolean door = Math.abs(z) <= 2 && y <= 6;
                if (!door) {
                    set(level, center, -12, y, z, WALL);
                }
            }
        }
        for (int x = -r; x <= -12; x++) {
            for (int y = 1; y <= 12; y++) {
                set(level, center, x, y, -11, WALL);
                set(level, center, x, y, 11, WALL);
            }
        }
        // 西侧侧廊照明与装饰
        for (int z : new int[]{-8, 8}) {
            set(level, center, -22, 6, z, LIGHT);
            set(level, center, -22, 1, z, GOLD);
        }

        // 二层救赎大厅：仍可看出原本白金色风格，但局部被暗红侵蚀
        for (int z = -11; z <= 11; z++) {
            for (int y = 14; y <= wallTop; y++) {
                boolean door = Math.abs(z) <= 2 && y <= 17;
                if (!door) {
                    set(level, center, -13, y, z, WALL);
                }
            }
        }
        for (int x = -r; x <= -13; x++) {
            for (int y = 14; y <= wallTop; y++) {
                set(level, center, x, y, -11, WALL);
                set(level, center, x, y, 11, WALL);
            }
        }
        // 救赎大厅中央符文机关基座
        fill(level, center, -23, 14, -2, -19, 14, 2, TRIM);
        for (int[] c : new int[][]{{-23, -2}, {-19, -2}, {-23, 2}, {-19, 2}}) {
            set(level, center, c[0], 15, c[1], PILLAR);
            set(level, center, c[0], 16, c[1], GOLD);
        }
        set(level, center, TempleLayout.CENTER_MECH_X, TempleLayout.CENTER_MECH_Y,
                TempleLayout.CENTER_MECH_Z, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        // 三个净化控制台（羽翼/圣滴/圣辉，默认状态 0，可右键循环状态）
        for (int i = 0; i < TempleLayout.CONSOLES.length; i++) {
            int[] c = TempleLayout.CONSOLES[i];
            set(level, center, c[0], c[1], c[2], TempleManager.consoleState(i, 0));
            set(level, center, c[0] + 1, c[1] - 1, c[2], GOLD);
        }
        // 暗红侵蚀：只在救赎大厅及附近墙地分布，保持建筑主体白金
        for (int i = 0; i < 180; i++) {
            int x = -r + random.nextInt(16);
            int z = -10 + random.nextInt(21);
            int y = 14 + random.nextInt(8);
            BlockState bs = random.nextInt(4) == 0 ? ERODE_RED : (random.nextInt(3) == 0 ? ERODE_DARK : ERODE_TERRA);
            setIfWallOrFloor(level, center, x, y, z, bs);
        }
        for (int i = 0; i < 24; i++) {
            int x = -28 + random.nextInt(15);
            int z = -10 + random.nextInt(21);
            setIfWallOrFloor(level, center, x, 13, z, random.nextBoolean() ? ERODE_DARK : ERODE_TERRA);
        }
        // 救赎大厅北墙三幅 5×5 原版画作线索（完全展开羽翼 / 完全纯净圣滴 / 完全绽放圣辉）
        ensureRedemptionPaintings(level, center);

        // 南侧楼梯（两座对称）：从一层 z=12..24 升到二层
        for (int sx : new int[]{-24, 24}) {
            for (int i = 0; i <= 12; i++) {
                for (int dx = -1; dx <= 1; dx++) {
                    set(level, center, sx + dx, 1 + i, 12 + i, (i % 3 == 0) ? TRIM : FLOOR);
                }
            }
            // 楼梯扶手
            for (int i = 0; i <= 12; i++) {
                set(level, center, sx - 2, 2 + i, 12 + i, GOLD);
                set(level, center, sx + 2, 2 + i, 12 + i, GOLD);
            }
        }

        // 二层回廊壁画（内墙面上用白/金/淡灰玻璃与石英拼出天界图案；北墙由天界之眼+四观星龛主题浮雕墙替换）
        for (int i = -24; i <= 24; i += 4) {
            if (Math.abs(i) < 12) continue;
            paintMural(level, center, i, 15, 28, true, random);
            paintMural(level, center, 28, 15, i, false, random);
            paintMural(level, center, -29, 15, i, false, random);
        }

        // 三个隐藏房间（允许少量超出主体）
        buildHiddenRoom(level, center, -5, 5, -35, -31, 13, 22, true);
        buildHiddenRoom(level, center, -36, -31, 15, 25, 13, 22, false);
        buildHiddenRoom(level, center, -6, 6, 31, 37, 13, 22, false);
        // 隐藏墙面机关方块（专用黑白机械方块，可右键开启/关闭秘密通道），先恢复封闭状态
        for (int i = 0; i < TempleLayout.SECRET_MECHANISMS.length; i++) {
            int[] m = TempleLayout.SECRET_MECHANISMS[i];
            BlockState mechanismState = ModBlocks.SECRET_MECHANISM.get().defaultBlockState()
                    .setValue(com.seraphim.mod.block.SecretMechanismBlock.FACING, TempleLayout.SECRET_MECHANISM_FACINGS[i]);
            set(level, center, m[0], m[1], m[2], mechanismState);
        }
        // 圣辉回廊北墙主题浮雕墙（天界之眼 + 四座观星龛）；在隐藏房间与机关放置之后写入，不改动机关与门洞
        buildCelestialObservationWall(level, center);

        // 回廊与房间照明
        for (int x : new int[]{-20, -10, 0, 10, 20}) {
            for (int z : new int[]{-22, 22}) {
                set(level, center, x, 13, z, LIGHT);
            }
        }
        for (int z : new int[]{-18, -6, 6, 18}) {
            set(level, center, 22, 13, z, LIGHT);
            set(level, center, -22, 13, z, LIGHT);
        }
        // 一层大厅照明
        for (int x : new int[]{-8, 0, 8}) {
            for (int z : new int[]{-8, 8}) {
                if (x == 0 && z == 8) continue;
                set(level, center, x, 1, z, LIGHT);
            }
        }
        // 装饰性局部破损与暗红侵蚀（固定随机，不覆盖功能方块与通道）
        for (int i = 0; i < 260; i++) {
            int x = -r + random.nextInt(2 * r + 1);
            int z = -r + random.nextInt(2 * r + 1);
            int y = 1 + random.nextInt(22);
            if (Math.abs(x) == r || Math.abs(z) == r) {
                BlockPos pos = TempleLayout.world(center, x, y, z);
                if (level.getBlockState(pos).is(Blocks.QUARTZ_BLOCK)) {
                    BlockState bs = random.nextInt(5) == 0 ? BROKEN : (random.nextInt(3) == 0 ? FLOOR_ALT : WALL);
                    level.setBlock(pos, bs, 2);
                }
            }
        }
        // 入口大厅天使雕像（原版方块拼装 + 金盔甲架）
        buildAngelStatue(level, center, -8, 1, -22);
        buildAngelStatue(level, center, 8, 1, -22);
        buildAngelStatue(level, center, -10, 1, 0);
        buildAngelStatue(level, center, 10, 1, 0);

        // 审判大厅入口两侧旗帜与仪式火炬
        for (int z : new int[]{-7, 7}) {
            set(level, center, 13, 2, z, GOLD);
            set(level, center, 13, 3, z, LIGHT);
        }

        // 固定宝箱（7 个）：位置固定，内容直接写入方块实体，开启后由原版箱子 NBT 永久保存
        for (int i = 0; i < TempleLayout.CHESTS.length; i++) {
            placeChest(level, center, i, random);
        }
        // 失落档案室：书架、讲台与可阅读的天界历史书
        buildArchive(level, center);

        // 祭坛四周初始照明（仪式时才由演出控制视觉）
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0D;
            set(level, center, (int) Math.round(Math.cos(a) * 9.0D), 1, (int) Math.round(Math.sin(a) * 9.0D),
                    LIGHT);
        }

        state.generated = true;
    }

    // 救赎大厅北墙三幅 5×5 原版画作（Painting 实体 + 自定义 Painting Variant）：
    // 左=完全展开羽翼、中=完全纯净圣滴、右=完全绽放圣辉；已存在则跳过，旧存档会先清除原符文柱线索再挂画。
    public static void ensureRedemptionPaintings(ServerLevel level, BlockPos center) {
        var variants = level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT);
        for (int i = 0; i < TempleLayout.REDEMPTION_PAINTINGS.length; i++) {
            ResourceLocation assetId = ResourceLocation.fromNamespaceAndPath(
                    com.seraphim.mod.SeraphimMod.MOD_ID, TempleLayout.REDEMPTION_PAINTINGS[i]);
            var holder = variants.getHolder(ResourceKey.create(Registries.PAINTING_VARIANT, assetId));
            if (holder.isEmpty()) {
                continue;
            }
            int[] p = TempleLayout.REDEMPTION_PAINTING_POS[i];
            BlockPos pos = TempleLayout.world(center, p[0], p[1], p[2]);
            AABB search = new AABB(pos).inflate(2.6D, 2.6D, 1.5D);
            boolean exists = !level.getEntitiesOfClass(Painting.class, search,
                    e -> e.isAlive() && e.getVariant().value().assetId().equals(assetId)).isEmpty();
            if (exists) {
                continue;
            }
            // 清理画作所在墙面内侧的空气格（旧存档此处有已废弃的金色符文柱线索）
            for (int lx = -28; lx <= -14; lx++) {
                for (int ly = 14; ly <= 21; ly++) {
                    BlockPos clearPos = TempleLayout.world(center, lx, ly, -10);
                    if (!level.getBlockState(clearPos).isAir()) {
                        level.setBlock(clearPos, Blocks.AIR.defaultBlockState(), 2);
                    }
                    // 保证画作背后 z=-11 的支撑墙为实心石英
                    BlockPos supportPos = TempleLayout.world(center, lx, ly, -11);
                    if (ly >= p[1] - 2 && ly <= p[1] + 2 && lx >= p[0] - 2 && lx <= p[0] + 2
                            && !level.getBlockState(supportPos).isSolid()) {
                        level.setBlock(supportPos, WALL, 2);
                    }
                }
            }
            Painting painting = new Painting(level, pos, Direction.SOUTH, holder.get());
            if (painting.survives()) {
                level.addFreshEntity(painting);
            }
        }
    }

    private static void buildHiddenRoom(ServerLevel level, BlockPos center, int minX, int maxX,
                                        int minZ, int maxZ, int floorY, int ceilY, boolean openNorth) {
        fill(level, center, minX, floorY, minZ, maxX, floorY, maxZ, FLOOR);
        // 四周墙与顶
        for (int x = minX - 1; x <= maxX + 1; x++) {
            for (int y = floorY + 1; y <= ceilY; y++) {
                set(level, center, x, y, minZ - 1, WALL);
                set(level, center, x, y, maxZ + 1, WALL);
            }
        }
        for (int z = minZ - 1; z <= maxZ + 1; z++) {
            for (int y = floorY + 1; y <= ceilY; y++) {
                set(level, center, minX - 1, y, z, WALL);
                set(level, center, maxX + 1, y, z, WALL);
            }
        }
        fill(level, center, minX - 1, ceilY, minZ - 1, maxX + 1, ceilY, maxZ + 1, WALL);
        // 内部墙面金色饰条与照明
        set(level, center, minX, ceilY - 2, minZ, LIGHT);
        set(level, center, maxX, ceilY - 2, maxZ, LIGHT);
        set(level, center, minX, ceilY - 2, maxZ, LIGHT);
        set(level, center, maxX, ceilY - 2, minZ, LIGHT);
    }

    private static void buildArchive(ServerLevel level, BlockPos center) {
        // 书架围合
        int ax = -34;
        for (int z = 17; z <= 23; z += 2) {
            for (int y = 14; y <= 16; y++) {
                set(level, center, ax - 2, y, z, Blocks.BOOKSHELF.defaultBlockState());
            }
        }
        for (int x = -34; x <= -32; x++) {
            for (int y = 14; y <= 16; y++) {
                set(level, center, x, y, 24, Blocks.BOOKSHELF.defaultBlockState());
            }
        }
        // 讲台与成书：必须把 HAS_BOOK 设为 true，否则讲台模型不显示书且右键无法打开阅读界面（LecternBlockEntity.setBook 不更新该状态）
        BlockPos lecternPos = TempleLayout.world(center, -33, 14, 20);
        level.setBlock(lecternPos, Blocks.LECTERN.defaultBlockState()
                .setValue(LecternBlock.FACING, Direction.EAST)
                .setValue(LecternBlock.HAS_BOOK, true), 3);
        if (level.getBlockEntity(lecternPos) instanceof LecternBlockEntity lectern) {
            lectern.setBook(createArchiveBook(), null);
        }
        // 讲台旁书架上的装饰书堆（与书架同高 y=14 落地摆放）
        set(level, center, -33, 14, 18, Blocks.BOOKSHELF.defaultBlockState());
        set(level, center, -33, 14, 22, Blocks.BOOKSHELF.defaultBlockState());
    }

    public static ItemStack createArchiveBook() {
        return createWrittenBook("天界圣殿纪事", "失落的天界史官",
                "这里曾是炽天使守望众生的圣殿。三枚圣印镇守着观测、审判与救赎三重试炼。",
                "后来神殿失落于下界之上，圣印的力量也随之散落。唯有重新完成三重试炼，方能再次唤醒炽天使。");
    }

    private static ItemStack createWrittenBook(String title, String author, String... pageTexts) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        ListTag pages = new ListTag();
        java.util.List<Filterable<Component>> pageList = new java.util.ArrayList<>();
        for (String text : pageTexts) {
            pages.add(StringTag.valueOf(text));
            pageList.add(Filterable.passThrough(Component.literal(text)));
        }
        WrittenBookContent content = new WrittenBookContent(
                Filterable.passThrough(title), author, 0, pageList, true);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
        // 同时写入 CUSTOM_DATA 以兼容旧版读取逻辑
        CompoundTag tag = new CompoundTag();
        tag.putString("title", title);
        tag.putString("author", author);
        tag.put("pages", pages);
        stack.set(DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
        return stack;
    }

    private static void placeChest(ServerLevel level, BlockPos center, int index, Random random) {
        int[] c = TempleLayout.CHESTS[index];
        BlockPos pos = TempleLayout.world(center, c[0], c[1], c[2]);
        Direction facing = index == 0 || index == 1 || index == 2 ? Direction.SOUTH : Direction.NORTH;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3);
        if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            if (index == TempleLayout.ANCIENT_CHEST_INDEX) {
                chest.setItem(0, new ItemStack(Items.NETHERITE_INGOT, 4));
                chest.setItem(1, new ItemStack(Items.GOLD_BLOCK, 8));
                ItemStack crystal = new ItemStack(com.seraphim.mod.registry.ModItems.CHAOS_CRYSTAL.get(), 12);
                chest.setItem(2, crystal);
                ItemStack book = createWrittenBook("远古宝藏室的馈赠", "失落的天界守藏官",
                        "若你读到这段文字，说明三重试炼已再次被完成。",
                        "愿观测之眼不惑，审判之剑不偏，救赎之心不灭。");
                chest.setItem(3, book);
                chest.setItem(4, new ItemStack(Items.DIAMOND, 6));
            } else {
                // 普通宝箱：原版稀有材料、附魔装备与已有模组物品
                chest.setItem(0, new ItemStack(Items.IRON_INGOT, 8 + random.nextInt(9)));
                chest.setItem(1, new ItemStack(Items.GOLD_INGOT, 4 + random.nextInt(6)));
                chest.setItem(2, new ItemStack(Items.DIAMOND, 2 + random.nextInt(4)));
                chest.setItem(3, new ItemStack(com.seraphim.mod.registry.ModItems.CHAOS_CRYSTAL.get(), 2 + random.nextInt(4)));
                if (random.nextInt(3) != 0) {
                    chest.setItem(4, createEnchantedBook(level, random));
                }
                chest.setItem(5, new ItemStack(Items.GOLDEN_APPLE, 1 + random.nextInt(3)));
            }
        }
    }

    private static final List<ResourceKey<Enchantment>> CHEST_BOOK_ENCHANTMENTS = List.of(
            Enchantments.PROTECTION, Enchantments.FIRE_PROTECTION, Enchantments.FEATHER_FALLING,
            Enchantments.RESPIRATION, Enchantments.THORNS, Enchantments.DEPTH_STRIDER,
            Enchantments.SWIFT_SNEAK, Enchantments.SHARPNESS, Enchantments.SMITE,
            Enchantments.KNOCKBACK, Enchantments.FIRE_ASPECT, Enchantments.LOOTING,
            Enchantments.EFFICIENCY, Enchantments.UNBREAKING, Enchantments.FORTUNE,
            Enchantments.SILK_TOUCH, Enchantments.POWER, Enchantments.PUNCH,
            Enchantments.FLAME, Enchantments.LOYALTY, Enchantments.IMPALING,
            Enchantments.QUICK_CHARGE, Enchantments.PIERCING, Enchantments.MULTISHOT,
            Enchantments.MENDING);

    // 1.21.1 的附魔书附魔存放在 STORED_ENCHANTMENTS 组件中，new ItemStack(ENCHANTED_BOOK) 默认为空书
    private static ItemStack createEnchantedBook(ServerLevel level, Random random) {
        ItemStack stack = new ItemStack(Items.ENCHANTED_BOOK);
        HolderGetter<Enchantment> registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        List<ResourceKey<Enchantment>> pool = new ArrayList<>(CHEST_BOOK_ENCHANTMENTS);
        int count = 1 + random.nextInt(2);
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            ResourceKey<Enchantment> key = pool.remove(random.nextInt(pool.size()));
            Holder<Enchantment> enchantment = registry.getOrThrow(key);
            int maxLevel = enchantment.value().getMaxLevel();
            mutable.set(enchantment, 1 + random.nextInt(maxLevel));
        }
        stack.set(DataComponents.STORED_ENCHANTMENTS, mutable.toImmutable());
        return stack;
    }

    private static void buildAngelStatue(ServerLevel level, BlockPos center, int lx, int ly, int lz) {
        set(level, center, lx, ly, lz, TRIM);
        set(level, center, lx, ly + 1, lz, PILLAR);
        set(level, center, lx + 1, ly + 1, lz, WALL);
        set(level, center, lx - 1, ly + 1, lz, WALL);
        set(level, center, lx, ly + 2, lz, GOLD);
        set(level, center, lx, ly + 3, lz, LIGHT);
        ArmorStand stand = new ArmorStand(level,
                center.getX() + lx + 0.5D, center.getY() + ly + 1.0D, center.getZ() + lz + 0.5D);
        stand.setNoGravity(true);
        stand.setInvulnerable(true);
        stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.GOLDEN_CHESTPLATE));
        stand.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
        stand.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
        stand.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
        level.addFreshEntity(stand);
    }

    // ===== 圣辉回廊北墙：天界之眼与四座观星龛主题浮雕墙（加高后 y=14..48，35 行 × 59 列） =====
    // 五行字符图均为 35 行 × 59 列：行序 y=48→14，列序 x=-29→29；'_' 表示该层不改动/留空
    // 符号：Q 石英块 / S 平滑石英 / X 白色混凝土 / C 錾制石英 / P 石英柱 / G 金块 / Y 黄色陶瓦 / L 海晶灯 / N 青金石块 / W 白色染色玻璃 / b 淡蓝色染色玻璃
    // PLANE(z=-29) 主平面；RELIEF(z=-28) 凸出 1 格浮雕；RELIEF2(z=-27) 凸出 2 格浮雕；
    // RECESS(z=-30) 壁龛内凹层（'.' 为挖空）；BACK(z=-31) 龛底（'.' 为打穿露出外侧）
    // 中央门洞 x=-1..1,y14..16 保持空位给机关与通道；|x|<=6 且 y<=22 为圣辉密室墙体，z=-30/-31 不做任何改动
    // 天界之眼中心 (0,38)：21 宽 × 13 高杏仁形，金眼睑 + 白色混凝土眼白 + 青金石虹膜 + 海晶灯瞳孔；y45..46 为眼顶放射冠饰
    // 上区两侧 x=±22 为星芒菱窗（中心 y=38）；四座观星龛中心 x=-22/-11/11/22：宽 9 高 14，深蓝夜空龛底 + 悬浮金四角星（海晶灯核心）
    // 最右侧第 4 座（x=22）龛内星核与龛顶星徽核心挖空打穿、无发光方块
    private static final String[] CELESTIAL_WALL_PLANE = {
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQXXXQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQNQQQQQQQQQQQQQQQQQQXXXXXXXQQQQQQQQQQQQQQQQQQNQQQQQQQ",
            "QQQQQQNNNQQQQQQQQQQQQQQQXXXXXXXXXXXQQQQQQQQQQQQQQQNNNQQQQQQ",
            "QQQQQNNNNNQQQQQQQQQQQQXXXXXXXXXXXXXXXQQQQQQQQQQQQNNNNNQQQQQ",
            "QQQQNNNNNNNQQQQQQQQQXXXXXXXXXXXXXXXXXXXQQQQQQQQQNNNNNNNQQQQ",
            "QQQNNNNNNNNNQQQQQQQXXXXXXXXXXXXXXXXXXXXXQQQQQQQNNNNNNNNNQQQ",
            "QQNNNNNNNNNNNQQQQQQXXXXXXXXXXXXXXXXXXXXXQQQQQQNNNNNNNNNNNQQ",
            "QQQNNNNNNNNNQQQQQQQXXXXXXXXXXXXXXXXXXXXXQQQQQQQNNNNNNNNNQQQ",
            "QQQQNNNNNNNQQQQQQQQQXXXXXXXXXXXXXXXXXXXQQQQQQQQQNNNNNNNQQQQ",
            "QQQQQNNNNNQQQQQQQQQQQQXXXXXXXXXXXXXXXQQQQQQQQQQQQNNNNNQQQQQ",
            "QQQQQQNNNQQQQQQQQQQQQQQQXXXXXXXXXXXQQQQQQQQQQQQQQQNNNQQQQQQ",
            "QQQQQQQNQQQQQQQQQQQQQQQQQQXXXXXXXQQQQQQQQQQQQQQQQQQNQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQXXXQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ_QQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQCQCQQQQQQQQCQCQQQQQQQQCQCQQQQQQQQCQCQQQQQQQQCQCQQQQQQ",
            "QQQQQCQ_QCQQQQQQCQ_QCQQQQQQCQQQCQQQQQQCQ_QCQQQQQQCQ_QCQQQQQ",
            "QQQQCQ___QCQQQQCQ___QCQQQQQQQQQQQQQQQCQ___QCQQQQCQ___QCQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQQQQQQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQQQQQQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQQQQQQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQQQQQQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQQQQQQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQ_____QQQQQQ_____QQQQQQQ___QQQQQQQ_____QQQQQQ_____QQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQ___QQQQQQQQQQQQQQQQQQQQQQQQQQQQ",
            "QQQQQQQQQQQQQQQQQQQQQQQQQQQQ___QQQQQQQQQQQQQQQQQQQQQQQQQQQQ"
    };

    private static final String[] CELESTIAL_WALL_RELIEF = {
            "_____________G_______________________________G_____________",
            "__CCCCCCCCCCCGCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCGCCCCCCCCCCC__",
            "_C___________G_____G_____G_______G_____G_____G___________C_",
            "_C___________C______Y_____Y__G__Y_____Y______C___________C_",
            "_C___________C___________GGG___GGG___________C___________C_",
            "_C_____G_____C_________GGG_______GGG_________C_____G_____C_",
            "_C_____G_____C_______GGG____GGG____GGG_______C_____G_____C_",
            "_C____G_G____C_____GGG____GGGNGGG____GGG_____C____G_G____C_",
            "_C___W_G_W___C____GG______GNNNNNG______GG____C___W_G_W___C_",
            "_C__G__G__G__C____G______GGNNNNNGG______G____C__G__G__G__C_",
            "_CGG_GG_GG_GGC_YGGG______GNNNNNNNG______GGGY_CGG_GG_GG_GGC_",
            "_C__G__G__G__C____G______GGNNNNNGG______G____C__G__G__G__C_",
            "_C___W_G_W___C____GG______GNNNNNG______GG____C___W_G_W___C_",
            "_C____G_G____C_____GGG____GGGNGGG____GGG_____C____G_G____C_",
            "_C_____G_____C_______GGG____GGG____GGG_______C_____G_____C_",
            "_C_____G_____C_________GGG_______GGG_________C_____G_____C_",
            "_C___________C___________GGG___GGG___________C___________C_",
            "_C___________C_____________GGGGG_____________C___________C_",
            "_C___________C_______________________________C___________C_",
            "_C___________GCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCCG___________C_",
            "_C_____G_____GGGGGGGGGG_GGGGGGGGGGG_GGGGGGGGGG_____G_____C_",
            "_C____GLG____C___GLG____C_________C____GLG___C____G_G____C_",
            "_C_____G_____C____G_____C____G____C_____G____C_____G_____C_",
            "_C_____G_____C____G_____C___G_G___C_____G____C_____G_____C_",
            "_C__G__G__G__C_G__G__G__C__G___G__C__G__G__G_C__G__G__G__C_",
            "_C__C_G_G_C__C_C_G_G_C__C__G_G_G__C__C_G_G_C_C__C_G_G_C__C_",
            "_C__CG___GC__C_CG___GC__CG_CC_CC_GC__CG___GC_C__CG___GC__C_",
            "_C__C_____C__C_C_____C__C__C_G_C__C__C_____C_C__C_____C__C_",
            "_C__C_____C__C_C_____C__C__CG_GC__C__C_____C_C__C_____C__C_",
            "_C__C_____C__C_C_____C__C__C_G_C__C__C_____C_C__C_____C__C_",
            "_C__C_____C__C_C_____C__CG_GC_CG_GC__C_____C_C__C_____C__C_",
            "_C__C_____C__C_C_____C__C__GGGGG__C__C_____C_C__C_____C__C_",
            "_C__C_____C__C_C_____C__C__C___C__C__C_____C_C__C_____C__C_",
            "_C__SSSGSSS__G_SSSGSSS__G__G___G__G__SSSGSSS_G__SSSGSSS__C_",
            "GGGGGGGGGGGGGGGGGGGGGGGGGGGG___GGGGGGGGGGGGGGGGGGGGGGGGGGGG"
    };

    private static final String[] CELESTIAL_WALL_RELIEF2 = {
            "GGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGGG",
            "GGG_________G_________________________________G_________GGG",
            "GGG_________G_________________________________G_________GGG",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_______________YLY_______________P_________P_P",
            "P_P____L____P_____G_________LLL_________G_____P____L____P_P",
            "P_P_________P_______________YLY_______________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "P_P_________P_________________________________P_________P_P",
            "GGG_________G_________________________________G_________GGG",
            "GGG_________G__________GG_________GG__________G_________GGG",
            "P_P_________P__________P___________P__________P_________P_P",
            "P_P_________P__________P___________P__________P_________P_P",
            "P_P_________P__________P___________P__________P_________P_P",
            "P_PG_______GP_G_______GP___________PG_______G_PG_______GP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PG_______GP_G_______GP_____L_____PG_______G_PG_______GP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "P_PP_______PP_P_______PP___________PP_______P_PP_______PP_P",
            "GGGG_______GG_G_______GG___________GG_______G_GG_______GGGG",
            "___________________________________________________________"
    };

    private static final String[] CELESTIAL_WALL_RECESS = {
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "_______.__________._____________________.__________._______",
            "______.G.________.G.___________________.G.________.G.______",
            "_____..G..______..G.._________________..G..______..G.._____",
            "_____GGLGG______GGLGG_________________GGLGG______GG.GG_____",
            "_____..G..______..G.._________________..G..______..G.._____",
            "_____..G..______..G.._________________..G..______..G.._____",
            "_____..G..______..G.._________________..G..______..G.._____",
            "_____.SGS.______.SGS._________________.SGS.______.SGS._____",
            "___________________________________________________________",
            "___________________________________________________________"
    };

    private static final String[] CELESTIAL_WALL_BACK = {
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________._______",
            "___________________________________________________________",
            "___________________________________________________________",
            "___________________________________________________________",
            "_______N__________N_____________________N__________N_______",
            "______WNN________NNW___________________NNN________NNN______",
            "_____NNNNN______NNNNN_________________WNNNN______NNNNW_____",
            "_____WNNNN______NNNNW_________________NNNNN______NN.NN_____",
            "_____NNNWN______NWNNN_________________NNNWN______NWNNN_____",
            "_____NNNNN______NNNNN_________________NNNNN______NNNNN_____",
            "_____NNNNN______NNNNN_________________NNNNN______NNNNN_____",
            "_____SSGSS______SSGSS_________________SSGSS______SSGSS_____",
            "___________________________________________________________",
            "___________________________________________________________"
    };

    private static void buildCelestialObservationWall(ServerLevel level, BlockPos center) {
        for (int row = 0; row < CELESTIAL_WALL_PLANE.length; row++) {
            int ly = 48 - row;
            String planeRow = CELESTIAL_WALL_PLANE[row];
            String reliefRow = CELESTIAL_WALL_RELIEF[row];
            String relief2Row = CELESTIAL_WALL_RELIEF2[row];
            String recessRow = CELESTIAL_WALL_RECESS[row];
            String backRow = CELESTIAL_WALL_BACK[row];
            for (int col = 0; col < planeRow.length(); col++) {
                int lx = col - 29;
                char p = planeRow.charAt(col);
                if (p != '_') {
                    set(level, center, lx, ly, -29, celestialBlock(p));
                }
                char r = reliefRow.charAt(col);
                if (r != '_') {
                    set(level, center, lx, ly, -28, celestialBlock(r));
                }
                char r2 = relief2Row.charAt(col);
                if (r2 != '_') {
                    set(level, center, lx, ly, -27, celestialBlock(r2));
                }
                char c = recessRow.charAt(col);
                if (c == '.') {
                    set(level, center, lx, ly, -30, Blocks.AIR.defaultBlockState());
                } else if (c != '_') {
                    set(level, center, lx, ly, -30, celestialBlock(c));
                }
                char b = backRow.charAt(col);
                if (b == '.') {
                    set(level, center, lx, ly, -31, Blocks.AIR.defaultBlockState());
                } else if (b != '_') {
                    set(level, center, lx, ly, -31, celestialBlock(b));
                }
            }
        }
    }

    private static BlockState celestialBlock(char code) {
        return switch (code) {
            case 'Q' -> WALL;
            case 'S' -> FLOOR_ALT;
            case 'X' -> Blocks.WHITE_CONCRETE.defaultBlockState();
            case 'C' -> TRIM;
            case 'P' -> PILLAR;
            case 'G' -> GOLD;
            case 'Y' -> YELLOW_TERRA;
            case 'L' -> LIGHT;
            case 'N' -> Blocks.LAPIS_BLOCK.defaultBlockState();
            case 'W' -> Blocks.WHITE_STAINED_GLASS.defaultBlockState();
            case 'b' -> Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
            default -> WALL;
        };
    }

    private static void paintMural(ServerLevel level, BlockPos center, int x, int y, int z,
                                   boolean alongX, Random random) {
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                BlockState bs;
                int pattern = (i + j + random.nextInt(2)) % 3;
                bs = pattern == 0 ? GLASS : (pattern == 1 ? TRIM : (j == 1 ? GOLD : WALL));
                if (alongX) {
                    set(level, center, x + i, y + j, z, bs);
                } else {
                    set(level, center, x, y + j, z + i, bs);
                }
            }
        }
    }

    private static int sideCoordX(int side, int i, int radius) {
        return switch (side) {
            case 0 -> i;
            case 1 -> i;
            case 2 -> -radius;
            default -> radius;
        };
    }

    private static int sideCoordZ(int side, int i, int radius) {
        return switch (side) {
            case 0 -> -radius;
            case 1 -> radius;
            case 2 -> i;
            default -> i;
        };
    }

    private static void ring(ServerLevel level, BlockPos center, int radius, int y, BlockState state) {
        for (int i = -radius; i <= radius; i++) {
            set(level, center, i, y, -radius, state);
            set(level, center, i, y, radius, state);
            set(level, center, -radius, y, i, state);
            set(level, center, radius, y, i, state);
        }
    }

    private static void setIfWallOrFloor(ServerLevel level, BlockPos center, int lx, int ly, int lz, BlockState state) {
        BlockPos pos = TempleLayout.world(center, lx, ly, lz);
        Block current = level.getBlockState(pos).getBlock();
        if (current == Blocks.QUARTZ_BLOCK || current == Blocks.QUARTZ_BRICKS || current == Blocks.SMOOTH_QUARTZ) {
            level.setBlock(pos, state, 2);
        }
    }

    private static void set(ServerLevel level, BlockPos center, int lx, int ly, int lz, BlockState state) {
        level.setBlock(TempleLayout.world(center, lx, ly, lz), state, 2);
    }

    private static void fill(ServerLevel level, BlockPos center, int x1, int y1, int z1,
                             int x2, int y2, int z2, BlockState state) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    set(level, center, x, y, z, state);
                }
            }
        }
    }
}
