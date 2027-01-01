package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 炽天使模组专属创造模式物品栏
public final class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SeraphimMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SERAPHIM_TAB =
            CREATIVE_MODE_TABS.register("seraphim", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.seraphim"))
                    .icon(() -> new ItemStack(ModItems.CHAOS_CRYSTAL.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.CHAOS_CRYSTAL.get());
                        output.accept(ModItems.SERAPHIM_HELMET.get());
                        output.accept(ModItems.SERAPHIM_CHESTPLATE.get());
                        output.accept(ModItems.SERAPHIM_LEGGINGS.get());
                        output.accept(ModItems.SERAPHIM_BOOTS.get());
                        output.accept(ModItems.BLOOD_DAGGER.get());
                        output.accept(ModItems.CELESTIAL_PALADIN_GREATSWORD.get());
                        output.accept(ModItems.SOLAR_SCEPTER.get());
                        output.accept(ModItems.BLOOD_DAGGER_BADGE.get());
                        output.accept(ModItems.SOLAR_SPIRIT_SUMMON_STAFF.get());
                        output.accept(ModItems.SAD_HEAD.get());
                        output.accept(ModItems.COLD_FACE_HEAD.get());
                        output.accept(ModItems.ANGRY_HEAD.get());
                        output.accept(ModItems.EAGLE_FACE_HEAD.get());
                        output.accept(ModItems.LION_FACE_HEAD.get());
                        output.accept(ModItems.BULL_FACE_HEAD.get());
                        output.accept(ModItems.EYE_SEAL.get());
                        output.accept(ModItems.JUDGMENT_SEAL.get());
                        output.accept(ModItems.REDEMPTION_SEAL.get());
                        output.accept(ModItems.SECRET_MECHANISM.get());
                        output.accept(ModItems.WING_PURIFICATION_CONSOLE.get());
                        output.accept(ModItems.TEARDROP_PURIFICATION_CONSOLE.get());
                        output.accept(ModItems.RADIANCE_PURIFICATION_CONSOLE.get());
                        output.accept(ModItems.SEAL_PEDESTAL.get());
                        output.accept(ModItems.SERAPHIM_SPAWN_EGG.get());
                        output.accept(ModItems.CELESTIAL_PALADIN_SPAWN_EGG.get());
                    })
                    .build());

    private ModCreativeTabs() {}
}
