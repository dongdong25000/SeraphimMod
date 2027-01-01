package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.block.PurificationConsoleBlock;
import com.seraphim.mod.block.SecretMechanismBlock;
import com.seraphim.mod.block.SecretMechanismBlockEntity;
import com.seraphim.mod.command.TempleCommands;
import com.seraphim.mod.entity.TempleSealDisplayEntity;
import com.seraphim.mod.item.TempleSealItem;
import com.seraphim.mod.temple.TempleLayout;
import com.seraphim.mod.temple.TempleManager;
import com.seraphim.mod.temple.TempleSavedData;
import com.seraphim.mod.temple.TempleSealType;
import com.seraphim.mod.temple.TempleState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 神殿服务端事件：世界 tick 驱动、右键底座/机关/控制台/宝箱交互、Boss 实体加入时继承神殿归属
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class TempleEvents {
    private TempleEvents() {}

    // 防止单次右键被方块事件与展示实体事件重复处理（或长按右键连续触发）导致刚放上就取回
    private static final Map<UUID, Long> PEDESTAL_ACTION_TICK = new HashMap<>();
    // 空手右键时客户端会对主手和副手各发一次 useItemOn，需按玩家短时间去重，否则机关会一开一关互相抵消
    private static final Map<UUID, Long> SECRET_ACTION_TICK = new HashMap<>();

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        TempleCommands.register(event);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        TempleManager.tick(server);
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && !event.loadedFromDisk()) {
            TempleManager.onBossLikeJoin(level, event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        BlockPos pos = event.getPos();
        // 三台净化控制台：状态机、同步与救赎结算全部由 Serverside 方块逻辑处理；双端取消避免副手重复及原版放置逻辑
        if (event.getLevel().getBlockState(pos).getBlock() instanceof PurificationConsoleBlock) {
            if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level
                    && event.getHand() == InteractionHand.MAIN_HAND) {
                PurificationConsoleBlock.interact(level, player, pos);
            }
            cancel(event);
            return;
        }
        // 0. 隐藏机关：客户端与服务端一并取消，统一交由服务端处理，避免空手/潜行时副手包重复触发或原版放方块逻辑抢先
        if (event.getLevel().getBlockState(pos).getBlock() instanceof SecretMechanismBlock) {
            if (event.getEntity() instanceof ServerPlayer player) {
                if (event.getLevel() instanceof ServerLevel level && event.getHand() == InteractionHand.MAIN_HAND) {
                    handleMechanism(level, player, pos);
                }
            }
            cancel(event);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.NETHER) {
            return;
        }
        TempleSavedData data = TempleSavedData.get(level.getServer());
        TempleState state = data.findAt(pos, 42, 42, 12);
        if (state == null) {
            return;
        }
        // 1. 三个圣印底座
        for (int i = 0; i < TempleLayout.PEDESTALS.length; i++) {
            int[] p = TempleLayout.PEDESTALS[i];
            if (TempleLayout.matchesLocal(state.center, pos, p[0], p[1], p[2])) {
                handlePedestal(level, data, state, player, i);
                cancel(event);
                return;
            }
        }
        // 2. 中央护符机关（救赎圣印显现后可右键取走）
        if (TempleLayout.matchesLocal(state.center, pos, TempleLayout.CENTER_MECH_X,
                TempleLayout.CENTER_MECH_Y, TempleLayout.CENTER_MECH_Z)) {
            if (state.redemptionSealAvailable && !state.redemptionSealTaken) {
                takeRedemptionSeal(level, data, state, player, TempleLayout.redemptionSealDisplayPos(state.center));
            } else if (!state.redemptionSolved) {
                TempleManager.actionBar(player, "message.seraphim.temple.redemption_locked");
            }
            cancel(event);
            return;
        }
        // 4. 普通宝箱与远古宝藏箱：记录开启/领取状态，保留原版箱子交互
        for (int i = 0; i < TempleLayout.CHESTS.length; i++) {
            int[] c = TempleLayout.CHESTS[i];
            if (TempleLayout.matchesLocal(state.center, pos, c[0], c[1], c[2])) {
                if (i == TempleLayout.ANCIENT_CHEST_INDEX) {
                    if (!state.ancientTreasureClaimed) {
                        state.ancientTreasureClaimed = true;
                        data.put(state);
                    }
                } else if (!state.chestOpened[i]) {
                    state.chestOpened[i] = true;
                    data.put(state);
                }
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.NETHER) {
            return;
        }
        if (!(event.getTarget() instanceof TempleSealDisplayEntity display)) {
            return;
        }
        BlockPos pos = display.blockPosition();
        TempleSavedData data = TempleSavedData.get(level.getServer());
        TempleState state = data.findAt(pos, 42, 42, 12);
        if (state == null) {
            return;
        }
        // 底座上的圣印展示实体：转交底座逻辑（放置/取回）
        for (int i = 0; i < 3; i++) {
            BlockPos pd = TempleLayout.pedestalDisplayPos(state.center, i);
            if (pd.equals(pos)) {
                handlePedestal(level, data, state, player, i);
                cancel(event);
                return;
            }
        }
        // 圣辉密室的观测圣印
        BlockPos holyPos = TempleLayout.holySealDisplayPos(state.center);
        if (holyPos.equals(pos) && display.getSealType() == TempleSealType.OBSERVATION) {
            if (!state.observeSealTaken) {
                state.observeSealTaken = true;
                state.sealAcquired[0] = true;
                TempleManager.removeDisplaysAt(level, pos);
                TempleManager.giveSeal(player, state, TempleSealType.OBSERVATION);
                data.put(state);
                TempleManager.spawnSealBurst(level, pos, TempleSealType.OBSERVATION);
                level.playSound(null, pos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.4F);
                TempleManager.actionBar(player, "message.seraphim.temple.observe_taken");
            }
            cancel(event);
            return;
        }
        // 救赎大厅中央机关显现的救赎圣印
        BlockPos redemptionPos = TempleLayout.redemptionSealDisplayPos(state.center);
        if (redemptionPos.equals(pos) && display.getSealType() == TempleSealType.REDEMPTION) {
            if (state.redemptionSealAvailable && !state.redemptionSealTaken) {
                takeRedemptionSeal(level, data, state, player, pos);
            }
            cancel(event);
        }
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void cancel(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static void handlePedestal(ServerLevel level, TempleSavedData data, TempleState state,
                                       ServerPlayer player, int index) {
        if (state.baseLocked) {
            TempleManager.actionBar(player, "message.seraphim.temple.pedestal_locked");
            return;
        }
        long now = level.getGameTime();
        Long last = PEDESTAL_ACTION_TICK.get(player.getUUID());
        if (last != null && now - last < 6L) {
            return;
        }
        TempleSealType expected = TempleManager.pedestalSeal(index);
        BlockPos displayPos = TempleLayout.pedestalDisplayPos(state.center, index);
        if (state.basePlaced[index]) {
            if (!player.isShiftKeyDown()) {
                TempleManager.actionBar(player, "message.seraphim.temple.seal_retrieve_hint");
                return;
            }
            PEDESTAL_ACTION_TICK.put(player.getUUID(), now);
            state.basePlaced[index] = false;
            TempleManager.removeDisplaysAt(level, displayPos);
            TempleManager.giveSeal(player, state, expected);
            data.put(state);
            level.playSound(null, displayPos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.9F, 1.3F);
            TempleManager.actionBar(player, "message.seraphim.temple.seal_retrieved");
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof TempleSealItem seal) || seal.sealType != expected) {
            TempleManager.actionBar(player, "message.seraphim.temple.seal_wrong");
            return;
        }
        if (!TempleSealItem.matchesTemple(held, state.id, state.cycle)) {
            TempleManager.actionBar(player, "message.seraphim.temple.seal_stale");
            return;
        }
        PEDESTAL_ACTION_TICK.put(player.getUUID(), now);
        held.shrink(1);
        state.basePlaced[index] = true;
        state.sealAcquired[index] = true;
        data.put(state);
        TempleManager.spawnDisplay(level, displayPos, expected);
        TempleManager.spawnSealBurst(level, displayPos, expected);
        level.playSound(null, displayPos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.2F);
        TempleManager.actionBar(player, "message.seraphim.temple.seal_placed");
        if (state.basePlaced[0] && state.basePlaced[1] && state.basePlaced[2]) {
            TempleManager.startRitual(level, data, state);
        }
    }

    // 隐藏机关统一交互：潜行右键查看库存；普通右键 非神殿机关=储存前方 3×3×3，
    // 神殿三处机关=开关秘密通道（开启即把通道方块存入库存，关闭即消耗库存原位回填）
    private static void handleMechanism(ServerLevel level, ServerPlayer player, BlockPos pos) {
        long now = level.getGameTime();
        Long last = SECRET_ACTION_TICK.get(player.getUUID());
        if (last != null && now - last < 4L) {
            return;
        }
        SECRET_ACTION_TICK.put(player.getUUID(), now);
        if (player.isShiftKeyDown()) {
            SecretMechanismBlock.openViewMenu(player, pos);
            return;
        }
        if (level.dimension() == Level.NETHER) {
            TempleSavedData data = TempleSavedData.get(level.getServer());
            TempleState state = data.findAt(pos, 42, 42, 12);
            if (state != null) {
                for (int i = 0; i < TempleLayout.SECRET_MECHANISMS.length; i++) {
                    int[] m = TempleLayout.SECRET_MECHANISMS[i];
                    if (TempleLayout.matchesLocal(state.center, pos, m[0], m[1], m[2])) {
                        toggleTempleSecret(level, data, state, player, i, pos);
                        return;
                    }
                }
            }
        }
        if (level.getBlockEntity(pos) instanceof SecretMechanismBlockEntity be) {
            Direction facing = level.getBlockState(pos).getValue(SecretMechanismBlock.FACING);
            // 前方有可存方块则收纳；前方为空且库存有方块则消耗库存放回原位（与神殿开关同一套收纳/放置逻辑）
            int stored = be.storeFront(level, pos, facing);
            if (stored > 0) {
                level.playSound(null, pos, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.9F, 1.2F);
                level.sendParticles(ParticleTypes.END_ROD,
                        pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, 18, 0.5D, 0.5D, 0.5D, 0.02D);
                TempleManager.actionBar(player, "message.seraphim.secret_mechanism.stored", stored);
                return;
            }
            int placed = be.fillFront(level, pos, facing);
            if (placed > 0) {
                level.playSound(null, pos, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.9F, 1.1F);
                level.sendParticles(ParticleTypes.END_ROD,
                        pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, 18, 0.5D, 0.5D, 0.5D, 0.02D);
                TempleManager.actionBar(player, "message.seraphim.secret_mechanism.placed", placed);
            } else {
                TempleManager.actionBar(player, "message.seraphim.secret_mechanism.nothing");
            }
        }
    }

    private static void toggleTempleSecret(ServerLevel level, TempleSavedData data, TempleState state,
                                           ServerPlayer player, int index, BlockPos pos) {
        boolean open = !TempleManager.isSecretPassageOpen(level, state, index);
        if (open) {
            TempleManager.openSecretPassage(level, state, index);
            if (index == 0) {
                TempleManager.ensureObservationSeal(level, state);
            }
        } else {
            TempleManager.closeSecretPassage(level, state, index);
        }
        data.put(state);
        level.playSound(null, pos, open ? SoundEvents.STONE_BUTTON_CLICK_ON : SoundEvents.STONE_BUTTON_CLICK_OFF,
                SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(open ? ParticleTypes.END_ROD : ParticleTypes.SMOKE,
                pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 18, 0.35D, 0.35D, 0.35D, 0.02D);
        TempleManager.actionBar(player, open ? "message.seraphim.temple.secret_open"
                : "message.seraphim.temple.secret_close");
    }

    private static void takeRedemptionSeal(ServerLevel level, TempleSavedData data, TempleState state,
                                           ServerPlayer player, BlockPos displayPos) {
        state.redemptionSealTaken = true;
        state.sealAcquired[2] = true;
        TempleManager.removeDisplaysAt(level, displayPos);
        TempleManager.giveSeal(player, state, TempleSealType.REDEMPTION);
        data.put(state);
        TempleManager.spawnSealBurst(level, displayPos, TempleSealType.REDEMPTION);
        level.playSound(null, displayPos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.0F, 1.3F);
        TempleManager.actionBar(player, "message.seraphim.temple.redemption_taken");
    }
}
