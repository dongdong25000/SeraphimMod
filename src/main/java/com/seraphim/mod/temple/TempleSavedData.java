package com.seraphim.mod.temple;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 神殿世界级存档：每座神殿独立状态 + 生成失败记录；随主世界存档持久化
public class TempleSavedData extends SavedData {
    private static final String DATA_NAME = "seraphim_heavenly_temples";
    private final Map<String, TempleState> temples = new HashMap<>();
    private final Set<String> rejected = new HashSet<>();

    public static TempleSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            return new TempleSavedData();
        }
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(TempleSavedData::new, TempleSavedData::load), DATA_NAME);
    }

    public TempleState create(String id, BlockPos center) {
        TempleState state = new TempleState(id, center);
        temples.put(id, state);
        setDirty();
        return state;
    }

    @Nullable
    public TempleState get(String id) {
        return temples.get(id);
    }

    public void put(TempleState state) {
        temples.put(state.id, state);
        setDirty();
    }

    public void markDirtyNow() {
        setDirty();
    }

    public boolean isRejected(String candidateId) {
        return rejected.contains(candidateId);
    }

    public void reject(String candidateId) {
        if (rejected.add(candidateId)) {
            setDirty();
        }
    }

    public List<TempleState> all() {
        return new ArrayList<>(temples.values());
    }

    // 根据方块坐标查找所属神殿（用于右键交互；检查完整占地含隐藏房间）
    @Nullable
    public TempleState findAt(BlockPos pos, int horizontalRadius, int above, int below) {
        for (TempleState state : temples.values()) {
            BlockPos c = state.center;
            if (Math.abs(pos.getX() - c.getX()) <= horizontalRadius
                    && Math.abs(pos.getZ() - c.getZ()) <= horizontalRadius
                    && pos.getY() >= c.getY() - below && pos.getY() <= c.getY() + above) {
                return state;
            }
        }
        return null;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (TempleState state : temples.values()) {
            list.add(state.save());
        }
        tag.put("Temples", list);
        ListTag rejectedList = new ListTag();
        for (String id : rejected) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", id);
            rejectedList.add(entry);
        }
        tag.put("Rejected", rejectedList);
        return tag;
    }

    private static TempleSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        TempleSavedData data = new TempleSavedData();
        ListTag list = tag.getList("Temples", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            TempleState state = TempleState.load(list.getCompound(i));
            if (!state.id.isEmpty()) {
                data.temples.put(state.id, state);
            }
        }
        ListTag rejectedList = tag.getList("Rejected", Tag.TAG_COMPOUND);
        for (int i = 0; i < rejectedList.size(); i++) {
            data.rejected.add(rejectedList.getCompound(i).getString("Id"));
        }
        return data;
    }
}
