package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.block.PurificationConsoleBlock;
import com.seraphim.mod.block.SealPedestalBlock;
import com.seraphim.mod.block.SecretMechanismBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

// 「失落的天界圣殿」专用功能方块：黑白高对比度材质，不走原版方块
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SeraphimMod.MOD_ID);

    public static final DeferredBlock<SecretMechanismBlock> SECRET_MECHANISM =
            BLOCKS.register("secret_mechanism", () -> new SecretMechanismBlock(BlockBehaviour.Properties.of()
                    .strength(1.75F, 1200.0F)
                    .sound(SoundType.METAL)));

    // 救赎大厅三重净化控制台：三个独立方块，各自带 facing + stage(0..3)，共 12 种状态外观
    public static final DeferredBlock<PurificationConsoleBlock> WING_PURIFICATION_CONSOLE =
            BLOCKS.register("wing_purification_console", () -> new PurificationConsoleBlock(
                    PurificationConsoleBlock.Kind.WING,
                    BlockBehaviour.Properties.of()
                            .strength(3.5F, 1200.0F)
                            .sound(SoundType.METAL)
                            .lightLevel(state -> 7 * PurificationConsoleBlock.stageOf(state) / 3)));

    public static final DeferredBlock<PurificationConsoleBlock> TEARDROP_PURIFICATION_CONSOLE =
            BLOCKS.register("teardrop_purification_console", () -> new PurificationConsoleBlock(
                    PurificationConsoleBlock.Kind.TEARDROP,
                    BlockBehaviour.Properties.of()
                            .strength(3.5F, 1200.0F)
                            .sound(SoundType.METAL)
                            .lightLevel(state -> 7 * PurificationConsoleBlock.stageOf(state) / 3)));

    public static final DeferredBlock<PurificationConsoleBlock> RADIANCE_PURIFICATION_CONSOLE =
            BLOCKS.register("radiance_purification_console", () -> new PurificationConsoleBlock(
                    PurificationConsoleBlock.Kind.RADIANCE,
                    BlockBehaviour.Properties.of()
                            .strength(3.5F, 1200.0F)
                            .sound(SoundType.METAL)
                            .lightLevel(state -> switch (PurificationConsoleBlock.stageOf(state)) {
                                case 1 -> 3;
                                case 2 -> 6;
                                case 3 -> 10;
                                default -> 0;
                            })));

    public static final DeferredBlock<SealPedestalBlock> SEAL_PEDESTAL =
            BLOCKS.register("seal_pedestal", () -> new SealPedestalBlock(BlockBehaviour.Properties.of()
                    .strength(3.5F, 1200.0F)
                    .sound(SoundType.METAL)));

    private ModBlocks() {}
}
