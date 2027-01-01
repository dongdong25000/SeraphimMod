package com.seraphim.mod.item;

import com.seraphim.mod.SeraphimMod;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;

// 炽天使铠甲：每件在装备时额外提供 5 点生命值上限，四件合计 +20
public class SeraphimArmorItem extends ArmorItem {
    private final ResourceLocation healthModifierId;

    public SeraphimArmorItem(Holder<ArmorMaterial> material, ArmorItem.Type type, Item.Properties properties) {
        super(material, type, properties);
        this.healthModifierId = ResourceLocation.fromNamespaceAndPath(
                SeraphimMod.MOD_ID, "seraphim_armor_health." + type.getName());
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return super.getDefaultAttributeModifiers().withModifierAdded(
                Attributes.MAX_HEALTH,
                new AttributeModifier(healthModifierId, 5.0D, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.bySlot(this.getEquipmentSlot()));
    }
}
