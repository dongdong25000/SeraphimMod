package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 炽天使三阶段统一自定义 BOSS HUD：只读取客户端同步的真实实体血量，不新增网络同步、不改动实体逻辑
public final class SeraphimBossHud {
    public static final ResourceLocation LAYER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "seraphim_boss_hud");

    private static final String PHASE1_TITLE = "炽天使 · 第一阶段";
    private static final String PHASE2_TITLE = "炽天使 · 第二阶段：神圣形态";
    private static final String PHASE3_TITLE = "炽天使 · 第三阶段：三重圣相";
    // 天体圣骑士为单阶段 Boss，复用第一阶段 HUD 美术主题，用独立阶段编号区分标题与目标类型
    private static final int PALADIN_HUD_PHASE = 4;
    private static final String PALADIN_TITLE = "天体圣骑士";

    private static final double MAX_DISTANCE = 64.0D;
    private static final double SWITCH_CLOSER_MARGIN = 8.0D;
    private static final int SELECT_INTERVAL = 5;
    private static final int SWITCH_HOLD_TICKS = 30;

    private static final int TRANSITION_NONE = 0;
    private static final int TRANSITION_INTRO = SeraphimBossHudArt.TRANSITION_INTRO;
    private static final int TRANSITION_P1_P2 = SeraphimBossHudArt.TRANSITION_P1_P2;
    private static final int TRANSITION_P2_P3 = SeraphimBossHudArt.TRANSITION_P2_P3;

    private static final int OUTRO_NONE = 0;
    private static final int OUTRO_PHASE = 1;
    private static final int OUTRO_FINAL_DEATH = 2;

    private static final int INTRO_DURATION = 30;
    private static final int P1_OUTRO_DURATION = 30;
    private static final int P2_OUTRO_DURATION = 38;
    private static final int P3_DEATH_DURATION = SeraphimStats.PHASE3_DEATH_TOTAL_TICKS;
    private static final int PENDING_EXPIRE_TICKS = 220;

    @Nullable
    private static ClientLevel trackedLevel;
    @Nullable
    private static LivingEntity target;
    private static int phase;
    private static int refreshTimer;
    @Nullable
    private static LivingEntity challenger;
    private static int challengerTicks;

    // 当前目标的真实血量、主血条平滑显示值与受击状态
    private static float lastRealRatio;
    private static float lastPositiveRatio;
    private static float displayRatio;
    private static int cachedHealthInt = -1;
    private static int cachedMaxInt = -1;
    private static int cachedPctInt = -1;
    private static String healthText = "";
    private static String lastPositiveHealthText = "";
    private static float hitFlash;
    private static float hitPos = 1.0F;
    private static int hitAge = -1;

    // 入场 / 阶段切换 / 退场死亡动画
    private static int transitionType = TRANSITION_NONE;
    private static int transitionTicks;
    private static int transitionDuration;
    private static int outroType = OUTRO_NONE;
    private static int outroTicks;
    private static int outroDuration;
    private static boolean outroDone;

    // 旧阶段界面快照与等待下一阶段生成的过渡状态
    private static int pendingPhase;
    private static int pendingExpireTicks;
    private static int snapshotPhase;
    private static String snapshotTitle = "";
    private static String snapshotHealthText = "";
    private static float snapshotMainRatio;

    private SeraphimBossHud() {}

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null) {
            return;
        }
        LivingEntity current = target;
        if (current == null || phase <= 0) {
            return;
        }
        if (current.level() != mc.level || current.isRemoved()) {
            return;
        }
        if (outroType != OUTRO_NONE && outroDone) {
            return;
        }

        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        float timeSec = (mc.level.getGameTime() + partial) * 0.05F;
        Font font = mc.font;
        int centerX = graphics.guiWidth() / 2;
        int top = Math.max(6, Math.min(20, graphics.guiHeight() / 28));
        int fullWidth = Math.max(140, Math.min(600, Math.round(graphics.guiWidth() * 0.5F)));

        float maxHealth = current.getMaxHealth();
        float health = current.getHealth();
        float mainRatio = maxHealth > 0.0F ? Mth.clamp(health / maxHealth, 0.0F, 1.0F) : 0.0F;
        updateHealthText(health, maxHealth, mainRatio);
        // 受伤立即回落到真实值；恢复时沿用被 tick 平滑推进的唯一主血条比例
        float barRatio = Math.min(mainRatio, Mth.clamp(displayRatio, 0.0F, 1.0F));

        if (outroType != OUTRO_NONE) {
            float p = Mth.clamp((outroTicks + partial) / Math.max(1, outroDuration), 0.0F, 1.0F);
            if (outroType == OUTRO_FINAL_DEATH) {
                SeraphimBossHudArt.renderFinalDeath(graphics, font, centerX, top, fullWidth,
                        artPhaseFor(phase), titleFor(phase), healthText, barRatio,
                        p, hitFlash, hitPos, hitAge, timeSec);
            } else {
                float eased = p * p * (3.0F - 2.0F * p);
                float alpha = 1.0F - eased;
                float widthScale = 1.0F - 0.32F * p * p;
                SeraphimBossHudArt.renderTheme(graphics, font, centerX, top,
                        Math.round(fullWidth * widthScale), artPhaseFor(phase), titleFor(phase),
                        healthText, barRatio, alpha, alpha, alpha,
                        1.0F - 0.35F * p, hitFlash, hitPos, hitAge, timeSec);
            }
            return;
        }

        if (transitionType == TRANSITION_P1_P2 || transitionType == TRANSITION_P2_P3) {
            float t = Mth.clamp((transitionTicks + partial) / Math.max(1, transitionDuration),
                    0.0F, 1.0F);
            SeraphimBossHudArt.renderTransition(graphics, font, centerX, top, fullWidth,
                    artPhaseFor(snapshotPhase), snapshotTitle, snapshotHealthText, snapshotMainRatio,
                    artPhaseFor(phase), titleFor(phase), healthText, barRatio,
                    transitionType, t, hitFlash, hitPos, hitAge, timeSec);
            return;
        }

        if (transitionType == TRANSITION_INTRO) {
            float t = Mth.clamp((transitionTicks + partial) / Math.max(1, transitionDuration),
                    0.0F, 1.0F);
            float w = 0.25F + 0.75F * easeOut(t);
            float alpha = Mth.clamp(t * 1.6F, 0.0F, 1.0F);
            float textAlpha = smooth(Mth.clamp((t - 0.35F) / 0.45F, 0.0F, 1.0F));
            SeraphimBossHudArt.renderTheme(graphics, font, centerX, top,
                    Math.round(fullWidth * w), artPhaseFor(phase), titleFor(phase),
                    healthText, barRatio, alpha, 1.0F, textAlpha, 1.0F,
                    hitFlash, hitPos, hitAge, timeSec);
            return;
        }

        SeraphimBossHudArt.renderTheme(graphics, font, centerX, top, fullWidth,
                artPhaseFor(phase), titleFor(phase), healthText, barRatio,
                1.0F, 1.0F, 1.0F, 1.0F,
                hitFlash, hitPos, hitAge, timeSec);
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            resetAll();
            return;
        }
        if (mc.level != trackedLevel) {
            resetAll();
            trackedLevel = mc.level;
        }
        if (mc.player.isDeadOrDying()) {
            resetAll();
            return;
        }
        // F1 隐藏界面时停止所有装饰/过渡动画，只保留极轻量的目标检查
        if (mc.options.hideGui) {
            return;
        }
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;

        if (target != null) {
            boolean invalid = target.level() != level || target.isRemoved();
            if (invalid) {
                handleTargetRemoved(target);
            } else if (target.distanceToSqr(player) > MAX_DISTANCE * MAX_DISTANCE) {
                resetRuntime();
                clearPending();
                refreshTimer = 0;
            } else if (!isDisplayable(target, level)) {
                handleTargetRemoved(target);
            }
        }

        if (--refreshTimer <= 0) {
            refreshTimer = SELECT_INTERVAL;
            refreshSelection(mc);
        }

        if (target == null) {
            if (pendingPhase > 0 && ++pendingExpireTicks > PENDING_EXPIRE_TICKS) {
                clearPending();
            }
            return;
        }
        updateVisualState(mc);
    }

    private static void refreshSelection(Minecraft mc) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return;
        }
        AABB searchBox = player.getBoundingBox().inflate(MAX_DISTANCE);
        List<LivingEntity> loaded = level.getEntitiesOfClass(LivingEntity.class, searchBox,
                SeraphimBossHud::isBossType);
        LivingEntity nearest = null;
        double nearestSq = Double.MAX_VALUE;
        double maxSq = MAX_DISTANCE * MAX_DISTANCE;
        for (int i = 0; i < loaded.size(); i++) {
            LivingEntity candidate = loaded.get(i);
            if (!isDisplayable(candidate, level)) {
                continue;
            }
            double distSq = candidate.distanceToSqr(player);
            if (distSq <= maxSq && distSq < nearestSq) {
                nearestSq = distSq;
                nearest = candidate;
            }
        }
        if (nearest == null) {
            challenger = null;
            challengerTicks = 0;
            return;
        }
        if (target == null) {
            switchTarget(nearest, getBossPhase(nearest));
            return;
        }
        if (nearest == target) {
            challenger = null;
            challengerTicks = 0;
            return;
        }
        double currentDist = Math.sqrt(target.distanceToSqr(player));
        double nearestDist = Math.sqrt(nearestSq);
        boolean currentEnding = outroType != OUTRO_NONE || outroDone || isTransitioningOut(target);
        if (currentEnding) {
            // 当前 BOSS 正在退场/阶段结束，直接切换并触发对应阶段过渡动画
            switchTarget(nearest, getBossPhase(nearest));
            return;
        }
        // 当前目标仍有效时：另一目标必须至少近 8 格，并持续满足约 1.5 秒才切换
        if (nearestDist + SWITCH_CLOSER_MARGIN <= currentDist) {
            if (challenger == nearest) {
                challengerTicks += SELECT_INTERVAL;
            } else {
                challenger = nearest;
                challengerTicks = SELECT_INTERVAL;
            }
            if (challengerTicks >= SWITCH_HOLD_TICKS) {
                switchTarget(nearest, getBossPhase(nearest));
            }
        } else {
            challenger = null;
            challengerTicks = 0;
        }
    }

    private static void handleTargetRemoved(LivingEntity removed) {
        int oldPhase = phase;
        boolean transitioning = outroType != OUTRO_NONE || outroDone
                || lastRealRatio <= 0.0005F || isTransitioningOut(removed);
        if ((oldPhase == 1 || oldPhase == 2) && transitioning) {
            ensureSnapshot(oldPhase);
            pendingPhase = oldPhase;
            pendingExpireTicks = 0;
        }
        resetRuntime();
        refreshTimer = 0;
    }

    private static void switchTarget(LivingEntity newTarget, int newPhase) {
        if (newPhase <= 0) {
            return;
        }
        int oldPhase = target != null ? phase : 0;
        int nextTransition = TRANSITION_INTRO;
        int requiredSnapshotPhase = 0;
        if (oldPhase > 0 && newPhase == oldPhase + 1) {
            requiredSnapshotPhase = oldPhase;
            ensureSnapshot(oldPhase);
            nextTransition = oldPhase == 1 ? TRANSITION_P1_P2 : TRANSITION_P2_P3;
        } else if (pendingPhase > 0 && newPhase == pendingPhase + 1) {
            requiredSnapshotPhase = pendingPhase;
            ensureSnapshot(pendingPhase);
            nextTransition = pendingPhase == 1 ? TRANSITION_P1_P2 : TRANSITION_P2_P3;
        }

        resetRuntime();
        target = newTarget;
        phase = newPhase;
        transitionType = nextTransition;
        transitionTicks = 0;
        transitionDuration = nextTransition == TRANSITION_INTRO ? INTRO_DURATION
                : (nextTransition == TRANSITION_P1_P2 ? 74 : 96);
        pendingPhase = 0;
        pendingExpireTicks = 0;
        if (nextTransition == TRANSITION_INTRO || snapshotPhase != requiredSnapshotPhase) {
            if (nextTransition == TRANSITION_INTRO) {
                clearSnapshot();
            }
        }

        float ratio = ratioOf(newTarget);
        lastRealRatio = ratio;
        lastPositiveRatio = ratio;
        displayRatio = ratio;
        hitFlash = 0.0F;
        hitAge = -1;
        hitPos = ratio;
        updateHealthText(newTarget.getHealth(), newTarget.getMaxHealth(), ratio);
        lastPositiveHealthText = ratio > 0.0005F ? healthText : "";
    }

    private static void updateVisualState(Minecraft mc) {
        LivingEntity current = target;
        if (current == null || phase <= 0) {
            return;
        }
        float maxHealth = current.getMaxHealth();
        float health = current.getHealth();
        float ratio = maxHealth > 0.0F ? Mth.clamp(health / maxHealth, 0.0F, 1.0F) : 0.0F;
        updateHealthText(health, maxHealth, ratio);
        if (ratio > 0.0005F) {
            lastPositiveRatio = ratio;
            lastPositiveHealthText = healthText;
        }

        // 受伤瞬间触发闪白/冲击波/裂纹；主血条受伤立即回落，恢复时平滑增长
        if (ratio < lastRealRatio - 0.0005F) {
            triggerHit(lastRealRatio);
        }
        if (ratio < displayRatio) {
            displayRatio = ratio;
        } else if (ratio > displayRatio) {
            float diff = ratio - displayRatio;
            displayRatio = Math.min(ratio, displayRatio + Math.max(0.004F, diff * 0.12F));
        }
        displayRatio = Mth.clamp(displayRatio, 0.0F, 1.0F);
        lastRealRatio = ratio;

        if (hitFlash > 0.001F) {
            hitFlash = Math.max(0.0F, hitFlash * 0.78F - 0.005F);
        }
        if (hitAge >= 0) {
            hitAge++;
            if (hitAge > SeraphimBossHudArt.HIT_WAVE_TICKS) {
                hitAge = -1;
            }
        }

        if (transitionType != TRANSITION_NONE) {
            transitionTicks++;
            if (transitionTicks >= transitionDuration) {
                transitionType = TRANSITION_NONE;
                transitionTicks = 0;
                transitionDuration = 0;
                clearSnapshot();
            }
        }

        if (outroType == OUTRO_NONE) {
            if (isEnding(current, ratio)) {
                startOutro(phase);
            }
            return;
        }
        // 阶段回滚保护（第一阶段/第二阶段未真正离开）时取消退场与待过渡状态
        if (isRecovered(current, ratio)) {
            outroType = OUTRO_NONE;
            outroTicks = 0;
            outroDuration = 0;
            outroDone = false;
            clearPending();
            clearSnapshot();
            return;
        }
        if (outroDone) {
            return;
        }
        outroTicks++;
        if (outroTicks >= outroDuration) {
            outroDone = true;
            if (outroType == OUTRO_PHASE) {
                ensureSnapshot(phase);
                pendingPhase = phase;
                pendingExpireTicks = 0;
            }
        }
    }

    private static boolean isEnding(Entity entity, float ratio) {
        if (phase == 1 && entity instanceof SeraphimEntity seraphim) {
            return seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION
                    || ratio <= 0.0005F;
        }
        if (phase == 2 && entity instanceof SeraphimEntity seraphim) {
            return seraphim.isPhase3BreakdownActive() || ratio <= 0.0005F;
        }
        if (phase == 3 && entity instanceof SeraphimPhase3Entity phase3) {
            return phase3.isPhase3DeathActive() || ratio <= 0.0005F;
        }
        if (phase == PALADIN_HUD_PHASE) {
            return ratio <= 0.0005F;
        }
        return false;
    }

    private static boolean isRecovered(Entity entity, float ratio) {
        if (ratio <= 0.0F) {
            return false;
        }
        if (phase == 1 && entity instanceof SeraphimEntity seraphim) {
            return seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_ACTIVE;
        }
        if (phase == 2 && entity instanceof SeraphimEntity seraphim) {
            return !seraphim.isPhase3BreakdownActive()
                    && seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE2_ACTIVE;
        }
        if (phase == 3 && entity instanceof SeraphimPhase3Entity phase3) {
            return !phase3.isPhase3DeathActive();
        }
        if (phase == PALADIN_HUD_PHASE) {
            return true;
        }
        return false;
    }

    private static void startOutro(int endingPhase) {
        outroType = endingPhase == 3 ? OUTRO_FINAL_DEATH : OUTRO_PHASE;
        outroDuration = endingPhase == 3 ? P3_DEATH_DURATION
                : (endingPhase == 1 || endingPhase == PALADIN_HUD_PHASE ? P1_OUTRO_DURATION : P2_OUTRO_DURATION);
        outroTicks = 0;
        outroDone = false;
        if (endingPhase != 3) {
            ensureSnapshot(endingPhase);
        }
    }

    private static void triggerHit(float oldRatio) {
        hitFlash = 1.0F;
        hitPos = Mth.clamp(oldRatio, 0.0F, 1.0F);
        hitAge = 0;
    }

    private static void updateHealthText(float health, float maxHealth, float ratio) {
        int currentInt = Math.max(0, Math.round(health));
        int maxInt = Math.max(0, Math.round(maxHealth));
        int pct = Math.round(Mth.clamp(ratio, 0.0F, 1.0F) * 100.0F);
        if (currentInt != cachedHealthInt || maxInt != cachedMaxInt || pct != cachedPctInt) {
            cachedHealthInt = currentInt;
            cachedMaxInt = maxInt;
            cachedPctInt = pct;
            healthText = currentInt + " / " + maxInt + " · " + pct + "%";
        }
    }

    private static float ratioOf(LivingEntity entity) {
        float max = entity.getMaxHealth();
        return max > 0.0F ? Mth.clamp(entity.getHealth() / max, 0.0F, 1.0F) : 0.0F;
    }

    private static boolean isBossType(LivingEntity entity) {
        return entity instanceof SeraphimEntity || entity instanceof SeraphimPhase3Entity
                || entity instanceof CelestialPaladinEntity;
    }

    private static int getBossPhase(Entity entity) {
        if (entity instanceof SeraphimPhase3Entity) {
            return 3;
        }
        if (entity instanceof SeraphimEntity seraphim) {
            if (seraphim.isPhase2()) {
                return 2;
            }
            if (seraphim.isPhase1()) {
                return 1;
            }
        }
        if (entity instanceof CelestialPaladinEntity) {
            return PALADIN_HUD_PHASE;
        }
        return 0;
    }

    private static int artPhaseFor(int hudPhase) {
        return hudPhase == PALADIN_HUD_PHASE ? 1 : hudPhase;
    }

    private static boolean isDisplayable(Entity entity, ClientLevel level) {
        if (entity.isRemoved() || entity.level() != level) {
            return false;
        }
        if (entity instanceof SeraphimPhase3Entity phase3) {
            return phase3.isAlive() || phase3.isPhase3Awakening()
                    || phase3.isPhase3DeathActive() || phase3.getHealth() > 0.0F
                    || phase3.isDeadOrDying();
        }
        if (entity instanceof SeraphimEntity seraphim) {
            return seraphim.isAlive() || seraphim.getHealth() > 0.0F
                    || seraphim.isDeadOrDying()
                    || seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION
                    || seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE2_INTRO
                    || seraphim.isPhase3BreakdownActive();
        }
        if (entity instanceof CelestialPaladinEntity paladin) {
            return paladin.isAlive() || paladin.getHealth() > 0.0F || paladin.isDeadOrDying();
        }
        return false;
    }

    private static boolean isTransitioningOut(Entity entity) {
        if (entity instanceof SeraphimEntity seraphim) {
            return seraphim.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION
                    || seraphim.isPhase3BreakdownActive()
                    || seraphim.getHealth() <= 0.0F;
        }
        if (entity instanceof SeraphimPhase3Entity phase3) {
            return phase3.isPhase3DeathActive() || phase3.getHealth() <= 0.0F;
        }
        if (entity instanceof CelestialPaladinEntity paladin) {
            return paladin.getHealth() <= 0.0F;
        }
        return false;
    }

    private static String titleFor(int hudPhase) {
        if (hudPhase == 2) {
            return PHASE2_TITLE;
        }
        if (hudPhase == 3) {
            return PHASE3_TITLE;
        }
        if (hudPhase == PALADIN_HUD_PHASE) {
            return PALADIN_TITLE;
        }
        return PHASE1_TITLE;
    }

    private static void ensureSnapshot(int snapshotPhaseToUse) {
        if (snapshotPhase == snapshotPhaseToUse && snapshotHealthText != null
                && !snapshotHealthText.isEmpty()) {
            return;
        }
        snapshotPhase = snapshotPhaseToUse;
        snapshotTitle = titleFor(snapshotPhaseToUse);
        snapshotHealthText = !lastPositiveHealthText.isEmpty() ? lastPositiveHealthText
                : (!healthText.isEmpty() ? healthText : "0 / 0 · 0%");
        snapshotMainRatio = lastPositiveRatio > 0.0F ? lastPositiveRatio
                : Math.max(0.0F, lastRealRatio);
    }

    private static void clearSnapshot() {
        snapshotPhase = 0;
        snapshotTitle = "";
        snapshotHealthText = "";
        snapshotMainRatio = 0.0F;
    }

    private static void clearPending() {
        pendingPhase = 0;
        pendingExpireTicks = 0;
    }

    private static void resetRuntime() {
        target = null;
        phase = 0;
        challenger = null;
        challengerTicks = 0;
        lastRealRatio = 0.0F;
        lastPositiveRatio = 0.0F;
        displayRatio = 0.0F;
        cachedHealthInt = -1;
        cachedMaxInt = -1;
        cachedPctInt = -1;
        healthText = "";
        lastPositiveHealthText = "";
        hitFlash = 0.0F;
        hitPos = 1.0F;
        hitAge = -1;
        transitionType = TRANSITION_NONE;
        transitionTicks = 0;
        transitionDuration = 0;
        outroType = OUTRO_NONE;
        outroTicks = 0;
        outroDuration = 0;
        outroDone = false;
    }

    private static void resetAll() {
        resetRuntime();
        trackedLevel = null;
        refreshTimer = 0;
        clearPending();
        clearSnapshot();
    }

    private static float easeOut(float value) {
        float t = Mth.clamp(value, 0.0F, 1.0F);
        float inv = 1.0F - t;
        return 1.0F - inv * inv;
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // 隐藏炽天使一/二阶段自带的原版 BossBar，避免与自定义 HUD 重复显示（仅客户端 HUD 过滤）
    public static boolean shouldSuppressVanillaBossBar(@Nullable Component name) {
        if (name == null) {
            return false;
        }
        if (name.getContents() instanceof TranslatableContents translatable) {
            String key = translatable.getKey();
            if ("entity.seraphim.seraphim_phase1".equals(key)
                    || "entity.seraphim.seraphim_phase2".equals(key)) {
                return true;
            }
        }
        LivingEntity current = target;
        if (current != null && name.getString().equals(current.getDisplayName().getString())) {
            return true;
        }
        return false;
    }
}
