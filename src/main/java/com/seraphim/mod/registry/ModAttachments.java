package com.seraphim.mod.registry;

import com.mojang.serialization.Codec;
import com.seraphim.mod.SeraphimMod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SeraphimMod.MOD_ID);

    // 玩家「六翼·暗金天羽」冷却结束的游戏刻；随玩家存档保存，死亡后复制到重生实体
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> FEATHER_COOLDOWN_UNTIL =
            ATTACHMENT_TYPES.register("feather_cooldown_until",
                    () -> AttachmentType.builder(() -> 0L)
                            .serialize(Codec.LONG)
                            .copyOnDeath()
                            .build());

    // 鲜血匕首右键剑气冷却结束的游戏刻
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Long>> BLOOD_SLASH_COOLDOWN_UNTIL =
            ATTACHMENT_TYPES.register("blood_slash_cooldown_until",
                    () -> AttachmentType.builder(() -> 0L)
                            .serialize(Codec.LONG)
                            .copyOnDeath()
                            .build());

    // 玩家当前已投掷、尚未取回的核心匕首 UUID；空字符串表示没有
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<String>> ACTIVE_CORE_DAGGER =
            ATTACHMENT_TYPES.register("active_core_dagger",
                    () -> AttachmentType.builder(() -> "")
                            .serialize(Codec.STRING)
                            .copyOnDeath()
                            .build());

    private ModAttachments() {}
}
