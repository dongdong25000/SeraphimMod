package com.seraphim.mod.menu;

import com.seraphim.mod.block.SecretMechanismBlockEntity;
import com.seraphim.mod.registry.ModBlocks;
import com.seraphim.mod.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

// 隐藏机关储物界面：三层 3×3 横排（第 1 层为机关所在平面，中心自身格恒为空），层间空一列高度便于区分；
// 下方为玩家物品栏，可取出库存方块，也可把单个方块放入空槽（每格上限 1 个）
public class SecretMechanismMenu extends AbstractContainerMenu {
    public static final int STORAGE_SLOTS = SecretMechanismBlockEntity.SLOT_COUNT;
    public static final int SLOT_X0 = 18;
    public static final int SLOT_Y0 = 18;
    public static final int LAYER_STEP_X = 72;
    public static final int INV_X0 = 36;
    public static final int INV_Y0 = 94;
    public static final int HOTBAR_Y = 152;

    private final BlockPos pos;

    // 客户端网络构造：客户端没有可信的 BE 数据，使用占位容器接收服务端同步的槽位内容
    public SecretMechanismMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), new SimpleContainer(SecretMechanismBlockEntity.SLOT_COUNT));
    }

    private SecretMechanismMenu(int windowId, Inventory inv, BlockPos pos, Container container) {
        super(ModMenus.SECRET_MECHANISM.get(), windowId);
        this.pos = pos;
        for (int layer = 0; layer < 3; layer++) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    int index = layer * 9 + row * 3 + col;
                    int x = SLOT_X0 + layer * LAYER_STEP_X + col * 18;
                    int y = SLOT_Y0 + row * 18;
                    this.addSlot(new StorageSlot(container, index, x, y));
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, col + row * 9 + 9, INV_X0 + col * 18, INV_Y0 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inv, col, INV_X0 + col * 18, HOTBAR_Y));
        }
    }

    public static SecretMechanismMenu server(int windowId, Inventory inv, BlockPos pos, Container container) {
        return new SecretMechanismMenu(windowId, inv, pos, container);
    }

    public BlockPos getPos() {
        return pos;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level().getBlockState(pos).is(ModBlocks.SECRET_MECHANISM.get())
                && player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack result = stack.copy();
        if (index < STORAGE_SLOTS) {
            if (!this.moveItemStackTo(stack, STORAGE_SLOTS, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            if (!(stack.getItem() instanceof BlockItem)) {
                return ItemStack.EMPTY;
            }
            int targetIndex = -1;
            for (int i = 0; i < STORAGE_SLOTS; i++) {
                Slot target = this.slots.get(i);
                if (!target.hasItem() && target.mayPlace(stack)) {
                    targetIndex = i;
                    break;
                }
            }
            if (targetIndex < 0) {
                return ItemStack.EMPTY;
            }
            this.slots.get(targetIndex).setByPlayer(stack.copyWithCount(1));
            stack.shrink(1);
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return result;
    }

    // 储存槽：每格只接受 1 个方块物品；第 1 层中心（机关本体）恒为空不可放入
    private static class StorageSlot extends Slot {
        StorageSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !SecretMechanismBlockEntity.isSelfSlot(this.getSlotIndex())
                    && stack.getItem() instanceof BlockItem;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            return 1;
        }
    }
}
