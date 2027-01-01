package com.seraphim.mod.command;

import com.mojang.brigadier.context.CommandContext;
import com.seraphim.mod.temple.HeavenlyTempleBuilder;
import com.seraphim.mod.temple.TempleSavedData;
import com.seraphim.mod.temple.TempleState;
import com.seraphim.mod.temple.TempleStructureGenerator;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

// 神殿定位指令：/seraphim_temple locate，优先返回最近的已生成神殿；
// 尚未生成时在下界按确定性候选寻找最近的可用位置并即时搭建。
public final class TempleCommands {
    private TempleCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("seraphim_temple")
                .then(Commands.literal("locate").executes(TempleCommands::locate)));
    }

    private static int locate(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        BlockPos from = BlockPos.containing(source.getPosition());
        if (!(source.getLevel() instanceof ServerLevel level) || level.dimension() != Level.NETHER) {
            source.sendFailure(Component.translatable("command.seraphim.temple.not_in_nether"));
            return 0;
        }
        TempleSavedData data = TempleSavedData.get(source.getServer());
        TempleState nearest = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (TempleState state : data.all()) {
            double d = state.center.distSqr(from);
            if (d < bestDistSqr) {
                bestDistSqr = d;
                nearest = state;
            }
        }
        BlockPos target;
        boolean generatedNow = false;
        if (nearest != null) {
            target = nearest.center;
        } else {
            target = TempleStructureGenerator.forceGenerateNearest(level, data, from);
            if (target == null) {
                source.sendFailure(Component.translatable("command.seraphim.temple.locate.none"));
                return 0;
            }
            generatedNow = true;
        }
        int dist = (int) Math.round(Math.sqrt(target.distSqr(from)));
        String id = HeavenlyTempleBuilder.templeIdForChunk(target.getX() >> 4, target.getZ() >> 4);
        String key = generatedNow ? "command.seraphim.temple.locate.generated"
                : "command.seraphim.temple.locate.found";
        MutableComponent message = Component.translatable(key, id,
                target.getX(), target.getY(), target.getZ(), dist);
        final BlockPos finalTarget = target;
        if (source.getEntity() instanceof ServerPlayer && source.hasPermission(2)) {
            // 传送到神殿北侧入口外侧，避免落入地基方块
            String tpCommand = "/tp @s " + (finalTarget.getX() + 0.5D) + " "
                    + (finalTarget.getY() + 2.0D) + " " + (finalTarget.getZ() - 36.5D);
            message.append(Component.literal(" [传送]").withStyle(style -> style
                    .withColor(ChatFormatting.AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tpCommand))));
        }
        source.sendSuccess(() -> message, false);
        return 1;
    }
}
