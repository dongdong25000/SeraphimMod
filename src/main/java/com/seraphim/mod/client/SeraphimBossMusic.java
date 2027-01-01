package com.seraphim.mod.client;

import com.seraphim.mod.entity.CelestialPaladinEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 炽天使 BOSS 背景音乐：纯客户端单实例管理，仅由本地玩家与附近 BOSS 状态驱动，不涉及服务端逻辑与网络同步
public final class SeraphimBossMusic {
    private static final double RANGE = 64.0D;
    private static final double NEAR_COMBAT_RANGE = 24.0D;
    private static final int SEARCH_INTERVAL = 5;
    private static final int FADE_IN_TICKS = 12;
    private static final int FADE_OUT_TICKS = 30;
    private static final int INACTIVE_GRACE_TICKS = 40;

    // 音乐曲目注册与优先级：后续新增形态只需追加曲目并在 trackFor 中返回对应分支
    public enum Track {
        DIVINE_DESCENT(ModSounds.BOSS_MUSIC_DIVINE_DESCENT, 0),
        BATTLE(ModSounds.BOSS_MUSIC_BATTLE, 1),
        FINAL(ModSounds.BOSS_MUSIC_FINAL, 2),
        CELESTIAL_PALADIN(ModSounds.BOSS_MUSIC_PALADIN, 1);

        final Holder<SoundEvent> sound;
        final int priority;

        Track(Holder<SoundEvent> sound, int priority) {
            this.sound = sound;
            this.priority = priority;
        }
    }

    @Nullable
    private static ClientLevel trackedLevel;
    @Nullable
    private static Track desiredTrack;
    @Nullable
    private static Track activeTrack;
    @Nullable
    private static Track pendingTrack;
    @Nullable
    private static BossMusicSound activeSound;
    private static int searchTimer;

    private SeraphimBossMusic() {}

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            hardStop(mc);
            trackedLevel = null;
            desiredTrack = null;
            pendingTrack = null;
            return;
        }
        if (mc.level != trackedLevel) {
            hardStop(mc);
            trackedLevel = mc.level;
            desiredTrack = null;
            pendingTrack = null;
            searchTimer = 0;
        }
        if (mc.player.isDeadOrDying()) {
            desiredTrack = null;
        } else if (--searchTimer <= 0) {
            searchTimer = SEARCH_INTERVAL;
            desiredTrack = selectTrack(mc, mc.player);
        }

        SoundManager soundManager = mc.getSoundManager();
        // 资源重载等导致外部停止时清理旧实例，下一 tick 按需重新播放
        if (activeSound != null && activeSound.age > INACTIVE_GRACE_TICKS
                && !activeSound.isStopped() && !soundManager.isActive(activeSound)) {
            activeSound = null;
            activeTrack = null;
        }

        if (activeSound != null) {
            if (activeTrack == desiredTrack) {
                activeSound.cancelFadeOut();
                pendingTrack = null;
            } else {
                pendingTrack = desiredTrack;
                activeSound.beginFadeOut(FADE_OUT_TICKS);
            }
            if (activeSound.isStopped()) {
                soundManager.stop(activeSound);
                activeSound = null;
                activeTrack = null;
                Track next = pendingTrack != null && pendingTrack == desiredTrack ? pendingTrack : null;
                pendingTrack = null;
                if (next != null) {
                    startTrack(soundManager, next);
                }
            }
        } else if (desiredTrack != null) {
            startTrack(soundManager, desiredTrack);
        }
    }

    private static void startTrack(SoundManager soundManager, Track track) {
        if (soundManager.getSoundEvent(track.sound.value().getLocation()) == null) {
            return;
        }
        BossMusicSound sound = new BossMusicSound(track);
        activeSound = sound;
        activeTrack = track;
        soundManager.play(sound);
    }

    private static void hardStop(Minecraft mc) {
        if (activeSound != null) {
            mc.getSoundManager().stop(activeSound);
        }
        activeSound = null;
        activeTrack = null;
        pendingTrack = null;
    }

    @Nullable
    private static Track selectTrack(Minecraft mc, LocalPlayer player) {
        ClientLevel level = mc.level;
        if (level == null) {
            return null;
        }
        List<LivingEntity> bosses = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(RANGE),
                entity -> entity instanceof SeraphimEntity || entity instanceof SeraphimPhase3Entity
                        || entity instanceof CelestialPaladinEntity);
        Track best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (LivingEntity boss : bosses) {
            double distSqr = boss.distanceToSqr(player);
            if (distSqr > RANGE * RANGE) {
                continue;
            }
            Track track = trackFor(boss, distSqr);
            if (track == null) {
                continue;
            }
            if (best == null || track.priority > best.priority
                    || (track.priority == best.priority && distSqr < bestDistSqr)) {
                best = track;
                bestDistSqr = distSqr;
            }
        }
        return best;
    }

    @Nullable
    private static Track trackFor(LivingEntity boss, double distSqr) {
        if (boss.isRemoved() || boss.getHealth() <= 0.0F || boss.isDeadOrDying()) {
            return null;
        }
        if (boss instanceof SeraphimPhase3Entity phase3) {
            if (phase3.isPhase3DeathActive()) {
                return null;
            }
            // 第三阶段即最终形态；后续若新增特殊形态可在此返回专属曲目
            return Track.FINAL;
        }
        if (boss instanceof SeraphimEntity seraphim) {
            if (seraphim.isPhase3BreakdownActive()) {
                return Track.FINAL;
            }
            if (seraphim.isPhase2()) {
                return seraphim.isEnraged() ? Track.FINAL : Track.BATTLE;
            }
            if (seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION) {
                return null;
            }
            boolean combatStarted = seraphim.getHealth() < seraphim.getMaxHealth() - 0.5F
                    || distSqr <= NEAR_COMBAT_RANGE * NEAR_COMBAT_RANGE;
            return combatStarted ? Track.BATTLE : Track.DIVINE_DESCENT;
        }
        if (boss instanceof CelestialPaladinEntity) {
            return Track.CELESTIAL_PALADIN;
        }
        return null;
    }

    // 单实例循环音乐：音量上限 1.0，实际响度由 Minecraft 的 MUSIC 音量滑块统一缩放
    private static final class BossMusicSound extends AbstractSoundInstance implements TickableSoundInstance {
        private int age;
        private boolean fadingOut;
        private boolean stopped;
        private int fadeTicks = FADE_IN_TICKS;

        BossMusicSound(Track track) {
            super(track.sound.value(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0F;
            this.pitch = 1.0F;
        }

        void beginFadeOut(int ticks) {
            if (!this.stopped && (!this.fadingOut || ticks < this.fadeTicks)) {
                this.fadingOut = true;
                this.fadeTicks = Math.max(1, ticks);
            }
        }

        void cancelFadeOut() {
            if (this.fadingOut && !this.stopped) {
                this.fadingOut = false;
                this.fadeTicks = FADE_IN_TICKS;
            }
        }

        @Override
        public void tick() {
            this.age++;
            if (this.fadingOut) {
                this.volume = Math.max(0.0F, this.volume - 1.0F / this.fadeTicks);
                if (this.volume <= 0.001F) {
                    this.volume = 0.0F;
                    this.stopped = true;
                }
            } else if (this.volume < 1.0F) {
                this.volume = Mth.clamp(this.volume + 1.0F / FADE_IN_TICKS, 0.0F, 1.0F);
            }
        }

        @Override
        public boolean isStopped() {
            return this.stopped;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
