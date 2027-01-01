package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.menu.SecretMechanismMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 容器菜单类型注册
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, SeraphimMod.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<SecretMechanismMenu>> SECRET_MECHANISM =
            MENU_TYPES.register("secret_mechanism",
                    () -> IMenuTypeExtension.create(SecretMechanismMenu::new));

    private ModMenus() {}
}
