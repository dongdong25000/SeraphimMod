package com.seraphim.mod.temple;

import com.seraphim.mod.block.PurificationConsoleBlock;
import com.seraphim.mod.block.SecretMechanismBlock;
import com.seraphim.mod.block.SecretMechanismBlockEntity;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.TempleSealDisplayEntity;
import com.seraphim.mod.item.TempleSealItem;
import com.seraphim.mod.network.TempleRitualPayload;
import com.seraphim.mod.registry.ModBlocks;
import com.seraphim.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 「失落的天界圣殿」服务端核心：自然生成、三底座/三挑战交互、召唤仪式时间轴与跳过、Boss 战斗重置与持久化
public final class TempleManager {
    private TempleManager() {}

    public static final String TAG_BOSS = "seraphim_temple_id";
    public static final String TAG_PALADIN = "seraphim_temple_paladin";
    private static final int EVENT_START = 1;
    private static final int EVENT_PILLAR_BASE = 10;
    private static final int EVENT_STONE = 20;
    private static final int EVENT_RUMBLE = 21;
    private static final int EVENT_DESCENT = 22;
    private static final int EVENT_WINGS = 23;
    private static final int EVENT_SHOCKWAVE = 24;
    private static final int EVENT_CRACK_TICK = 25;
    private static final int EVENT_STOP = 30;
    private static final int EVENT_SKIP = 31;

    private static final DustParticleOptions OBS_DUST_A = dust(0xFFF6E0, 1.0F);
    private static final DustParticleOptions OBS_DUST_B = dust(0xFFE7A0, 1.0F);
    private static final DustParticleOptions JUD_DUST_A = dust(0xFFC63A, 1.0F);
    private static final DustParticleOptions JUD_DUST_B = dust(0xE0342C, 1.0F);
    private static final DustParticleOptions RED_DUST_A = dust(0xC4E4FF, 1.0F);
    private static final DustParticleOptions RED_DUST_B = dust(0xD9DDE8, 1.0F);
    private static final DustParticleOptions GOLD_DUST = dust(0xFFD86B, 1.2F);

    // 每名玩家独立的蹲起跳过检测状态：必须完成 下蹲->站起 三次，持续蹲下不计数
    private static final Map<UUID, SkipTracker> SKIPPERS = new HashMap<>();
    private static final Map<String, Integer> PALADIN_MISSING = new HashMap<>();

    private static final class SkipTracker {
        String templeId = "";
        boolean wasDown;
        int cycles;
    }

    public static void tick(MinecraftServer server) {
        ServerLevel nether = server.getLevel(Level.NETHER);
        if (nether == null) {
            return;
        }
        TempleSavedData data = TempleSavedData.get(server);
        TempleStructureGenerator.tickNether(nether, data);
        for (TempleState state : data.all()) {
            if (!nether.hasChunkAt(state.center)) {
                continue;
            }
            tickTemple(nether, data, state);
        }
    }

    private static void tickTemple(ServerLevel level, TempleSavedData data, TempleState state) {
        if (level.getGameTime() % 10 == 0) {
            ensureDisplays(level, state);
            ensureTempleBlocks(level, state);
        }
        tickPaladin(level, data, state);
        if (state.basePlaced[0] || state.basePlaced[1] || state.basePlaced[2]) {
            if (!state.baseLocked) {
                for (int i = 0; i < 3; i++) {
                    if (state.basePlaced[i]) {
                        if (level.getGameTime() % 4 == 0) {
                            spawnSealParticles(level, TempleLayout.pedestalDisplayPos(state.center, i),
                                    pedestalSeal(i), 2);
                        }
                    }
                }
            }
        }
        if (state.ritualActive) {
            tickRitual(level, data, state);
            return;
        }
        if (state.bossFightActive) {
            tickBossFight(level, data, state);
        }
    }

    // ===== 展示实体维护 =====
    // 兼容已生成神殿：把底座/机关/控制台旧方块平滑替换为专用方块
    private static void ensureTempleBlocks(ServerLevel level, TempleState state) {
        for (int[] p : TempleLayout.PEDESTALS) {
            ensureBlock(level, TempleLayout.world(state.center, p[0], p[1], p[2]), ModBlocks.SEAL_PEDESTAL.get().defaultBlockState());
        }
        for (int i = 0; i < TempleLayout.SECRET_MECHANISMS.length; i++) {
            int[] m = TempleLayout.SECRET_MECHANISMS[i];
            BlockPos pos = TempleLayout.world(state.center, m[0], m[1], m[2]);
            BlockState desired = mechanismState(i);
            BlockState current = level.getBlockState(pos);
            if (!current.is(desired.getBlock())
                    || current.getValue(SecretMechanismBlock.FACING) != desired.getValue(SecretMechanismBlock.FACING)) {
                level.setBlock(pos, desired, 3);
            }
        }
        for (int i = 0; i < TempleLayout.CONSOLES.length; i++) {
            int[] c = TempleLayout.CONSOLES[i];
            BlockPos pos = TempleLayout.world(state.center, c[0], c[1], c[2]);
            int stage = Math.floorMod(state.consoleStates[i], TempleLayout.CONSOLE_STATES);
            BlockState desired = consoleState(i, stage);
            BlockState current = level.getBlockState(pos);
            if (!current.is(desired.getBlock())
                    || current.getValue(PurificationConsoleBlock.STAGE) != stage
                    || current.getValue(PurificationConsoleBlock.FACING) != Direction.EAST) {
                level.setBlock(pos, desired, 3);
            }
        }
        // 救赎大厅北墙三幅画作（旧存档中旧的符文柱线索会在此清除并补挂画作，已存在则跳过）
        HeavenlyTempleBuilder.ensureRedemptionPaintings(level, state.center);
        // 失落档案室讲台：《天界圣殿纪事》成书为固定世界观读物；旧存档缺 HAS_BOOK（书不可见/不可读）或方块实体丢失成书时在此自动补回
        BlockPos lecternPos = TempleLayout.world(state.center, -33, 14, 20);
        BlockState lecternState = level.getBlockState(lecternPos);
        if (lecternState.is(Blocks.LECTERN)
                && level.getBlockEntity(lecternPos) instanceof LecternBlockEntity lectern) {
            if (!lectern.hasBook()) {
                lectern.setBook(HeavenlyTempleBuilder.createArchiveBook(), null);
            }
            if (!lecternState.getValue(LecternBlock.HAS_BOOK)) {
                level.setBlock(lecternPos, lecternState.setValue(LecternBlock.HAS_BOOK, true), 3);
            }
        }
    }

    // 机关方块朝向固定指向各自隐藏通道（旧存档缺省朝向会在 ensureTempleBlocks 中被纠正）
    private static BlockState mechanismState(int index) {
        return ModBlocks.SECRET_MECHANISM.get().defaultBlockState()
                .setValue(SecretMechanismBlock.FACING, TempleLayout.SECRET_MECHANISM_FACINGS[index]);
    }

    // 索引 0=羽翼、1=圣滴、2=圣辉；三台均面向东侧大厅
    public static Block consoleBlock(int index) {
        return switch (index) {
            case 0 -> ModBlocks.WING_PURIFICATION_CONSOLE.get();
            case 1 -> ModBlocks.TEARDROP_PURIFICATION_CONSOLE.get();
            default -> ModBlocks.RADIANCE_PURIFICATION_CONSOLE.get();
        };
    }

    public static BlockState consoleState(int index, int stage) {
        return consoleBlock(index).defaultBlockState()
                .setValue(PurificationConsoleBlock.FACING, Direction.EAST)
                .setValue(PurificationConsoleBlock.STAGE,
                        Math.floorMod(stage, TempleLayout.CONSOLE_STATES));
    }

    private static void ensureBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (!level.getBlockState(pos).is(state.getBlock())) {
            level.setBlock(pos, state, 3);
        }
    }

    private static void ensureDisplays(ServerLevel level, TempleState state) {
        for (int i = 0; i < 3; i++) {
            ensureDisplay(level, TempleLayout.pedestalDisplayPos(state.center, i), pedestalSeal(i),
                    state.basePlaced[i]);
        }
        ensureDisplay(level, TempleLayout.holySealDisplayPos(state.center), TempleSealType.OBSERVATION,
                !state.observeSealTaken);
        ensureDisplay(level, TempleLayout.redemptionSealDisplayPos(state.center), TempleSealType.REDEMPTION,
                state.redemptionSealAvailable && !state.redemptionSealTaken);
    }

    private static void ensureDisplay(ServerLevel level, BlockPos pos, TempleSealType type, boolean shouldExist) {
        // 展示点所在区块尚未进入实体刻阶段时，实体不参与查询也不应重复生成，等玩家靠近后再维护
        if (!level.isPositionEntityTicking(pos)) {
            return;
        }
        AABB box = new AABB(pos).inflate(0.9D);
        List<TempleSealDisplayEntity> existing = level.getEntitiesOfClass(TempleSealDisplayEntity.class, box,
                e -> e.getSealType() == type && e.isAlive());
        if (shouldExist) {
            if (existing.isEmpty()) {
                spawnDisplay(level, pos, type);
            } else {
                for (int i = 1; i < existing.size(); i++) {
                    existing.get(i).discard();
                }
            }
        } else {
            for (TempleSealDisplayEntity e : existing) {
                e.discard();
            }
        }
        // 清除同位置类型的错误残留
        List<TempleSealDisplayEntity> wrongType = level.getEntitiesOfClass(TempleSealDisplayEntity.class, box,
                e -> e.getSealType() != type && e.isAlive());
        if (shouldExist) {
            for (TempleSealDisplayEntity e : wrongType) {
                e.discard();
            }
        }
    }

    public static void spawnDisplay(ServerLevel level, BlockPos pos, TempleSealType type) {
        if (!level.isPositionEntityTicking(pos)) {
            return;
        }
        TempleSealDisplayEntity display = ModEntities.TEMPLE_SEAL_DISPLAY.get().create(level);
        if (display == null) {
            return;
        }
        display.setSealType(type);
        display.setPos(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        display.setYRot(0.0F);
        level.addFreshEntity(display);
    }

    public static void removeDisplaysAt(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos).inflate(0.9D);
        for (TempleSealDisplayEntity e : level.getEntitiesOfClass(TempleSealDisplayEntity.class, box,
                Entity::isAlive)) {
            e.discard();
        }
    }

    private static void removeAllDisplays(ServerLevel level, BlockPos center) {
        AABB box = new AABB(center).inflate(45.0D, 35.0D, 45.0D);
        for (TempleSealDisplayEntity e : level.getEntitiesOfClass(TempleSealDisplayEntity.class, box,
                Entity::isAlive)) {
            e.discard();
        }
    }

    public static TempleSealType pedestalSeal(int index) {
        return switch (index) {
            case 0 -> TempleSealType.OBSERVATION;
            case 1 -> TempleSealType.REDEMPTION;
            default -> TempleSealType.JUDGMENT;
        };
    }

    // ===== 圣印粒子 =====
    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0F,
                ((rgb >> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F), scale);
    }

    public static void spawnSealParticles(ServerLevel level, BlockPos pos, TempleSealType type, int count) {
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.6D;
        double z = pos.getZ() + 0.5D;
        DustParticleOptions a = switch (type) {
            case OBSERVATION -> OBS_DUST_A;
            case JUDGMENT -> JUD_DUST_A;
            case REDEMPTION -> RED_DUST_A;
        };
        DustParticleOptions b = switch (type) {
            case OBSERVATION -> OBS_DUST_B;
            case JUDGMENT -> JUD_DUST_B;
            case REDEMPTION -> RED_DUST_B;
        };
        level.sendParticles(a, x, y, z, count, 0.35D, 0.35D, 0.35D, 0.01D);
        level.sendParticles(b, x, y, z, count, 0.45D, 0.45D, 0.45D, 0.01D);
    }

    public static void spawnSealBurst(ServerLevel level, BlockPos pos, TempleSealType type) {
        spawnSealParticles(level, pos, type, 24);
        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5D, pos.getY() + 0.7D, pos.getZ() + 0.5D,
                12, 0.3D, 0.3D, 0.3D, 0.02D);
    }

    // ===== 天体圣骑士（审判挑战） =====
    private static void tickPaladin(ServerLevel level, TempleSavedData data, TempleState state) {
        CelestialPaladinEntity paladin = findPaladin(level, state);
        if (state.judgmentDefeated) {
            if (paladin != null && paladin.isAlive()) {
                paladin.discard();
            }
            if (state.paladinSpawned || state.paladinUuid != null) {
                state.paladinSpawned = false;
                state.paladinUuid = null;
                PALADIN_MISSING.remove(state.id);
                data.put(state);
            }
            return;
        }
        boolean playerInHall = anyPlayerInHall(level, state.center);
        if (paladin != null && paladin.isAlive()) {
            PALADIN_MISSING.remove(state.id);
            if (!state.paladinSpawned || !paladin.getUUID().equals(state.paladinUuid)) {
                state.paladinSpawned = true;
                state.paladinUuid = paladin.getUUID();
                data.put(state);
            }
            return;
        }
        if (state.paladinSpawned) {
            if (playerInHall) {
                int missing = PALADIN_MISSING.getOrDefault(state.id, 0) + 1;
                PALADIN_MISSING.put(state.id, missing);
                if (missing >= 40) {
                    PALADIN_MISSING.remove(state.id);
                    state.paladinSpawned = false;
                    state.paladinUuid = null;
                    data.put(state);
                }
            } else {
                PALADIN_MISSING.remove(state.id);
            }
            return;
        }
        if (playerInHall && !state.ritualActive && !state.bossFightActive) {
            spawnPaladin(level, data, state);
        }
    }

    private static boolean anyPlayerInHall(ServerLevel level, BlockPos center) {
        AABB hall = TempleLayout.hallBox(center, TempleLayout.JUDGMENT_HALL_BOUNDS);
        return !level.getEntitiesOfClass(ServerPlayer.class, hall,
                p -> p.isAlive() && !p.isSpectator()).isEmpty();
    }

    private static CelestialPaladinEntity findPaladin(ServerLevel level, TempleState state) {
        if (state.paladinUuid != null) {
            Entity e = level.getEntity(state.paladinUuid);
            if (e instanceof CelestialPaladinEntity p && p.isAlive()) {
                return p;
            }
        }
        if (!state.paladinSpawned) {
            return null;
        }
        AABB box = TempleLayout.hallBox(state.center, TempleLayout.JUDGMENT_HALL_BOUNDS).inflate(6.0D);
        List<CelestialPaladinEntity> list = level.getEntitiesOfClass(CelestialPaladinEntity.class, box,
                p -> p.isAlive() && state.center.equals(p.getTempleCenter()));
        return list.isEmpty() ? null : list.get(0);
    }

    private static void spawnPaladin(ServerLevel level, TempleSavedData data, TempleState state) {
        CelestialPaladinEntity paladin = ModEntities.CELESTIAL_PALADIN.get().create(level);
        if (paladin == null) {
            return;
        }
        BlockPos spawn = TempleLayout.paladinSpawn(state.center);
        paladin.setPos(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
        paladin.setYRot(-90.0F);
        paladin.setYHeadRot(-90.0F);
        paladin.bindTempleCenter(state.center);
        paladin.getPersistentData().putString(TAG_PALADIN, state.id);
        level.addFreshEntity(paladin);
        state.paladinUuid = paladin.getUUID();
        state.paladinSpawned = true;
        PALADIN_MISSING.remove(state.id);
        data.put(state);
        level.sendParticles(ParticleTypes.END_ROD, spawn.getX() + 0.5D, spawn.getY() + 1.2D, spawn.getZ() + 0.5D,
                30, 0.7D, 0.9D, 0.7D, 0.03D);
        level.playSound(null, spawn, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 0.8F);
    }

    public static void discardPaladin(ServerLevel level, TempleState state) {
        CelestialPaladinEntity paladin = findPaladin(level, state);
        if (paladin != null && !paladin.isRemoved()) {
            paladin.discard();
        }
        if (state.paladinUuid != null) {
            Entity e = level.getEntity(state.paladinUuid);
            if (e instanceof CelestialPaladinEntity p && !p.isRemoved()) {
                p.discard();
            }
        }
        PALADIN_MISSING.remove(state.id);
    }

    // ===== 隐藏墙壁机关 =====
    // 以通道内实际方块判断当前是否开启，避免存档标记与真实结构不同步时点击无反应
    public static boolean isSecretPassageOpen(ServerLevel level, TempleState state, int index) {
        int[][] range = TempleLayout.SECRET_PASSAGES[index];
        int[] m = TempleLayout.SECRET_MECHANISMS[index];
        for (int lx = range[0][0]; lx <= range[1][0]; lx++) {
            for (int ly = range[0][1]; ly <= range[1][1]; ly++) {
                for (int lz = range[0][2]; lz <= range[1][2]; lz++) {
                    if (lx == m[0] && ly == m[1] && lz == m[2]) {
                        continue;
                    }
                    return level.getBlockState(TempleLayout.world(state.center, lx, ly, lz)).isAir();
                }
            }
        }
        return state.secretOpen[index];
    }

    // 圣辉密室观测圣印展示点补充维护（开启北侧通道时立即检查一次）
    public static void ensureObservationSeal(ServerLevel level, TempleState state) {
        ensureDisplay(level, TempleLayout.holySealDisplayPos(state.center), TempleSealType.OBSERVATION,
                !state.observeSealTaken);
    }

    // 开启通道：把通道 3×3×3（含机关所在平面 8 格，中心为机关本体）的方块存入机关库存后清空，
    // 库存上限与通道非机关格数一致（26 格），正常状态下可完整收纳
    public static void openSecretPassage(ServerLevel level, TempleState state, int index) {
        BlockPos mechanismPos = TempleLayout.secretMechanismPos(state.center, index);
        if (level.getBlockEntity(mechanismPos) instanceof SecretMechanismBlockEntity be) {
            be.storeFront(level, mechanismPos, TempleLayout.SECRET_MECHANISM_FACINGS[index]);
        }
        setPassageCells(level, state, index, null, true);
        finishPassage(level, state, index, true);
    }

    // 关闭通道：优先消耗机关库存按原位回填（与普通储存/放置逻辑统一），库存缺格时用石英补底兼容旧存档
    public static void closeSecretPassage(ServerLevel level, TempleState state, int index) {
        BlockPos mechanismPos = TempleLayout.secretMechanismPos(state.center, index);
        if (level.getBlockEntity(mechanismPos) instanceof SecretMechanismBlockEntity be) {
            be.fillFront(level, mechanismPos, TempleLayout.SECRET_MECHANISM_FACINGS[index]);
        }
        setPassageCells(level, state, index, Blocks.QUARTZ_BLOCK.defaultBlockState(), false);
        finishPassage(level, state, index, false);
    }

    // 清空/回填通道内除机关本体外的格子；open=true 时清空全部，open=false 时空位补为 fill
    private static void setPassageCells(ServerLevel level, TempleState state, int index, BlockState fill, boolean open) {
        int[][] range = TempleLayout.SECRET_PASSAGES[index];
        int[] m = TempleLayout.SECRET_MECHANISMS[index];
        int[] min = range[0];
        int[] max = range[1];
        for (int lx = min[0]; lx <= max[0]; lx++) {
            for (int ly = min[1]; ly <= max[1]; ly++) {
                for (int lz = min[2]; lz <= max[2]; lz++) {
                    if (lx == m[0] && ly == m[1] && lz == m[2]) {
                        continue;
                    }
                    BlockPos pos = TempleLayout.world(state.center, lx, ly, lz);
                    if (open) {
                        if (!level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        }
                    } else if (level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, fill, 2);
                    }
                }
            }
        }
    }

    private static void finishPassage(ServerLevel level, TempleState state, int index, boolean open) {
        BlockPos mechanismPos = TempleLayout.secretMechanismPos(state.center, index);
        BlockState desired = mechanismState(index);
        BlockState current = level.getBlockState(mechanismPos);
        if (!current.is(desired.getBlock())
                || current.getValue(SecretMechanismBlock.FACING) != desired.getValue(SecretMechanismBlock.FACING)) {
            level.setBlock(mechanismPos, desired, 2);
        }
        if (index < state.secretOpen.length) {
            state.secretOpen[index] = open;
        }
        state.observeWallOpen = state.secretOpen[0];
    }

    public static void applySecretPassage(ServerLevel level, TempleState state, int index, boolean open) {
        if (open) {
            openSecretPassage(level, state, index);
        } else {
            closeSecretPassage(level, state, index);
        }
    }

    public static void closeAllSecretPassages(ServerLevel level, TempleState state) {
        for (int i = 0; i < TempleLayout.SECRET_PASSAGES.length; i++) {
            closeSecretPassage(level, state, i);
        }
    }

    // ===== 救赎机关 =====
    private static final DustParticleOptions CONSOLE_WING_DUST = dust(0xFFF3D8, 1.0F);
    private static final DustParticleOptions CONSOLE_TEARDROP_DUST = dust(0xBFE4FF, 1.0F);
    private static final DustParticleOptions CONSOLE_RADIANCE_DUST = dust(0xFFD46A, 1.1F);
    private static final DustParticleOptions RED_HALL_LIGHT_DUST = dust(0xD8ECFF, 1.0F);

    // 三台全部净化后的救赎结算：三色粒子、三股能量向中央祭台汇聚、暗红侵蚀解除、祭台恢复蓝白光辉、
    // 直接在祭台生成一枚救赎圣印·慈悲掉落物（由状态标记锁定，只结算一次）
    public static void onConsoleSpawnedOrSolved(ServerLevel level, TempleState state) {
        BlockPos altar = TempleLayout.redemptionSealDisplayPos(state.center);
        DustParticleOptions[] colors = {CONSOLE_WING_DUST, CONSOLE_TEARDROP_DUST, CONSOLE_RADIANCE_DUST};
        for (int i = 0; i < TempleLayout.CONSOLES.length; i++) {
            BlockPos consolePos = TempleLayout.consolePos(state.center, i);
            double cx = consolePos.getX() + 0.5D;
            double cy = consolePos.getY() + 0.9D;
            double cz = consolePos.getZ() + 0.5D;
            level.sendParticles(colors[i], cx, cy, cz, 36, 0.45D, 0.6D, 0.45D, 0.02D);
            level.sendParticles(ParticleTypes.END_ROD, cx, cy + 0.4D, cz, 12, 0.25D, 0.4D, 0.25D, 0.02D);
            drawConvergenceLine(level, consolePos, altar, colors[i]);
        }
        restoreRedemptionHall(level, state);
        BlockPos mech = TempleLayout.centerMechanismPos(state.center);
        level.sendParticles(RED_HALL_LIGHT_DUST, mech.getX() + 0.5D, mech.getY() + 1.2D, mech.getZ() + 0.5D,
                48, 1.4D, 0.9D, 1.4D, 0.03D);
        level.sendParticles(RED_DUST_A, mech.getX() + 0.5D, mech.getY() + 1.4D, mech.getZ() + 0.5D,
                40, 1.2D, 0.8D, 1.2D, 0.03D);
        level.sendParticles(ParticleTypes.END_ROD, mech.getX() + 0.5D, mech.getY() + 1.5D, mech.getZ() + 0.5D,
                36, 0.8D, 0.9D, 0.8D, 0.03D);
        level.playSound(null, mech, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.2F, 1.25F);
        level.playSound(null, mech, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.4F);
        // 救赎圣印直接落于祭台：不再需要右键领取
        ItemStack seal = TempleSealItem.createMarked(TempleSealType.REDEMPTION, state.id, state.cycle);
        ItemEntity drop = new ItemEntity(level, altar.getX() + 0.5D, altar.getY() + 0.35D, altar.getZ() + 0.5D, seal);
        drop.setDefaultPickUpDelay();
        drop.setDeltaMovement(0.0D, 0.0D, 0.0D);
        level.addFreshEntity(drop);
    }

    // 中央暗红封印解除：大厅内被暗红侵蚀的方块恢复石英白金，祭台四周点亮蓝白圣光
    private static void restoreRedemptionHall(ServerLevel level, TempleState state) {
        int[][] bounds = TempleLayout.REDEMPTION_HALL_BOUNDS;
        int[] min = bounds[0];
        int[] max = bounds[1];
        for (int lx = min[0]; lx <= max[0]; lx++) {
            for (int ly = min[1]; ly <= max[1]; ly++) {
                for (int lz = min[2]; lz <= max[2]; lz++) {
                    BlockPos pos = TempleLayout.world(state.center, lx, ly, lz);
                    Block current = level.getBlockState(pos).getBlock();
                    if (current == Blocks.RED_CONCRETE) {
                        level.setBlock(pos, Blocks.QUARTZ_BLOCK.defaultBlockState(), 2);
                    } else if (current == Blocks.BLACKSTONE) {
                        level.setBlock(pos, Blocks.SMOOTH_QUARTZ.defaultBlockState(), 2);
                    } else if (current == Blocks.RED_TERRACOTTA) {
                        level.setBlock(pos, Blocks.QUARTZ_BRICKS.defaultBlockState(), 2);
                    }
                }
            }
        }
        int[][] glows = {
                {-23, 16, -2}, {-19, 16, -2}, {-23, 16, 2}, {-19, 16, 2},
                {-22, 14, 0}, {-20, 14, 0}, {-21, 14, -1}, {-21, 14, 1}
        };
        BlockState glow = Blocks.SEA_LANTERN.defaultBlockState();
        for (int[] g : glows) {
            BlockPos pos = TempleLayout.world(state.center, g[0], g[1], g[2]);
            if (!level.getBlockState(pos).is(glow.getBlock())
                    && !level.getBlockState(pos).isAir()
                    && level.getBlockState(pos).getBlock() != Blocks.CHISELED_QUARTZ_BLOCK
                    && level.getBlockState(pos).getBlock() != Blocks.GOLD_BLOCK) {
                continue;
            }
            level.setBlock(pos, glow, 2);
        }
    }

    private static void clearRedemptionDrops(ServerLevel level, BlockPos center) {
        BlockPos altar = TempleLayout.redemptionSealDisplayPos(center);
        AABB box = new AABB(altar).inflate(5.0D, 6.0D, 5.0D);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && e.getItem().getItem() instanceof TempleSealItem seal
                        && seal.sealType == TempleSealType.REDEMPTION)) {
            item.discard();
        }
    }

    // ===== 召唤仪式 =====
    public static void startRitual(ServerLevel level, TempleSavedData data, TempleState state) {
        if (state.ritualActive || state.bossFightActive) {
            return;
        }
        if (!(state.basePlaced[0] && state.basePlaced[1] && state.basePlaced[2])) {
            return;
        }
        state.baseLocked = true;
        state.ritualActive = true;
        state.ritualTicks = 0;
        state.emptyTicks = 0;
        state.bossUuid = "";
        discardTempleBosses(level, state);
        setTempleLights(level, state.center, false);
        clearSkippers(state.id);
        spawnRitualBoss(level, state);
        state.ritualTicks = 1;
        broadcastRitual(level, state, EVENT_START);
        BlockPos altar = TempleLayout.altarCenter(state.center);
        for (int i = 0; i < 3; i++) {
            BlockPos p = TempleLayout.pedestalDisplayPos(state.center, i);
            spawnSealParticles(level, p, pedestalSeal(i), 18);
            drawConvergenceLine(level, p, altar, pedestalSeal(i));
        }
        level.sendParticles(ParticleTypes.END_ROD, altar.getX() + 0.5D, altar.getY() + 0.5D, altar.getZ() + 0.5D,
                30, 2.0D, 0.4D, 2.0D, 0.03D);
        data.put(state);
    }

    private static void drawConvergenceLine(ServerLevel level, BlockPos from, BlockPos to, TempleSealType type) {
        DustParticleOptions d = switch (type) {
            case OBSERVATION -> OBS_DUST_A;
            case JUDGMENT -> JUD_DUST_A;
            case REDEMPTION -> RED_DUST_A;
        };
        drawConvergenceLine(level, from, to, d);
    }

    private static void drawConvergenceLine(ServerLevel level, BlockPos from, BlockPos to, DustParticleOptions d) {
        double fx = from.getX() + 0.5D, fy = from.getY() + 0.8D, fz = from.getZ() + 0.5D;
        double tx = to.getX() + 0.5D, ty = to.getY() + 0.5D, tz = to.getZ() + 0.5D;
        for (int i = 0; i <= 12; i++) {
            double t = i / 12.0D;
            level.sendParticles(d, fx + (tx - fx) * t, fy + (ty - fy) * t, fz + (tz - fz) * t,
                    1, 0.05D, 0.05D, 0.05D, 0.0D);
        }
    }

    private static void spawnRitualBoss(ServerLevel level, TempleState state) {
        SeraphimEntity boss = ModEntities.SERAPHIM_PHASE1.get().create(level);
        if (boss == null) {
            return;
        }
        BlockPos altar = TempleLayout.altarCenter(state.center);
        boss.setPos(altar.getX() + 0.5D, altar.getY() + 8.0D, altar.getZ() + 0.5D);
        boss.setYRot(180.0F);
        boss.setYHeadRot(180.0F);
        boss.setNoAi(true);
        boss.setInvulnerable(true);
        boss.setNoGravity(true);
        boss.setInvisible(true);
        boss.setPersistenceRequired();
        boss.getPersistentData().putString(TAG_BOSS, state.id);
        level.addFreshEntity(boss);
        state.bossUuid = boss.getUUID().toString();
    }

    private static void tickRitual(ServerLevel level, TempleSavedData data, TempleState state) {
        int t = state.ritualTicks;
        // 观看仪式玩家的独立蹲起跳过检测
        if (checkSkip(level, data, state)) {
            return;
        }
        if (t >= TempleLayout.RITUAL_TICKS) {
            finishRitual(level, data, state, false);
            return;
        }
        int next = t + 1;
        state.ritualTicks = next;
        BlockPos altar = TempleLayout.altarCenter(state.center);

        if (next >= 40 && next <= 100 && (next - 40) % 10 == 0) {
            int idx = (next - 40) / 10;
            if (idx >= 0 && idx < TempleLayout.PILLARS.length) {
                int[] p = TempleLayout.PILLARS[idx];
                BlockPos pillar = TempleLayout.world(state.center, p[0], 12, p[1]);
                level.sendParticles(GOLD_DUST, pillar.getX() + 0.5D, pillar.getY() + 0.5D, pillar.getZ() + 0.5D,
                        28, 0.6D, 3.0D, 0.6D, 0.02D);
                level.sendParticles(ParticleTypes.END_ROD, pillar.getX() + 0.5D, pillar.getY() + 1.0D,
                        pillar.getZ() + 0.5D, 12, 0.4D, 2.2D, 0.4D, 0.02D);
                broadcastRitual(level, state, EVENT_PILLAR_BASE + idx);
            }
        }
        if (next == 100) {
            broadcastRitual(level, state, EVENT_STONE);
        }
        if (next == 110 || next == 120 || next == 130) {
            broadcastRitual(level, state, EVENT_CRACK_TICK);
        }
        if (next >= 100 && next <= 140) {
            spawnCrackParticles(level, state.center);
        }
        if (next == 140 || next == 160 || next == 180) {
            broadcastRitual(level, state, EVENT_RUMBLE);
        }
        if (next >= 140 && next <= 200) {
            float prog = (next - 140) / 60.0F;
            spawnLightPillarParticles(level, altar, prog);
        }
        if (next >= 200 && next <= 260) {
            Entity boss = findBossEntity(level, data, state);
            if (boss != null) {
                float prog = (next - 200) / 60.0F;
                double y = altar.getY() + 8.0D * (1.0D - prog);
                boss.setPos(altar.getX() + 0.5D, y, altar.getZ() + 0.5D);
                boss.setNoGravity(true);
            }
        }
        if (next == 200) {
            Entity boss = findBossEntity(level, data, state);
            if (boss != null) {
                boss.setInvisible(false);
                boss.setInvulnerable(true);
                boss.setNoGravity(true);
                if (boss instanceof Mob mob) {
                    mob.setNoAi(true);
                }
                boss.setPos(altar.getX() + 0.5D, altar.getY() + 8.0D, altar.getZ() + 0.5D);
            }
            broadcastRitual(level, state, EVENT_DESCENT);
        }
        if (next == 260) {
            level.sendParticles(ParticleTypes.END_ROD, altar.getX() + 0.5D, altar.getY() + 2.0D, altar.getZ() + 0.5D,
                    120, 2.2D, 0.6D, 2.2D, 0.06D);
            broadcastRitual(level, state, EVENT_WINGS);
            broadcastRitual(level, state, EVENT_SHOCKWAVE);
            spawnWingFeatherParticles(level, altar, 0.0D);
            // 六翼展开环形金色冲击波
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI * 2.0D / 48.0D;
                level.sendParticles(GOLD_DUST, altar.getX() + 0.5D + Math.cos(a) * 4.0D,
                        altar.getY() + 1.5D, altar.getZ() + 0.5D + Math.sin(a) * 4.0D,
                        2, 0.1D, 0.1D, 0.1D, 0.02D);
            }
        }
        if (next > 260) {
            spawnWingFeatherParticles(level, altar, (next - 260) / 40.0D);
        }
        if (t < 40) {
            // 0-2s 光源熄灭：少量暗色余烬
            for (int i = 0; i < 4; i++) {
                level.sendParticles(ParticleTypes.SMOKE,
                        altar.getX() + 0.5D + (level.random.nextDouble() - 0.5D) * 12.0D,
                        state.center.getY() + 3.0D + level.random.nextDouble() * 8.0D,
                        altar.getZ() + 0.5D + (level.random.nextDouble() - 0.5D) * 12.0D,
                        0, 0.0D, 0.05D, 0.0D, 0.0D);
            }
        }
        if (next % 4 == 0) {
            broadcastRitual(level, state, 0);
        }
        if (next % 20 == 0) {
            data.markDirtyNow();
        }
        if (next >= TempleLayout.RITUAL_TICKS) {
            finishRitual(level, data, state, false);
        }
    }

    private static boolean checkSkip(ServerLevel level, TempleSavedData data, TempleState state) {
        for (ServerPlayer player : level.players()) {
            if (!withinWatchArea(state.center, player.blockPosition())) {
                continue;
            }
            SkipTracker tracker = SKIPPERS.get(player.getUUID());
            if (tracker == null || !state.id.equals(tracker.templeId)) {
                tracker = new SkipTracker();
                tracker.templeId = state.id;
                tracker.wasDown = player.isShiftKeyDown();
                SKIPPERS.put(player.getUUID(), tracker);
                continue;
            }
            boolean down = player.isShiftKeyDown() && player.isAlive() && !player.isSpectator();
            if (down && !tracker.wasDown) {
                tracker.wasDown = true;
            } else if (!down && tracker.wasDown) {
                tracker.wasDown = false;
                tracker.cycles++;
                if (tracker.cycles >= 3) {
                    finishRitual(level, data, state, true);
                    return true;
                }
            }
        }
        return false;
    }

    private static void clearSkippers(String templeId) {
        Iterator<Map.Entry<UUID, SkipTracker>> it = SKIPPERS.entrySet().iterator();
        while (it.hasNext()) {
            if (templeId.equals(it.next().getValue().templeId)) {
                it.remove();
            }
        }
    }

    private static void finishRitual(ServerLevel level, TempleSavedData data, TempleState state, boolean skipped) {
        if (!state.ritualActive && state.bossFightActive) {
            return;
        }
        BlockPos altar = TempleLayout.altarCenter(state.center);
        Entity boss = findBossEntity(level, data, state);
        if (boss != null) {
            boss.setPos(altar.getX() + 0.5D, altar.getY(), altar.getZ() + 0.5D);
            boss.setInvisible(false);
            boss.setNoGravity(false);
            boss.setInvulnerable(false);
            if (boss instanceof Mob mob) {
                mob.setNoAi(false);
            }
            state.bossUuid = boss.getUUID().toString();
        }
        state.ritualActive = false;
        state.ritualTicks = TempleLayout.RITUAL_TICKS;
        state.bossFightActive = true;
        state.emptyTicks = 0;
        setTempleLights(level, state.center, true);
        clearSkippers(state.id);
        data.put(state);
        broadcastRitual(level, state, skipped ? EVENT_SKIP : EVENT_STOP);
        if (!skipped) {
            level.sendParticles(GOLD_DUST, altar.getX() + 0.5D, altar.getY() + 1.5D, altar.getZ() + 0.5D,
                    80, 2.5D, 1.5D, 2.5D, 0.05D);
        }
    }

    private static void spawnLightPillarParticles(ServerLevel level, BlockPos altar, float progress) {
        double height = 2.0D + progress * 12.0D;
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            double y = altar.getY() + level.random.nextDouble() * height;
            double angle = level.random.nextDouble() * Math.PI * 2.0D;
            double radius = 0.6D + level.random.nextDouble() * 1.2D;
            double x = altar.getX() + 0.5D + Math.cos(angle) * radius;
            double z = altar.getZ() + 0.5D + Math.sin(angle) * radius;
            level.sendParticles(i % 2 == 0 ? GOLD_DUST : ParticleTypes.END_ROD, x, y, z, 1, 0.05D, 0.15D, 0.05D, 0.01D);
        }
        // 金粒沿祭坛阶梯向上流动
        for (int i = 0; i < 6; i++) {
            double a = level.random.nextDouble() * Math.PI * 2.0D;
            double r = 0.8D + level.random.nextDouble() * 4.5D;
            level.sendParticles(GOLD_DUST, altar.getX() + 0.5D + Math.cos(a) * r,
                    altar.getY() - 4.0D + level.random.nextDouble() * 4.0D,
                    altar.getZ() + 0.5D + Math.sin(a) * r, 1, 0.0D, 0.35D, 0.0D, 0.02D);
        }
    }

    private static void spawnWingFeatherParticles(ServerLevel level, BlockPos altar, double progress) {
        int count = 18;
        for (int i = 0; i < count; i++) {
            double a = level.random.nextDouble() * Math.PI * 2.0D;
            double r = 1.0D + progress * 5.0D + level.random.nextDouble() * 2.0D;
            double x = altar.getX() + 0.5D + Math.cos(a) * r;
            double z = altar.getZ() + 0.5D + Math.sin(a) * r;
            double y = altar.getY() + 1.0D + level.random.nextDouble() * 5.0D - progress * 1.5D;
            level.sendParticles(GOLD_DUST, x, y, z, 1, 0.1D, 0.1D, 0.1D, -0.01D);
            level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.08D, 0.08D, 0.08D, -0.01D);
        }
    }

    private static void spawnCrackParticles(ServerLevel level, BlockPos center) {
        int[][] muralPoints = {
                {0, 16, -28}, {-16, 15, -28}, {16, 15, -28}, {-8, 17, -28},
                {0, 16, 28}, {-16, 16, 28}, {16, 16, 28}, {8, 15, 28},
                {-28, 16, 0}, {-28, 15, -8}, {-28, 16, 8}, {-28, 17, 12},
                {28, 16, 0}, {28, 15, -8}, {28, 16, 8}, {28, 17, 12}
        };
        BlockParticleOption crack = new BlockParticleOption(ParticleTypes.BLOCK,
                Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
        for (int[] p : muralPoints) {
            if (level.random.nextInt(4) != 0) {
                continue;
            }
            BlockPos wp = TempleLayout.world(center, p[0], p[1], p[2]);
            level.sendParticles(crack, wp.getX() + 0.5D, wp.getY() + 0.5D, wp.getZ() + 0.5D,
                    2, 0.3D, 0.4D, 0.3D, 0.02D);
        }
    }

    public static void setTempleLights(ServerLevel level, BlockPos center, boolean on) {
        BlockState from = on ? Blocks.GRAY_STAINED_GLASS.defaultBlockState() : Blocks.SEA_LANTERN.defaultBlockState();
        BlockState to = on ? Blocks.SEA_LANTERN.defaultBlockState() : Blocks.GRAY_STAINED_GLASS.defaultBlockState();
        for (int lx = -33; lx <= 33; lx++) {
            for (int lz = -33; lz <= 33; lz++) {
                for (int ly = 0; ly <= 28; ly++) {
                    BlockPos pos = TempleLayout.world(center, lx, ly, lz);
                    if (level.getBlockState(pos) == from) {
                        level.setBlock(pos, to, 2);
                    }
                }
            }
        }
    }

    public static void broadcastRitual(ServerLevel level, TempleState state, int event) {
        BlockPos altar = TempleLayout.altarCenter(state.center);
        for (ServerPlayer player : level.players()) {
            if (!withinWatchArea(state.center, player.blockPosition())) {
                continue;
            }
            PacketDistributor.sendToPlayer(player, new TempleRitualPayload(state.ritualActive, state.ritualTicks,
                    event, altar.getX(), altar.getY(), altar.getZ()));
        }
    }

    public static boolean withinWatchArea(BlockPos center, BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dy = pos.getY() - center.getY();
        int dz = pos.getZ() - center.getZ();
        return Math.abs(dx) <= 42 && Math.abs(dz) <= 42 && dy >= -3 && dy <= 36;
    }

    // ===== Boss 战斗与失败重置 =====
    private static void tickBossFight(ServerLevel level, TempleSavedData data, TempleState state) {
        Entity boss = findBossEntity(level, data, state);
        if (boss != null) {
            if (!boss.getUUID().toString().equals(state.bossUuid)) {
                state.bossUuid = boss.getUUID().toString();
                data.put(state);
            }
            if (boss instanceof SeraphimPhase3Entity phase3 && phase3.isPhase3DeathActive()) {
                handleBossDefeated(level, data, state);
                return;
            }
        }
        boolean anyInRadius = false;
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && TempleLayout.inFightRadius(state.center, player)) {
                anyInRadius = true;
                break;
            }
        }
        if (anyInRadius) {
            if (state.emptyTicks != 0) {
                state.emptyTicks = 0;
                data.put(state);
            }
        } else {
            state.emptyTicks++;
            if (state.emptyTicks >= TempleLayout.EMPTY_RESET_TICKS) {
                resetTemple(level, data, state, true);
                return;
            }
            if (state.emptyTicks % 20 == 0) {
                data.markDirtyNow();
            }
        }
    }

    public static Entity findBossEntity(ServerLevel level, TempleSavedData data, TempleState state) {
        if (state.bossUuid != null && !state.bossUuid.isEmpty()) {
            try {
                Entity e = level.getEntity(UUID.fromString(state.bossUuid));
                if (e != null && e.isAlive() && !e.isRemoved()) {
                    return e;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        BlockPos altar = TempleLayout.altarCenter(state.center);
        AABB box = new AABB(altar).inflate(96.0D, 64.0D, 96.0D);
        List<Entity> list = level.getEntitiesOfClass(Entity.class, box,
                e -> (e instanceof SeraphimEntity || e instanceof SeraphimPhase3Entity)
                        && state.id.equals(e.getPersistentData().getString(TAG_BOSS)) && !e.isRemoved());
        Entity found = null;
        for (Entity e : list) {
            found = e;
            if (e.isAlive()) {
                break;
            }
        }
        if (found != null) {
            state.bossUuid = found.getUUID().toString();
            data.put(state);
        }
        return found;
    }

    private static void discardTempleBosses(ServerLevel level, TempleState state) {
        BlockPos altar = TempleLayout.altarCenter(state.center);
        AABB box = new AABB(altar).inflate(96.0D, 64.0D, 96.0D);
        List<Entity> list = level.getEntitiesOfClass(Entity.class, box,
                e -> (e instanceof SeraphimEntity || e instanceof SeraphimPhase3Entity)
                        && state.id.equals(e.getPersistentData().getString(TAG_BOSS)));
        for (Entity e : list) {
            if (!e.isRemoved()) {
                e.discard();
            }
        }
    }

    private static void handleBossDefeated(ServerLevel level, TempleSavedData data, TempleState state) {
        BlockPos altar = TempleLayout.altarCenter(state.center);
        resetTemple(level, data, state, false);
        level.sendParticles(ParticleTypes.END_ROD, altar.getX() + 0.5D, altar.getY() + 3.0D, altar.getZ() + 0.5D,
                160, 4.0D, 3.0D, 4.0D, 0.08D);
        level.sendParticles(GOLD_DUST, altar.getX() + 0.5D, altar.getY() + 3.0D, altar.getZ() + 0.5D,
                120, 4.5D, 3.5D, 4.5D, 0.06D);
        level.playSound(null, altar, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.2F, 0.9F);
    }

    // 重置神殿挑战：清 Boss/骑士/展示/机关/圣印/底座锁定并递增周期；普通宝箱与远古固定奖励状态保持不变
    public static void resetTemple(ServerLevel level, TempleSavedData data, TempleState state, boolean discardBoss) {
        if (discardBoss) {
            discardTempleBosses(level, state);
        }
        discardPaladin(level, state);
        removeAllDisplays(level, state.center);
        closeAllSecretPassages(level, state);
        setTempleLights(level, state.center, true);
        state.resetChallenges();
        clearSkippers(state.id);
        // 三台净化控制台回到状态 0，救赎奖励重新开放；清除未拾取的救赎圣印掉落物（旧周期物品亦失效）
        for (int i = 0; i < TempleLayout.CONSOLES.length; i++) {
            BlockPos consolePos = TempleLayout.consolePos(state.center, i);
            level.setBlock(consolePos, consoleState(i, 0), 3);
        }
        clearRedemptionDrops(level, state.center);
        data.put(state);
        BlockPos altar = TempleLayout.altarCenter(state.center);
        for (ServerPlayer player : level.players()) {
            if (withinWatchArea(state.center, player.blockPosition())) {
                PacketDistributor.sendToPlayer(player, new TempleRitualPayload(false, 0, EVENT_STOP,
                        altar.getX(), altar.getY(), altar.getZ()));
            }
        }
    }

    // 实体加入世界时同步神殿 Boss 标记（阶段转换生成的新实体继承当前神殿 Boss 归属）
    public static void onBossLikeJoin(ServerLevel level, Entity entity) {
        if (!(entity instanceof SeraphimEntity || entity instanceof SeraphimPhase3Entity)) {
            return;
        }
        if (!entity.getPersistentData().getString(TAG_BOSS).isEmpty()) {
            return;
        }
        TempleSavedData data = TempleSavedData.get(level.getServer());
        for (TempleState state : data.all()) {
            if (!state.bossFightActive && !state.ritualActive) {
                continue;
            }
            BlockPos altar = TempleLayout.altarCenter(state.center);
            double dx = entity.getX() - (altar.getX() + 0.5D);
            double dz = entity.getZ() - (altar.getZ() + 0.5D);
            if (dx * dx + dz * dz <= 100.0D * 100.0D) {
                entity.getPersistentData().putString(TAG_BOSS, state.id);
                state.bossUuid = entity.getUUID().toString();
                data.put(state);
                return;
            }
        }
    }

    // 玩家交互公共结果
    public static void giveSeal(ServerPlayer player, TempleState state, TempleSealType type) {
        ItemStack stack = TempleSealItem.createMarked(type, state.id, state.cycle);
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    public static void actionBar(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }
}
