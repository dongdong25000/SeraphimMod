package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.block.SecretMechanismBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 方块实体注册
public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, SeraphimMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SecretMechanismBlockEntity>> SECRET_MECHANISM =
            BLOCK_ENTITY_TYPES.register("secret_mechanism",
                    () -> BlockEntityType.Builder.of(SecretMechanismBlockEntity::new,
                            ModBlocks.SECRET_MECHANISM.get()).build(null));

    private ModBlockEntities() {}
}
