package com.seraphim.mod.item;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.temple.TempleSealType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

import java.util.List;

// 神殿圣印物品：记录所属神殿 ID 与周期（cycle），底座只接受当前周期对应神殿的圣印，
// 从而保证炽天使被击败后必须重新完成挑战，不能拿旧周期圣印跳过挑战。
public class TempleSealItem extends Item {
    public static final String TAG_TEMPLE = "TempleId";
    public static final String TAG_CYCLE = "TempleCycle";
    public final TempleSealType sealType;

    public TempleSealItem(TempleSealType sealType, Properties properties) {
        super(properties);
        this.sealType = sealType;
    }

    public static ItemStack createMarked(TempleSealType type, String templeId, int cycle) {
        ItemStack stack = new ItemStack(com.seraphim.mod.registry.ModItems.sealItem(type));
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_TEMPLE, templeId);
        tag.putInt(TAG_CYCLE, cycle);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    public static boolean matchesTemple(ItemStack stack, String templeId, int cycle) {
        if (!(stack.getItem() instanceof TempleSealItem)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            // 未标记的圣印（仅创造模式获取）允许用于测试；正常玩法只能通过挑战获得带标记圣印
            return true;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(TAG_TEMPLE)) {
            return true;
        }
        return templeId.equals(tag.getString(TAG_TEMPLE)) && tag.getInt(TAG_CYCLE) == cycle;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.seraphim.temple_seal").withStyle(ChatFormatting.GRAY));
    }
}
