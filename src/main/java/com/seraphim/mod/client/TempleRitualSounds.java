package com.seraphim.mod.client;

import com.mojang.logging.LogUtils;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.network.TempleRitualPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

// 客户端仪式专用音效：仅对神殿内玩家播放，使用 Attenuation.NONE 保证殿内任何位置都能听到，
// 跳过/结束时统一停止所有仍在播放的演出音效，不触碰常规战斗音效
public final class TempleRitualSounds {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<SoundInstance> ACTIVE = new ArrayList<>();

    private TempleRitualSounds() {}

    public static void handle(TempleRitualPayload payload) {
        int event = payload.event();
        if (event == 30 || event == 31) {
            stopAll();
            return;
        }
        if (event == 0) {
            return;
        }
        ResourceLocation id = soundForEvent(event, payload.ticks());
        if (id == null) {
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(id);
        if (sound == null) {
            return;
        }
        float pitch = pitchForEvent(event, payload.ticks());
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            return;
        }
        try {
            SimpleSoundInstance instance = new SimpleSoundInstance(sound.getLocation(), SoundSource.HOSTILE,
                    1.0F, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE,
                    payload.x(), payload.y(), payload.z(), false);
            ACTIVE.add(instance);
            mc.getSoundManager().play(instance);
        } catch (RuntimeException e) {
            LOGGER.debug("Temple ritual sound failed: {}", id, e);
        }
    }

    private static ResourceLocation soundForEvent(int event, int ticks) {
        if (event == 1) {
            return ResourceLocation.withDefaultNamespace("block.beacon.deactivate");
        }
        if (event >= 10 && event <= 15) {
            return ResourceLocation.withDefaultNamespace("block.respawn_anchor.charge");
        }
        if (event == 20) {
            return ResourceLocation.withDefaultNamespace("block.stone.break");
        }
        if (event == 21) {
            return ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "divine_charge");
        }
        if (event == 22) {
            return ResourceLocation.withDefaultNamespace("block.beacon.activate");
        }
        if (event == 23) {
            return ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "wing_spread");
        }
        if (event == 24) {
            return ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "divine_shockwave");
        }
        if (event == 25) {
            return ResourceLocation.withDefaultNamespace("block.stone.break");
        }
        return null;
    }

    private static float pitchForEvent(int event, int ticks) {
        if (event >= 10 && event <= 15) {
            return 1.0F + (event - 10) * 0.06F;
        }
        if (event == 25) {
            return 0.8F + (ticks % 20) * 0.02F;
        }
        return 1.0F;
    }

    public static void stopAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSoundManager() == null) {
            ACTIVE.clear();
            return;
        }
        for (SoundInstance instance : ACTIVE) {
            mc.getSoundManager().stop(instance);
        }
        ACTIVE.clear();
    }
}
