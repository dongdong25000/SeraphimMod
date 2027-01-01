package com.seraphim.mod.temple;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 单座神殿的独立持久化状态：圣印、底座、挑战、机关、仪式、Boss 与宝箱状态均按神殿 ID 保存
public class TempleState {
    public final String id;
    public final BlockPos center;
    public int cycle;
    public boolean generated;

    public final boolean[] sealAcquired = new boolean[3];
    public final boolean[] basePlaced = new boolean[3];
    public boolean baseLocked;
    public boolean observeWallOpen;
    public final boolean[] secretOpen = new boolean[3];
    public boolean judgmentDefeated;
    public final int[] consoleStates = new int[3];
    public boolean redemptionSolved;
    public boolean redemptionSealAvailable;
    public boolean redemptionSealTaken;
    public boolean observeSealTaken;
    public final boolean[] chestOpened = new boolean[TempleLayout.CHESTS.length];
    public boolean ancientTreasureClaimed;

    public boolean ritualActive;
    public int ritualTicks;
    public boolean bossFightActive;
    public String bossUuid = "";
    public long emptyTicks;
    public UUID paladinUuid;
    public boolean paladinSpawned;

    public TempleState(String id, BlockPos center) {
        this.id = id;
        this.center = center;
    }

    public void resetChallenges() {
        cycle++;
        for (int i = 0; i < 3; i++) {
            sealAcquired[i] = false;
            basePlaced[i] = false;
        }
        baseLocked = false;
        observeWallOpen = false;
        for (int i = 0; i < 3; i++) {
            secretOpen[i] = false;
        }
        observeSealTaken = false;
        judgmentDefeated = false;
        paladinSpawned = false;
        paladinUuid = null;
        for (int i = 0; i < 3; i++) {
            consoleStates[i] = 0;
        }
        redemptionSolved = false;
        redemptionSealAvailable = false;
        redemptionSealTaken = false;
        ritualActive = false;
        ritualTicks = 0;
        bossFightActive = false;
        bossUuid = "";
        emptyTicks = 0;
    }

    public boolean allSealsReady() {
        return sealAcquired[0] && sealAcquired[1] && sealAcquired[2];
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", id);
        tag.putInt("Cx", center.getX());
        tag.putInt("Cy", center.getY());
        tag.putInt("Cz", center.getZ());
        tag.putInt("Cycle", cycle);
        tag.putBoolean("Generated", generated);
        tag.putIntArray("SealAcquired", toInts(sealAcquired));
        tag.putIntArray("BasePlaced", toInts(basePlaced));
        tag.putBoolean("BaseLocked", baseLocked);
        tag.putBoolean("ObserveWallOpen", observeWallOpen);
        tag.putIntArray("SecretOpen", toInts(secretOpen));
        tag.putBoolean("ObserveSealTaken", observeSealTaken);
        tag.putBoolean("JudgmentDefeated", judgmentDefeated);
        tag.putIntArray("ConsoleStates", consoleStates);
        tag.putBoolean("RedemptionSolved", redemptionSolved);
        tag.putBoolean("RedemptionSealAvailable", redemptionSealAvailable);
        tag.putBoolean("RedemptionSealTaken", redemptionSealTaken);
        tag.putIntArray("ChestOpened", toInts(chestOpened));
        tag.putBoolean("AncientTreasureClaimed", ancientTreasureClaimed);
        tag.putBoolean("RitualActive", ritualActive);
        tag.putInt("RitualTicks", ritualTicks);
        tag.putBoolean("BossFightActive", bossFightActive);
        tag.putString("BossUuid", bossUuid == null ? "" : bossUuid);
        tag.putLong("EmptyTicks", emptyTicks);
        tag.putBoolean("PaladinSpawned", paladinSpawned);
        if (paladinUuid != null) tag.putUUID("PaladinUuid", paladinUuid);
        return tag;
    }

    public static TempleState load(CompoundTag tag) {
        String id = tag.getString("Id");
        BlockPos center = new BlockPos(tag.getInt("Cx"), tag.getInt("Cy"), tag.getInt("Cz"));
        TempleState state = new TempleState(id, center);
        state.cycle = tag.getInt("Cycle");
        state.generated = tag.getBoolean("Generated");
        fromInts(tag.getIntArray("SealAcquired"), state.sealAcquired);
        fromInts(tag.getIntArray("BasePlaced"), state.basePlaced);
        state.baseLocked = tag.getBoolean("BaseLocked");
        state.observeWallOpen = tag.getBoolean("ObserveWallOpen");
        fromInts(tag.getIntArray("SecretOpen"), state.secretOpen);
        state.observeSealTaken = tag.getBoolean("ObserveSealTaken");
        state.judgmentDefeated = tag.getBoolean("JudgmentDefeated");
        copyInts(tag.getIntArray("ConsoleStates"), state.consoleStates);
        state.redemptionSolved = tag.getBoolean("RedemptionSolved");
        state.redemptionSealAvailable = tag.getBoolean("RedemptionSealAvailable");
        state.redemptionSealTaken = tag.getBoolean("RedemptionSealTaken");
        fromInts(tag.getIntArray("ChestOpened"), state.chestOpened);
        state.ancientTreasureClaimed = tag.getBoolean("AncientTreasureClaimed");
        state.ritualActive = tag.getBoolean("RitualActive");
        state.ritualTicks = tag.getInt("RitualTicks");
        state.bossFightActive = tag.getBoolean("BossFightActive");
        state.bossUuid = tag.getString("BossUuid");
        state.emptyTicks = tag.getLong("EmptyTicks");
        state.paladinSpawned = tag.getBoolean("PaladinSpawned");
        if (tag.hasUUID("PaladinUuid")) state.paladinUuid = tag.getUUID("PaladinUuid");
        return state;
    }

    private static int[] toInts(boolean[] src) {
        int[] out = new int[src.length];
        for (int i = 0; i < src.length; i++) out[i] = src[i] ? 1 : 0;
        return out;
    }

    private static void fromInts(int[] src, boolean[] dst) {
        for (int i = 0; i < Math.min(src.length, dst.length); i++) dst[i] = src[i] != 0;
    }

    private static void copyInts(int[] src, int[] dst) {
        for (int i = 0; i < Math.min(src.length, dst.length); i++) dst[i] = src[i];
    }
}
