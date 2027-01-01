package com.seraphim.mod.block;

import com.seraphim.mod.menu.SecretMechanismMenu;
import com.seraphim.mod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

// 神殿隐藏墙机关方块：神殿内三处由 TempleEvents 按坐标处理开启/关闭秘密通道；
// 其他位置放置的同款方块可作为 3×3×3 方块储存器使用（普通右键储存，潜行右键查看，挖掉时库存方块直接掉落）
public class SecretMechanismBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public SecretMechanismBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SecretMechanismBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return (BlockEntityTicker<T>) (BlockEntityTicker<SecretMechanismBlockEntity>) SecretMechanismBlockEntity::serverTick;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                openViewMenu(serverPlayer, pos);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level instanceof ServerLevel serverLevel && serverLevel.getBlockEntity(pos) instanceof SecretMechanismBlockEntity be) {
            int stored = be.storeFront(serverLevel, pos, state.getValue(FACING));
            if (player instanceof ServerPlayer serverPlayer) {
                if (stored > 0) {
                    serverLevel.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.9F, 1.2F);
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.seraphim.secret_mechanism.stored", stored), true);
                } else {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.seraphim.secret_mechanism.nothing"), true);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static void openViewMenu(ServerPlayer player, BlockPos pos) {
        player.openMenu(new SimpleMenuProvider(
                        (windowId, inv, p) -> SecretMechanismMenu.server(windowId, inv, pos,
                                p.level().getBlockEntity(pos) instanceof SecretMechanismBlockEntity be
                                        ? be : new SimpleContainer(SecretMechanismBlockEntity.SLOT_COUNT)),
                        Component.translatable("container.seraphim.secret_mechanism")),
                buf -> buf.writeBlockPos(pos));
    }

    // 方块实体数据在 BlockItem.place 中先于 setPlacedBy 载入：放置后若库存非空，登记自动回填
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel && level.getBlockEntity(pos) instanceof SecretMechanismBlockEntity be && !be.isEmpty()) {
            be.setArmed(true);
        }
    }

    // 挖掉时把库存里的方块逐一掉落，机关本体按普通掉落表掉落且不再携带库存数据（避免复制）
    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        if (!level.isClientSide && blockEntity instanceof SecretMechanismBlockEntity be && !be.isEmpty()) {
            for (int i = 0; i < be.getContainerSize(); i++) {
                ItemStack stack = be.getItem(i);
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack);
                }
            }
            be.clearContent();
        }
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }
}
