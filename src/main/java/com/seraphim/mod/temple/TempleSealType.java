package com.seraphim.mod.temple;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

// 三种圣印的固定顺序：观测/审判/救赎；顺序同时用于底座索引、粒子颜色和挑战映射
public enum TempleSealType {
    OBSERVATION("eye_seal", "item.seraphim.eye_seal"),
    JUDGMENT("judgment_seal", "item.seraphim.judgment_seal"),
    REDEMPTION("redemption_seal", "item.seraphim.redemption_seal");

    public final String itemName;
    public final String translationKey;

    TempleSealType(String itemName, String translationKey) {
        this.itemName = itemName;
        this.translationKey = translationKey;
    }

    public static TempleSealType byIndex(int index) {
        TempleSealType[] values = values();
        return index >= 0 && index < values.length ? values[index] : OBSERVATION;
    }
}
