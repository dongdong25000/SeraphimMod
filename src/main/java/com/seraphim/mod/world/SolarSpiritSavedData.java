package com.seraphim.mod.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// 太阳精灵唯一性数据：玩家 UUID -> 当前精灵 UUID / 到期游戏刻。
// 使用 SavedData 而不是玩家附件，保证玩家离线、实体卸载或区块未加载时仍能阻止重复召唤。
public class SolarSpiritSavedData extends SavedData {
    private static final String DATA_NAME = "seraphim_solar_spirits";
    private static final String ENTRIES_TAG = "Spirits";
    private static final String PLAYER_TAG = "Player";
    private static final String SPIRIT_TAG = "Spirit";
    private static final String EXPIRES_TAG = "ExpiresAt";

    public record Entry(UUID spiritUuid, long expiresAt) {}

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static SolarSpiritSavedData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            // 服务器卸载阶段可能没有主世界；返回临时数据，避免移除实体时崩溃
            return new SolarSpiritSavedData();
        }
        return overworld.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SolarSpiritSavedData::new, SolarSpiritSavedData::load),
                DATA_NAME);
    }

    @Nullable
    public Entry get(UUID playerUuid) {
        return this.entries.get(playerUuid);
    }

    public void put(UUID playerUuid, UUID spiritUuid, long expiresAt) {
        this.entries.put(playerUuid, new Entry(spiritUuid, expiresAt));
        this.setDirty();
    }

    public void remove(UUID playerUuid) {
        if (this.entries.remove(playerUuid) != null) {
            this.setDirty();
        }
    }

    // 只移除仍然指向该实体的记录，避免旧精灵清理时误删玩家新召唤的精灵
    public void remove(UUID playerUuid, UUID spiritUuid) {
        Entry entry = this.entries.get(playerUuid);
        if (entry != null && entry.spiritUuid().equals(spiritUuid)) {
            this.entries.remove(playerUuid);
            this.setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Entry> mapEntry : this.entries.entrySet()) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putUUID(PLAYER_TAG, mapEntry.getKey());
            entryTag.putUUID(SPIRIT_TAG, mapEntry.getValue().spiritUuid());
            entryTag.putLong(EXPIRES_TAG, mapEntry.getValue().expiresAt());
            list.add(entryTag);
        }
        tag.put(ENTRIES_TAG, list);
        return tag;
    }

    private static SolarSpiritSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        SolarSpiritSavedData data = new SolarSpiritSavedData();
        ListTag list = tag.getList(ENTRIES_TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entryTag = list.getCompound(i);
            if (entryTag.hasUUID(PLAYER_TAG) && entryTag.hasUUID(SPIRIT_TAG)) {
                data.entries.put(entryTag.getUUID(PLAYER_TAG),
                        new Entry(entryTag.getUUID(SPIRIT_TAG), entryTag.getLong(EXPIRES_TAG)));
            }
        }
        return data;
    }
}
