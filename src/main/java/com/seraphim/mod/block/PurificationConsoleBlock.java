package com.seraphim.mod.block;

import com.mojang.serialization.MapCodec;
import com.seraphim.mod.temple.TempleLayout;
import com.seraphim.mod.temple.TempleManager;
import com.seraphim.mod.temple.TempleSavedData;
import com.seraphim.mod.temple.TempleState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 救赎大厅三重净化控制台：横向 FACING + 四值 STAGE(0..3)，三种方块共用同一套状态管理，
// 右键依次切换 0→1→2→3→0，只改变被操作的那一台；状态数据在神殿存档中独立保存。
public class PurificationConsoleBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 3);

    public enum Kind {
        WING(0xFFF3D8, 0xFFD98A),
        TEARDROP(0xBFE4FF, 0xE8F6FF),
        RADIANCE(0xFFD46A, 0xFFF2C4);

        public final int mainRgb;
        public final int accentRgb;

        Kind(int mainRgb, int accentRgb) {
            this.mainRgb = mainRgb;
            this.accentRgb = accentRgb;
        }
    }

    // 防止主/副手双包或长按连发在极短时间内重复切台
    private static final Map<UUID, Long> CONSOLE_ACTION_TICK = new HashMap<>();

    private final Kind kind;

    public PurificationConsoleBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(STAGE, 0));
    }

    public Kind kind() {
        return kind;
    }

    public static int stageOf(BlockState state) {
        return state.hasProperty(STAGE) ? state.getValue(STAGE) : 0;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(properties -> new PurificationConsoleBlock(this.kind, properties));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(STAGE, 0);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            interact(serverLevel, serverPlayer, pos);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    // 服务端统一交互入口：神殿内由 TempleEvents 取消原版交互后调用，非神殿位置直接由方块自身调用
    public static void interact(ServerLevel level, ServerPlayer player, BlockPos pos) {
        BlockState current = level.getBlockState(pos);
        if (!(current.getBlock() instanceof PurificationConsoleBlock block)) {
            return;
        }
        long now = level.getGameTime();
        Long last = CONSOLE_ACTION_TICK.get(player.getUUID());
        if (last != null && now - last < 3L) {
            return;
        }
        CONSOLE_ACTION_TICK.put(player.getUUID(), now);

        TempleSavedData data = null;
        TempleState temple = null;
        int index = -1;
        if (level.dimension() == Level.NETHER) {
            TempleSavedData found = TempleSavedData.get(level.getServer());
            TempleState st = found.findAt(pos, 42, 42, 12);
            if (st != null) {
                for (int i = 0; i < TempleLayout.CONSOLES.length; i++) {
                    int[] c = TempleLayout.CONSOLES[i];
                    if (TempleLayout.matchesLocal(st.center, pos, c[0], c[1], c[2])) {
                        index = i;
                        break;
                    }
                }
                if (index >= 0) {
                    data = found;
                    temple = st;
                }
            }
        }
        if (temple != null && temple.redemptionSolved) {
            TempleManager.actionBar(player, "message.seraphim.temple.console_done");
            return;
        }
        int next = (stageOf(current) + 1) % TempleLayout.CONSOLE_STATES;
        if (temple != null && index >= 0) {
            next = (temple.consoleStates[index] + 1) % TempleLayout.CONSOLE_STATES;
            temple.consoleStates[index] = next;
            data.put(temple);
        }
        BlockState updated = block.defaultBlockState()
                .setValue(FACING, current.getValue(FACING))
                .setValue(STAGE, next);
        level.setBlock(pos, updated, 3);
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.8F,
                0.8F + next * 0.15F);
        spawnCycleParticles(level, pos, block.kind, next);
        if (temple == null || index < 0) {
            return;
        }
        TempleManager.actionBar(player, "message.seraphim.temple.console_state", index + 1, next + 1);
        boolean solved = true;
        for (int i = 0; i < 3; i++) {
            if (temple.consoleStates[i] != TempleLayout.CONSOLE_ANSWER[i]) {
                solved = false;
                break;
            }
        }
        if (solved) {
            temple.redemptionSolved = true;
            temple.redemptionSealAvailable = true;
            // 圣印直接落于中央祭台并锁定结算，之后右键控制台不会再次生成
            temple.redemptionSealTaken = true;
            data.put(temple);
            TempleManager.onConsoleSpawnedOrSolved(level, temple);
            for (ServerPlayer p : level.players()) {
                if (TempleManager.withinWatchArea(temple.center, p.blockPosition())) {
                    TempleManager.actionBar(p, "message.seraphim.temple.redemption_solved");
                }
            }
        }
    }

    private static void spawnCycleParticles(ServerLevel level, BlockPos pos, Kind kind, int stage) {
        DustParticleOptions main = dust(kind.mainRgb, 1.0F);
        DustParticleOptions accent = dust(kind.accentRgb, 0.9F);
        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.95D;
        double z = pos.getZ() + 0.5D;
        int count = 5 + stage * 2;
        level.sendParticles(main, x, y + stage * 0.06D, z, count, 0.32D, 0.28D, 0.32D, 0.01D);
        level.sendParticles(accent, x, y + 0.25D, z, count / 2 + 1, 0.22D, 0.2D, 0.22D, 0.008D);
        if (stage == 3) {
            level.sendParticles(ParticleTypes.END_ROD, x, y + 0.45D, z, 4, 0.18D, 0.3D, 0.18D, 0.015D);
        }
    }

    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(new Vector3f(
                ((rgb >> 16) & 0xFF) / 255.0F,
                ((rgb >> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F), scale);
    }
}
