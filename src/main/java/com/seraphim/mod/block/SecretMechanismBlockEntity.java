package com.seraphim.mod.block;

import com.seraphim.mod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// 隐藏机关内部储存：27 格（3 层 × 3×3），每格最多 1 个方块；
// 第 1 层为机关自身所在的 3×3 平面（中心 slot 4 即机关本体，恒为空不可存），第 2/3 层分别为沿朝向向前 1/2 格；
// 层内按 从上到下、从左到右 排列：slot = layer*9 + row*3 + col，与神殿隐藏通道的 3×3×3 空间完全重合
public class SecretMechanismBlockEntity extends BlockEntity implements Container {
    public static final int SLOT_COUNT = 27;
    public static final int SELF_SLOT = 4;
    public static final String TAG_ITEMS = "Items";
    public static final String TAG_ARMED = "Armed";

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    // 拆下重放后为 true：当前方 3×3×3 出现空气时自动消耗库存回填；手动储存会将其关闭避免刚存进去又填回来
    private boolean armed;

    public SecretMechanismBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SECRET_MECHANISM.get(), pos, state);
    }

    public boolean isArmed() {
        return armed;
    }

    public void setArmed(boolean armed) {
        if (this.armed != armed) {
            this.armed = armed;
            setChanged();
        }
    }

    public int storedCount() {
        int n = 0;
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                n++;
            }
        }
        return n;
    }

    public static boolean isSelfSlot(int slot) {
        return slot == SELF_SLOT;
    }

    // 槽位对应的世界坐标：layer 0 为机关所在平面（中心 slot 4 对应机关自身），layer 1/2 为向前第 1/2 格
    public static BlockPos slotTarget(BlockPos pos, Direction facing, int slot) {
        int layer = slot / 9;
        int rem = slot % 9;
        int row = rem / 3;
        int col = rem % 3;
        Direction right = facing.getClockWise();
        return pos.relative(facing, layer)
                .offset(right.getStepX() * (col - 1), 1 - row, right.getStepZ() * (col - 1));
    }

    // 右键储存：把前方 3×3×3 中方块按 近→远、上→下、左→右 填进空槽并移除世界中的方块
    public int storeFront(ServerLevel level, BlockPos pos, Direction facing) {
        int stored = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (isSelfSlot(slot) || !items.get(slot).isEmpty()) {
                continue;
            }
            BlockPos target = slotTarget(pos, facing, slot);
            BlockState state = level.getBlockState(target);
            if (state.isAir() || state.hasBlockEntity()) {
                continue;
            }
            if (state.getDestroySpeed(level, target) < 0.0F) {
                continue;
            }
            Item item = state.getBlock().asItem();
            if (!(item instanceof BlockItem)) {
                continue;
            }
            items.set(slot, new ItemStack(item, 1));
            level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
            stored++;
        }
        if (stored > 0) {
            armed = false;
            setChanged();
        }
        return stored;
    }

    // 回填/放置：仅对库存中已有方块的槽位，若对应位置是空气则放置并消耗 1 个，返回放置数量
    public int fillFront(ServerLevel level, BlockPos pos, Direction facing) {
        int placed = 0;
        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            if (isSelfSlot(slot)) {
                continue;
            }
            ItemStack stack = items.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (!(stack.getItem() instanceof BlockItem blockItem)) {
                continue;
            }
            BlockPos target = slotTarget(pos, facing, slot);
            if (!level.getBlockState(target).isAir()) {
                continue;
            }
            level.setBlock(target, blockItem.getBlock().defaultBlockState(), 3);
            stack.shrink(1);
            if (stack.isEmpty()) {
                items.set(slot, ItemStack.EMPTY);
            }
            placed++;
        }
        if (placed > 0) {
            if (isEmpty()) {
                armed = false;
            }
            setChanged();
        }
        return placed;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SecretMechanismBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        if (serverLevel.getGameTime() % 5L != 0L) {
            return;
        }
        if (!be.armed || be.isEmpty()) {
            return;
        }
        be.fillFront(serverLevel, pos, state.getValue(SecretMechanismBlock.FACING));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putBoolean(TAG_ARMED, armed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (i == SELF_SLOT) {
                items.set(i, ItemStack.EMPTY);
            } else if (stack.getCount() > 1) {
                items.set(i, stack.copyWithCount(1));
            }
        }
        armed = tag.getBoolean(TAG_ARMED);
    }

    // ===== Container（供菜单读取，只读） =====
    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = items.get(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = stack.split(Math.min(amount, stack.getCount()));
        if (stack.isEmpty()) {
            items.set(slot, ItemStack.EMPTY);
        }
        setChanged();
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = items.get(slot);
        items.set(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (isSelfSlot(slot)) {
            return;
        }
        items.set(slot, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return !isSelfSlot(slot) && items.get(slot).isEmpty() && stack.getCount() == 1
                && stack.getItem() instanceof BlockItem;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void clearContent() {
        items.clear();
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return level != null && level.getBlockEntity(worldPosition) == this
                && player.distanceToSqr(worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D,
                worldPosition.getZ() + 0.5D) <= 64.0D;
    }
}
