package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredRegister;

// 全部音效注册：固定可听距离（格），服务端通过 ServerLevel.playSound 播放并自动同步给范围内客户端
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, SeraphimMod.MOD_ID);

    // 基础音效
    public static final Holder<SoundEvent> SERAPHIM_WALK = register("seraphim_walk", 24.0F);
    public static final Holder<SoundEvent> SERAPHIM_HURT = register("seraphim_hurt", 32.0F);
    public static final Holder<SoundEvent> SERAPHIM_DEATH = register("seraphim_death", 48.0F);
    public static final Holder<SoundEvent> ARMOR_SHATTER = register("armor_shatter", 48.0F);

    // 太阳权杖·光之裁决
    public static final Holder<SoundEvent> SOLAR_CHARGE = register("solar_charge", 32.0F);
    public static final Holder<SoundEvent> SOLAR_RELEASE = register("solar_release", 40.0F);
    public static final Holder<SoundEvent> SOLAR_IMPACT = register("solar_impact", 32.0F);

    // 鲜血匕首·血色斩击
    public static final Holder<SoundEvent> BLOOD_CHARGE = register("blood_charge", 32.0F);
    public static final Holder<SoundEvent> BLOOD_RELEASE = register("blood_release", 36.0F);
    public static final Holder<SoundEvent> BLOOD_IMPACT = register("blood_impact", 32.0F);

    // 六翼·神圣冲击波
    public static final Holder<SoundEvent> WING_SPREAD = register("wing_spread", 40.0F);
    public static final Holder<SoundEvent> DIVINE_CHARGE = register("divine_charge", 32.0F);
    public static final Holder<SoundEvent> DIVINE_SHOCKWAVE = register("divine_shockwave", 48.0F);
    public static final Holder<SoundEvent> DIVINE_IMPACT = register("divine_impact", 36.0F);
    public static final Holder<SoundEvent> LION_ROAR = register("lion_roar", 40.0F);

    // 三重圣相·三首协同审判
    public static final Holder<SoundEvent> THREE_HEAD_CHARGE = register("three_head_charge", 40.0F);
    public static final Holder<SoundEvent> GOLDEN_BEAM = register("golden_beam", 48.0F);
    public static final Holder<SoundEvent> HOLY_BEAM = register("holy_beam", 48.0F);
    public static final Holder<SoundEvent> CRIMSON_BEAM = register("crimson_beam", 48.0F);
    public static final Holder<SoundEvent> GOLDEN_IMPACT = register("golden_impact", 32.0F);
    public static final Holder<SoundEvent> HOLY_IMPACT = register("holy_impact", 32.0F);
    public static final Holder<SoundEvent> CRIMSON_IMPACT = register("crimson_impact", 32.0F);

    // 天体圣骑士专属音效
    public static final Holder<SoundEvent> CELESTIAL_PALADIN_HURT = register("celestial_paladin_hurt", 40.0F);
    public static final Holder<SoundEvent> CELESTIAL_PALADIN_ATTACK = register("celestial_paladin_attack", 40.0F);
    public static final Holder<SoundEvent> CELESTIAL_PALADIN_DEATH = register("celestial_paladin_death", 56.0F);
    public static final Holder<SoundEvent> CELESTIAL_PALADIN_ROAR = register("celestial_paladin_roar", 64.0F);

    // 炽天使 BOSS 背景音乐（客户端音乐实例循环播放，受 MUSIC 音量设置控制）
    public static final Holder<SoundEvent> BOSS_MUSIC_DIVINE_DESCENT = register("boss_music_divine_descent", 128.0F);
    public static final Holder<SoundEvent> BOSS_MUSIC_BATTLE = register("boss_music_battle", 128.0F);
    public static final Holder<SoundEvent> BOSS_MUSIC_FINAL = register("boss_music_final", 128.0F);
    public static final Holder<SoundEvent> BOSS_MUSIC_PALADIN = register("boss_music_paladin", 128.0F);

    private ModSounds() {}

    private static Holder<SoundEvent> register(String name, float rangeBlocks) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createFixedRangeEvent(
                ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, name), rangeBlocks));
    }

    public static void playAt(ServerLevel level, Entity entity, Holder<SoundEvent> sound, float volume, float pitch) {
        playAt(level, entity.position(), sound, volume, pitch);
    }

    public static void playAt(ServerLevel level, Vec3 pos, Holder<SoundEvent> sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound.value(), SoundSource.HOSTILE, volume, pitch);
    }
}
