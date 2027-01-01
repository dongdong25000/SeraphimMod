package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimPhase3RoarSkillController.RoarState;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

// 第三阶段「狮首·神威战吼」狮首虚影与特效：纯代码几何，不新增模型/贴图/材质文件
// 所有坐标均为模型局部分块单位（1 格 = 16 像素），狮首正面朝局部 -Z，由渲染器与实体同步位置/朝向/俯仰
final class RoarLionGeometry {
    private static final float TAU = (float) (Math.PI * 2.0D);
    // 暗金/黑金主色板（RGB，透明度按阶段动态计算）
    private static final int BLACK_GOLD = 0x1C1308;
    private static final int SHADOW_GOLD = 0x3A2610;
    private static final int DEEP_GOLD = 0x6B4312;
    private static final int DARK_GOLD = 0x9E6316;
    private static final int GOLD = 0xCF9028;
    private static final int BRIGHT_GOLD = 0xFFC65A;
    private static final int PALE_GOLD = 0xFFF0C4;
    private static final int IVORY = 0xFFF7E2;

    private static final Map<Integer, GhostState> GHOST_STATES = new HashMap<>();

    private RoarLionGeometry() {}

    private static final class GhostState {
        final Deque<GhostSample> samples = new ArrayDeque<>();
        long lastSeenNanos = System.nanoTime();
    }

    private record GhostSample(float time, double x, double y, double z, float yaw) {}

    static void render(SeraphimPhase3Entity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource) {
        render(entity.getId(), entity.getRoarState(), entityYaw, entity.getXRot(),
                entity.getRoarSkillStateTicks(), entity.tickCount + partialTick,
                entity.getPosition(partialTick), partialTick, poseStack, bufferSource);
    }

    // 通用入口：BOSS 与玩家狮面首头颅共用同一套狮首虚影/拖影/能量环几何，仅提供同步后的位置、朝向、状态刻数与狮首中心偏移
    static void render(int entityId, RoarState state, float entityYaw, float pitch, int stateTicks, float time,
                       Vec3 position, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource) {
        render(entityId, state, entityYaw, pitch, stateTicks, time, position, partialTick,
                (float) SeraphimStats.ROAR_LION_CENTER_Y, (float) SeraphimStats.ROAR_LION_CENTER_Z,
                poseStack, bufferSource);
    }

    static void render(int entityId, RoarState state, float entityYaw, float pitch, int stateTicks, float time,
                       Vec3 position, float partialTick, float lionCenterY, float lionCenterZ,
                       PoseStack poseStack, MultiBufferSource bufferSource) {
        if (state == RoarState.IDLE) {
            GHOST_STATES.remove(entityId);
            return;
        }
        float ticks = stateTicks + partialTick;
        LionParams params = buildParams(state, ticks, time);
        updateGhosts(entityId, state, entityYaw, position, time);

        PoseStack.Pose pose = poseStack.last();
        renderPass(bufferSource.getBuffer(RenderType.dragonRaysDepth()), pose, entityId, state, entityYaw, pitch,
                partialTick, ticks, time, position, params, lionCenterY, lionCenterZ, poseStack, false);
        pose = poseStack.last();
        renderPass(bufferSource.getBuffer(RenderType.dragonRays()), pose, entityId, state, entityYaw, pitch,
                partialTick, ticks, time, position, params, lionCenterY, lionCenterZ, poseStack, true);
    }

    private static final class LionParams {
        float alpha;
        float scale;
        float jawOpen;
        float leanDegrees;
        float maneSweep;
        float maneSpread;
        float eyeBoost;
        float fadeProgress; // END 阶段 0→1，用于由外向内消散
        float time;
        boolean charge;
        boolean pause;
        boolean finalCharge;
    }

    private static LionParams buildParams(RoarState state, float ticks, float time) {
        LionParams p = new LionParams();
        p.time = time;
        p.alpha = 1.0F;
        p.scale = 1.0F;
        p.jawOpen = 0.85F;
        p.leanDegrees = 0.0F;
        p.maneSweep = 0.0F;
        p.maneSpread = 1.0F;
        p.eyeBoost = 1.0F;
        p.fadeProgress = 0.0F;
        switch (state) {
            case ROAR -> {
                float appear = smoothstep(0.0F, SeraphimStats.ROAR_APPEAR_TICKS, ticks);
                float roarBuild = smoothstep(4.0F, SeraphimStats.ROAR_ROAR_TICKS, ticks);
                p.alpha = appear;
                p.scale = 0.62F + 0.38F * appear;
                p.jawOpen = 0.22F + 0.78F * roarBuild;
                p.leanDegrees = -6.0F * roarBuild;
                p.maneSpread = 0.42F + 0.58F * appear;
                p.maneSweep = 0.12F + 0.28F * roarBuild;
                p.eyeBoost = 0.95F + 0.25F * roarBuild;
            }
            case CHARGE_1, CHARGE_2, CHARGE_3 -> {
                p.charge = true;
                p.jawOpen = 0.96F;
                p.leanDegrees = 11.0F;
                p.maneSweep = 1.0F;
                p.maneSpread = 1.06F;
                p.eyeBoost = state == RoarState.CHARGE_3 ? 1.45F : 1.05F;
                p.finalCharge = state == RoarState.CHARGE_3;
            }
            case PAUSE_1, PAUSE_2, PAUSE_3 -> {
                p.pause = true;
                p.jawOpen = 0.42F + 0.08F * Mth.sin(time * 0.55F);
                p.leanDegrees = 3.5F;
                p.maneSweep = 0.42F + 0.06F * Mth.sin(time * 0.4F);
                p.maneSpread = 0.96F + 0.04F * Mth.sin(time * 0.5F);
                p.eyeBoost = 1.15F + 0.12F * Mth.sin(time * 0.7F);
            }
            case END -> {
                p.fadeProgress = Mth.clamp(ticks / SeraphimStats.ROAR_END_TICKS, 0.0F, 1.0F);
                p.alpha = 1.0F - smoothstep(0.15F, 1.0F, p.fadeProgress);
                p.scale = 1.0F - 0.18F * p.fadeProgress;
                p.jawOpen = 0.45F * (1.0F - p.fadeProgress);
                p.leanDegrees = 4.0F * (1.0F - p.fadeProgress);
                p.maneSweep = 0.35F;
                p.eyeBoost = 1.2F * (1.0F - p.fadeProgress);
            }
            case ACTIVE -> {
                // 玩家版持续激活：狮首保持凝实并随玩家移动，轻微张口与鬃毛摆动
                p.jawOpen = 0.42F + 0.08F * Mth.sin(time * 0.55F);
                p.leanDegrees = 3.5F;
                p.maneSweep = 0.42F + 0.06F * Mth.sin(time * 0.4F);
                p.maneSpread = 0.96F + 0.04F * Mth.sin(time * 0.5F);
                p.eyeBoost = 1.15F + 0.12F * Mth.sin(time * 0.7F);
            }
            default -> {
                p.alpha = 0.0F;
            }
        }
        return p;
    }

    private static void updateGhosts(int entityId, RoarState state, float entityYaw,
                                     Vec3 position, float time) {
        long now = System.nanoTime();
        if (GHOST_STATES.size() > 40) {
            GHOST_STATES.entrySet().removeIf(e -> now - e.getValue().lastSeenNanos > 5_000_000_000L);
        }
        if (!state.isCharge()) {
            GhostState existing = GHOST_STATES.get(entityId);
            if (existing != null) {
                pruneSamples(existing, time - 0.55F);
            }
            return;
        }
        GhostState ghost = GHOST_STATES.computeIfAbsent(entityId, id -> new GhostState());
        ghost.lastSeenNanos = now;
        GhostSample last = ghost.samples.peekLast();
        if (last == null || time - last.time >= 0.025F) {
            ghost.samples.addLast(new GhostSample(time, position.x, position.y, position.z, entityYaw));
        }
        while (ghost.samples.size() > 28) {
            ghost.samples.removeFirst();
        }
        pruneSamples(ghost, time - 0.42F);
    }

    private static void pruneSamples(GhostState ghost, float minTime) {
        while (!ghost.samples.isEmpty() && ghost.samples.peekFirst().time < minTime) {
            ghost.samples.removeFirst();
        }
    }

    private static void renderPass(VertexConsumer consumer, PoseStack.Pose pose, int entityId,
                                   RoarState state, float entityYaw, float pitch, float partialTick, float ticks,
                                   float time, Vec3 position, LionParams params, float lionCenterY,
                                   float lionCenterZ, PoseStack poseStack, boolean colorPass) {
        // 1) 冲锋残影（世界位移空间，位于实体原点相对偏移）
        renderGhosts(consumer, pose, entityId, time, position, params, lionCenterY, lionCenterZ,
                poseStack, colorPass);
        // 2) 战吼起手：脚下暗金扩散能量环 + 周身竖向能量环
        if (state == RoarState.ROAR) {
            renderRoarRingTicks(consumer, pose, ticks, params, lionCenterY, colorPass);
        }
        // 3) 狮首本体：Y(180-yaw) → X(-pitch) → 平移到身体中心正前方
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
        poseStack.translate(0.0F, lionCenterY, lionCenterZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(-params.leanDegrees));
        poseStack.scale(params.scale, params.scale, params.scale);
        PoseStack.Pose lionPose = poseStack.last();
        drawLion(consumer, lionPose, params, colorPass);
        poseStack.popPose();
    }

    // ===== 世界空间拖影 =====
    private static void renderGhosts(VertexConsumer consumer, PoseStack.Pose pose, int entityId,
                                     float time, Vec3 current, LionParams params, float lionCenterY,
                                     float lionCenterZ, PoseStack poseStack, boolean colorPass) {
        GhostState ghost = GHOST_STATES.get(entityId);
        if (ghost == null || ghost.samples.isEmpty()) {
            return;
        }
        // 残影几何以 BOSS 狮首中心为基准建模，玩家版中心更贴近玩家时整体平移相同偏移
        float offY = lionCenterY - (float) SeraphimStats.ROAR_LION_CENTER_Y;
        float offZ = lionCenterZ - (float) SeraphimStats.ROAR_LION_CENTER_Z;
        float alphaMul = colorPass ? 1.0F : 0.55F;
        for (GhostSample sample : ghost.samples) {
            float age = Math.max(0.0F, time - sample.time);
            float life = 0.42F;
            if (age >= life) {
                continue;
            }
            float faded = 1.0F - age / life;
            float alpha = faded * faded * 0.30F * params.alpha * alphaMul;
            if (alpha <= 0.01F) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate((float) (sample.x - current.x), (float) (sample.y - current.y),
                    (float) (sample.z - current.z));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - sample.yaw));
            PoseStack.Pose ghostPose = poseStack.last();
            float width = 1.0F + 0.25F * (1.0F - faded);
            int core = argb(alpha, colorPass ? 255 : 120, colorPass ? 196 : 82, colorPass ? 82 : 20);
            int dark = argb(alpha * 0.75F, colorPass ? 104 : 52, colorPass ? 62 : 30, colorPass ? 14 : 6);
            // 冲过的暗金能量体：躯干核 + 双翼拖影 + 狮首残像
            diamond(consumer, ghostPose, 0.0F, 2.95F + offY, offZ, 0.55F * width, 1.55F * width, 0.55F * width, dark, 0.8F);
            diamond(consumer, ghostPose, 1.75F, 3.35F + offY, 0.15F + offZ, 1.15F * width, 0.32F * width, 0.30F * width, core, 0.9F);
            diamond(consumer, ghostPose, -1.75F, 3.35F + offY, 0.15F + offZ, 1.15F * width, 0.32F * width, 0.30F * width, core, 0.9F);
            diamond(consumer, ghostPose, 0.0F, 3.0F + offY, -2.4F + offZ, 0.95F * width, 0.78F * width, 0.75F * width, core, 1.0F);
            poseStack.popPose();
        }
    }

    // ===== 战吼起手暗金能量环（地面扩散 + 周身竖直环） =====
    private static void renderRoarRingTicks(VertexConsumer consumer, PoseStack.Pose pose, float ticks, LionParams p,
                                            float lionCenterY, boolean colorPass) {
        float progress = Mth.clamp(ticks / SeraphimStats.ROAR_ROAR_TICKS, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
        float radius = 0.9F + 4.8F * eased;
        float fade = (1.0F - progress) * (1.0F - progress) * 0.78F * (colorPass ? 1.0F : 0.5F);
        if (fade > 0.01F) {
            int mainColor = argb(fade, colorPass ? 255 : 130, colorPass ? 198 : 92, colorPass ? 86 : 22);
            int innerColor = argb(fade * 0.7F, colorPass ? 255 : 110, colorPass ? 232 : 76, colorPass ? 150 : 18);
            ringXZ(consumer, pose, 0.0F, 0.09F, 0.0F, radius, 0.34F, 40, mainColor);
            ringXZ(consumer, pose, 0.0F, 0.11F, 0.0F, radius * 0.72F, 0.18F, 36, innerColor);
        }
        // 狮首周身竖向暗金能量环（XY 平面环绕身体中心，向外扩张）
        float vr = 1.2F + 2.1F * eased;
        float vFade = (1.0F - progress) * 0.5F * (colorPass ? 1.0F : 0.45F);
        if (vFade > 0.01F) {
            int vColor = argb(vFade, colorPass ? 230 : 110, colorPass ? 168 : 72, colorPass ? 62 : 16);
            ringXY(consumer, pose, 0.0F, lionCenterY, 0.0F, vr, 0.14F, 32, vColor);
        }
    }

    // ===== 狮首本体绘制 =====
    private static void drawLion(VertexConsumer consumer, PoseStack.Pose pose, LionParams p, boolean colorPass) {
        float alpha = p.alpha;
        if (alpha <= 0.01F) {
            return;
        }
        float depthScale = colorPass ? 1.0F : 0.55F;
        float fade = p.fadeProgress;
        // 由外向内消散：外层鬃毛最先变淡/破碎，头部最后消散
        float outerFade = 1.0F - smoothstep(0.02F, 0.55F, fade);
        float midFade = 1.0F - smoothstep(0.18F, 0.78F, fade);
        float innerFade = 1.0F - smoothstep(0.35F, 0.98F, fade);
        float headFade = 1.0F - smoothstep(0.45F, 1.0F, fade);

        // ---- 多层向外展开的鬃毛（三层，每层为带中脊的立体毛束） ----
        drawManeLayer(consumer, pose, p, colorPass, 28, 1.00F, 1.85F, 0.38F, 0.34F, 0.55F,
                alpha * outerFade * depthScale, DARK_GOLD, DEEP_GOLD, BLACK_GOLD, 1.0F);
        drawManeLayer(consumer, pose, p, colorPass, 20, 0.80F, 1.12F, 0.28F, 0.18F, 0.40F,
                alpha * midFade * depthScale, GOLD, DARK_GOLD, SHADOW_GOLD, 0.82F);
        drawManeLayer(consumer, pose, p, colorPass, 14, 0.62F, 0.66F, 0.22F, -0.04F, 0.24F,
                alpha * innerFade * depthScale, BRIGHT_GOLD, DEEP_GOLD, SHADOW_GOLD, 0.64F);

        // ---- 头部主体 ----
        float headAlpha = alpha * headFade;
        if (headAlpha <= 0.01F) {
            return;
        }
        float a = headAlpha * depthScale;
        int shadow = tone(BLACK_GOLD, a * 0.92F);
        int deep = tone(DEEP_GOLD, a * 0.95F);
        int dark = tone(DARK_GOLD, a * 0.92F);
        int gold = tone(GOLD, a * 0.94F);
        int bright = tone(BRIGHT_GOLD, a);
        int pale = tone(PALE_GOLD, a);
        int ivory = tone(IVORY, a * (colorPass ? 1.0F : 0.6F));

        // 眼眶暗影与后脑鬃根
        diamond(consumer, pose, 0.0F, 0.52F, 0.18F, 0.92F, 0.62F, 0.72F, tone(BLACK_GOLD, a), 0.65F);
        diamond(consumer, pose, 0.0F, 0.06F, -0.10F, 0.84F, 0.80F, 0.76F, dark, 1.0F);
        diamond(consumer, pose, 0.0F, 0.20F, -0.42F, 0.62F, 0.52F, 0.42F, gold, 1.05F);

        // 额头王冠骨脊（亮金棱面）
        diamond(consumer, pose, 0.0F, 0.60F, -0.48F, 0.30F, 0.24F, 0.30F, bright, 1.1F);
        diamond(consumer, pose, 0.0F, 0.78F, -0.12F, 0.22F, 0.26F, 0.28F, gold, 1.0F);

        // 眉骨与颧骨（左右对称）
        for (int side = -1; side <= 1; side += 2) {
            float s = side;
            // 眉骨：向内压低的亮金棱块，塑造威严怒目
            diamond(consumer, pose, s * 0.36F, 0.40F, -0.68F, 0.34F, 0.13F, 0.24F, bright, 1.1F);
            diamond(consumer, pose, s * 0.58F, 0.30F, -0.52F, 0.20F, 0.20F, 0.26F, gold, 1.0F);
            // 颧骨与颊侧暗影棱
            diamond(consumer, pose, s * 0.66F, -0.12F, -0.44F, 0.28F, 0.30F, 0.34F, deep, 0.95F);
            diamond(consumer, pose, s * 0.52F, -0.34F, -0.58F, 0.22F, 0.18F, 0.24F, dark, 0.9F);
            // 耳朵：黑金尖耳，内缘亮金
            spike(consumer, pose, s * 0.62F, 0.66F, 0.02F,
                    s * 0.86F, 1.18F, 0.16F, 0.16F, 0.0F, 0.10F, 0.0F, 0.0F, 0.14F, deep, 1.0F);
            if (colorPass) {
                spike(consumer, pose, s * 0.67F, 0.72F, -0.04F,
                        s * 0.82F, 1.08F, 0.10F, 0.07F, 0.0F, 0.04F, 0.0F, 0.0F, 0.06F, bright, 1.1F);
            }
            // 颊侧鬃毛小尖（增强威严）
            spike(consumer, pose, s * 0.72F, -0.30F, -0.20F,
                    s * 1.06F, -0.50F, -0.02F, 0.14F, 0.0F, 0.08F, 0.0F, 0.08F, 0.08F, gold, 1.0F);
        }

        // ---- 鼻梁、鼻头与上吻部 ----
        diamond(consumer, pose, 0.0F, 0.18F, -0.86F, 0.30F, 0.26F, 0.36F, gold, 1.05F);
        diamond(consumer, pose, 0.0F, 0.05F, -1.18F, 0.25F, 0.17F, 0.20F, tone(SHADOW_GOLD, a * (colorPass ? 1.0F : 0.7F)), 0.9F);
        // 鼻头黑金高光与鼻孔
        diamond(consumer, pose, 0.0F, 0.13F, -1.28F, 0.14F, 0.08F, 0.08F, shadow, 0.8F);
        for (int side = -1; side <= 1; side += 2) {
            diamond(consumer, pose, side * 0.11F, 0.02F, -1.26F, 0.045F, 0.04F, 0.04F, tone(BLACK_GOLD, a), 0.7F);
        }
        // 上吻垫（左右胡须垫）
        for (int side = -1; side <= 1; side += 2) {
            diamond(consumer, pose, side * 0.21F, -0.08F, -0.98F, 0.25F, 0.16F, 0.22F, dark, 0.98F);
        }

        // ---- 张开的口腔与下颚 ----
        float jawRad = -p.jawOpen * 0.62F;
        float jc = Mth.cos(jawRad);
        float js = Mth.sin(jawRad);
        // 口腔内部暗影（随开口拉长）
        int mouthColor = tone(BLACK_GOLD, a * (colorPass ? 1.0F : 0.75F));
        diamond(consumer, pose, 0.0F, -0.26F - 0.12F * p.jawOpen, -0.72F, 0.36F, 0.20F + 0.12F * p.jawOpen, 0.32F, mouthColor, 0.7F);
        if (colorPass && (p.charge || p.pause || p.eyeBoost > 1.3F)) {
            // 口中蓄积的圣能金芒
            float glowAlpha = a * (p.pause ? 0.55F + 0.12F * Mth.sin(p.time * 0.8F) : 0.75F);
            diamond(consumer, pose, 0.0F, -0.28F - 0.10F * p.jawOpen, -0.78F, 0.22F, 0.12F, 0.16F,
                    tone(BRIGHT_GOLD, glowAlpha), 1.15F);
        }
        // 下颚（绕铰链 (0,-0.34,-0.34) 绕 X 轴下翻开合）
        float hingeY = -0.34F;
        float hingeZ = -0.34F;
        float chinY = jawRotateY(-0.40F, -0.82F, hingeY, hingeZ, jc, js);
        float chinZ = jawRotateZ(-0.40F, -0.82F, hingeY, hingeZ, jc, js);
        float jawMidY = jawRotateY(-0.34F, -0.56F, hingeY, hingeZ, jc, js);
        float jawMidZ = jawRotateZ(-0.34F, -0.56F, hingeY, hingeZ, jc, js);
        diamond(consumer, pose, 0.0F, chinY, chinZ, 0.40F, 0.13F, 0.36F, dark, 1.0F);
        diamond(consumer, pose, 0.0F, jawMidY, jawMidZ, 0.46F, 0.16F, 0.30F, deep, 0.95F);
        for (int side = -1; side <= 1; side += 2) {
            float sy = jawRotateY(-0.32F, -0.42F, hingeY, hingeZ, jc, js);
            float sz = jawRotateZ(-0.32F, -0.42F, hingeY, hingeZ, jc, js);
            diamond(consumer, pose, side * 0.36F, sy, sz, 0.16F, 0.18F, 0.34F, shadow, 0.9F);
        }

        // ---- 尖牙：上犬齿/下犬齿/门齿 ----
        if (colorPass) {
            for (int side = -1; side <= 1; side += 2) {
                float s = side;
                // 上犬齿
                spike(consumer, pose, s * 0.28F, -0.25F, -0.92F,
                        s * 0.31F, -0.66F, -1.00F, 0.085F, 0.0F, 0.0F, 0.0F, 0.0F, 0.075F, ivory, 1.1F);
                // 上小门齿
                spike(consumer, pose, s * 0.09F, -0.25F, -1.08F,
                        s * 0.09F, -0.42F, -1.12F, 0.045F, 0.0F, 0.0F, 0.0F, 0.0F, 0.04F, pale, 1.05F);
                // 下犬齿（随下颚旋转）
                float lfBaseY = jawRotateY(-0.28F, -0.92F, hingeY, hingeZ, jc, js);
                float lfBaseZ = jawRotateZ(-0.28F, -0.92F, hingeY, hingeZ, jc, js);
                float lfTipY = jawRotateY(-0.26F, -0.98F, hingeY, hingeZ, jc, js) + 0.32F;
                float lfTipZ = jawRotateZ(-0.26F, -0.98F, hingeY, hingeZ, jc, js);
                spike(consumer, pose, s * 0.25F, lfBaseY, lfBaseZ,
                        s * 0.26F, lfTipY, lfTipZ, 0.07F, 0.0F, 0.0F, 0.0F, 0.0F, 0.06F, ivory, 1.08F);
                // 下门齿
                float liBaseY = jawRotateY(-0.22F, -1.00F, hingeY, hingeZ, jc, js);
                float liBaseZ = jawRotateZ(-0.22F, -1.00F, hingeY, hingeZ, jc, js);
                spike(consumer, pose, s * 0.08F, liBaseY, liBaseZ,
                        s * 0.08F, liBaseY + 0.16F, liBaseZ, 0.04F, 0.0F, 0.0F, 0.0F, 0.0F, 0.035F, pale, 1.0F);
            }
        }

        // ---- 发光的炽金双目 ----
        float eyeGlow = p.eyeBoost * (0.9F + 0.1F * Mth.sin(p.time * 1.1F));
        for (int side = -1; side <= 1; side += 2) {
            float s = side;
            if (!colorPass) {
                // 深度预通道：暗色眼窝
                diamond(consumer, pose, s * 0.38F, 0.26F, -0.78F, 0.20F, 0.13F, 0.10F, shadow, 0.8F);
            } else {
                float eyeAlpha = Mth.clamp(a * 0.95F * Math.min(1.0F, eyeGlow), 0.0F, 1.0F);
                int eyeColor = argb(eyeAlpha, 255, 242, 178);
                int haloColor = argb(eyeAlpha * 0.42F, 255, 196, 72);
                // 外圈光晕 + 内芯 + 四角星芒
                diamond(consumer, pose, s * 0.38F, 0.26F, -0.77F, 0.25F * eyeGlow, 0.155F * eyeGlow, 0.10F,
                        haloColor, 1.0F);
                diamond(consumer, pose, s * 0.38F, 0.26F, -0.79F, 0.145F * eyeGlow, 0.085F * eyeGlow, 0.09F,
                        eyeColor, 1.15F);
                spike(consumer, pose, s * 0.38F, 0.26F, -0.80F,
                        s * (0.38F + 0.34F * eyeGlow), 0.28F, -0.80F, 0.0F, 0.035F, 0.0F, 0.0F, 0.0F, 0.03F,
                        eyeColor, 1.1F);
                spike(consumer, pose, s * 0.38F, 0.26F, -0.80F,
                        s * 0.38F, 0.26F + 0.26F * eyeGlow, -0.80F, 0.03F, 0.0F, 0.0F, 0.0F, 0.0F, 0.03F,
                        eyeColor, 1.1F);
            }
        }

        // ---- 冲锋时的鬃毛暗金能量拖尾与面前空气冲击环 ----
        if (colorPass && (p.charge || p.pause)) {
            float trailStrength = p.charge ? 0.55F : 0.20F;
            for (int i = 0; i < 8; ++i) {
                float angle = TAU * (i / 8.0F) + 0.35F;
                float ca = Mth.cos(angle);
                float sa = Mth.sin(angle);
                float rBase = 1.45F * p.maneSpread;
                float rTip = rBase + (p.charge ? 1.55F : 0.55F) * p.maneSpread;
                float wave = 0.16F * Mth.sin(p.time * 0.9F + i * 1.7F);
                int c1 = argb(a * trailStrength, 150, 96, 22);
                int c2 = argb(a * trailStrength * 0.8F, 255, 190, 74);
                // 向后 (+Z) 拖曳的毛束能量尾迹
                spike(consumer, pose, ca * rBase, sa * rBase, 0.90F + p.maneSweep * 0.25F,
                        ca * rTip, sa * rTip, 1.15F + p.maneSweep * 1.25F + wave,
                        0.20F, 0.0F, 0.16F, 0.0F, 0.0F, 0.20F, c1, 0.95F);
                spike(consumer, pose, ca * rBase, sa * rBase, 0.95F + p.maneSweep * 0.25F,
                        ca * (rTip - 0.25F), sa * (rTip - 0.25F), 1.10F + p.maneSweep * 1.05F,
                        0.07F, 0.0F, 0.12F, 0.0F, 0.0F, 0.07F, c2, 1.05F);
            }
            if (p.charge) {
                // 面前空间压缩/空气激波环
                for (int i = 0; i < 3; ++i) {
                    float phase = (p.time * 0.45F + i * 0.33F) % 1.0F;
                    float radius = 0.9F + 1.15F * phase;
                    float ringAlpha = (1.0F - phase) * 0.36F * a;
                    int rc = argb(ringAlpha, 255, 224, 150);
                    ringXY(consumer, pose, 0.0F, 0.0F, -1.55F - phase * 0.35F, radius, 0.06F, 26, rc);
                }
            }
        }
        if (colorPass && p.finalCharge) {
            // 第三次冲锋：鬃毛外缘炽金能量额外增强
            float boostAlpha = a * 0.42F * (0.8F + 0.2F * Mth.sin(p.time * 1.4F));
            int ringColor = argb(boostAlpha, 255, 208, 116);
            ringXY(consumer, pose, 0.0F, 0.0F, 0.42F, 2.72F, 0.14F, 30, ringColor);
        }

        // ---- 结束消散：由外向内破碎的金色碎片 ----
        if (colorPass && p.fadeProgress > 0.0F) {
            drawDissolveShards(consumer, pose, p, a);
            // 头部向外剥离的最后金环
            float ringProgress = smoothstep(0.3F, 1.0F, p.fadeProgress);
            if (ringProgress > 0.01F && ringProgress < 0.99F) {
                float ringAlpha = Mth.sin(ringProgress * (float) Math.PI) * 0.4F;
                ringXY(consumer, pose, 0.0F, 0.0F, 0.35F, 0.8F + 1.1F * ringProgress, 0.10F, 26,
                        argb(ringAlpha, 255, 224, 140));
            }
        }
    }

    private static float jawRotateY(float y, float z, float hingeY, float hingeZ, float cos, float sin) {
        float dy = y - hingeY;
        float dz = z - hingeZ;
        return hingeY + dy * cos - dz * sin;
    }

    private static float jawRotateZ(float y, float z, float hingeY, float hingeZ, float cos, float sin) {
        float dy = y - hingeY;
        float dz = z - hingeZ;
        return hingeZ + dy * sin + dz * cos;
    }

    // 单层鬃毛：count 根带中脊的立体毛束，径向展开并按 maneSweep 后掠
    private static void drawManeLayer(VertexConsumer consumer, PoseStack.Pose pose, LionParams p, boolean colorPass,
                                      int count, float baseRadius, float length, float baseWidth, float baseZ,
                                      float swirl, float alpha, int mainColor, int shadeColor, int deepColor,
                                      float radiusFactor) {
        if (alpha <= 0.01F) {
            return;
        }
        float spread = p.maneSpread;
        float sweep = p.maneSweep;
        mainColor = tone(mainColor, alpha);
        shadeColor = tone(shadeColor, alpha);
        deepColor = tone(deepColor, alpha);
        for (int i = 0; i < count; ++i) {
            float angle = TAU * (i / (float) count) + swirl;
            float ca = Mth.cos(angle);
            float sa = Mth.sin(angle);
            float tx = -sa;
            float ty = ca;
            float wave = 0.10F * Mth.sin(p.time * 0.8F + i * 1.37F);
            float r0 = baseRadius * spread * radiusFactor;
            float len = length * (0.86F + 0.14F * radiusFactor) * (0.45F + 0.55F * spread) * (1.0F - 0.12F * sweep);
            float rTip = r0 + len;
            float zTip = baseZ + 0.42F + sweep * 0.95F + wave;
            float w = baseWidth;
            float bx = ca * r0;
            float by = sa * r0;
            float bz = baseZ;
            float tipX = ca * rTip;
            float tipY = sa * rTip;
            // 基环左右角 + 中脊控制点（立体折面）
            float lx = bx - tx * w;
            float ly = by - ty * w;
            float rx = bx + tx * w;
            float ry = by + ty * w;
            float mx = bx + ca * (len * 0.28F);
            float my = by + sa * (len * 0.28F);
            float mz = bz + 0.20F + sweep * 0.22F;
            // 两个主面做明暗对比形成黑金阴影面
            tri(consumer, pose, lx, ly, bz + 0.06F, rx, ry, bz - 0.06F, mx, my, mz, shadeColor);
            tri(consumer, pose, lx, ly, bz + 0.06F, mx, my, mz, tipX, tipY, zTip, mainColor);
            tri(consumer, pose, mx, my, mz, rx, ry, bz - 0.06F, tipX, tipY, zTip, deepColor);
            // 背脊暗面
            tri(consumer, pose, lx, ly, bz + 0.06F, rx, ry, bz - 0.06F, mx, my, mz - 0.14F,
                    tone(deepColor, colorPass ? 0.82F : 0.8F));
            if (colorPass) {
                // 亮金毛尖：沿主脊外 45% 段覆盖更亮金色
                float s0 = 0.52F;
                float sx = ca * (r0 + len * s0);
                float sy = sa * (r0 + len * s0);
                float sz = bz + 0.20F + sweep * 0.22F + (zTip - mz) * s0;
                int tipColor = tone(p.finalCharge ? PALE_GOLD : BRIGHT_GOLD, alpha * 0.95F);
                tri(consumer, pose, sx - tx * w * 0.42F, sy - ty * w * 0.42F, sz, sx + tx * w * 0.42F, sy + ty * w * 0.42F, sz,
                        tipX, tipY, zTip, tipColor);
            }
        }
    }

    private static void drawDissolveShards(VertexConsumer consumer, PoseStack.Pose pose, LionParams p, float headAlpha) {
        float progress = p.fadeProgress;
        // 36 片金色碎片：外层先生成，随后向内层延伸；碎片向外飘散并淡出
        for (int i = 0; i < 36; ++i) {
            float h1 = hash(i, 1);
            float h2 = hash(i, 2);
            float h3 = hash(i, 3);
            float h4 = hash(i, 4);
            float radiusNorm = 0.45F + 0.55F * h1; // 0.45 内 → 1 外
            float birth = 0.03F + (1.0F - radiusNorm) * 0.42F;
            float age = progress - birth;
            if (age < 0.0F || age > 0.55F) {
                continue;
            }
            float age01 = age / 0.55F;
            float fadeIn = Mth.clamp(age / 0.06F, 0.0F, 1.0F);
            float fadeOut = 1.0F - age01;
            float alpha = fadeIn * fadeOut * fadeOut * 0.95F;
            int alphaByte = Mth.clamp((int) (alpha * 255.0F), 0, 255);
            if (alphaByte <= 2) {
                continue;
            }
            float angle = TAU * h2 + age * (0.6F + h3 * 0.8F);
            float baseR = 0.65F + 1.75F * h1;
            float baseY = (h3 - 0.5F) * 2.5F;
            float outR = baseR + (0.5F + h4 * 0.9F) * age * 2.2F;
            float px = Mth.cos(angle) * outR;
            float py = baseY + (h4 - 0.5F) * 1.2F * age * 2.0F + 0.25F * age * 2.2F;
            float pz = Mth.sin(angle) * outR * 0.95F + 0.35F + age * 1.4F;
            float size = (0.07F + 0.08F * h4) * (1.0F - 0.35F * age01);
            int color = (i % 4 == 0) ? argb(alphaByte, 255, 244, 196)
                    : (i % 4 == 1) ? argb(alphaByte, 255, 198, 86)
                    : (i % 4 == 2) ? argb(alphaByte, 196, 124, 36)
                    : argb(alphaByte, 92, 58, 16);
            float spin = age * (0.25F + h2 * 0.2F) * (i % 2 == 0 ? 1.0F : -1.0F) + h3 * TAU;
            float cs = Mth.cos(spin) * size;
            float sn = Mth.sin(spin) * size;
            // 拉长的菱形金色碎片：沿局部 Y 轴拉长，带旋转的短轴
            diamond(consumer, pose, px, py, pz, cs, size * 2.3F, sn, color, 1.0F);
        }
    }

    // ===== 通用几何绘制辅助 =====
    // 八面体菱形：±X/±Y/±Z 共 6 顶点，8 个三角面按朝向做明暗分面
    private static void diamond(VertexConsumer consumer, PoseStack.Pose pose,
                                float cx, float cy, float cz,
                                float rx, float ry, float rz,
                                int color, float brightness) {
        float xp = cx + rx, xm = cx - rx;
        float yp = cy + ry, ym = cy - ry;
        float zp = cz + rz, zm = cz - rz;
        // 顶面四瓣（较亮）
        tri(consumer, pose, cx, yp, cz, xp, cy, cz, cx, cy, zp, modulate(color, brightness));
        tri(consumer, pose, cx, yp, cz, cx, cy, zp, xm, cy, cz, modulate(color, brightness * 0.94F));
        tri(consumer, pose, cx, yp, cz, xm, cy, cz, cx, cy, zm, modulate(color, brightness * 0.78F));
        tri(consumer, pose, cx, yp, cz, cx, cy, zm, xp, cy, cz, modulate(color, brightness * 0.82F));
        // 底面四瓣（较暗，形成黑金阴影）
        tri(consumer, pose, cx, ym, cz, cx, cy, zp, xp, cy, cz, modulate(color, brightness * 0.74F));
        tri(consumer, pose, cx, ym, cz, xm, cy, cz, cx, cy, zp, modulate(color, brightness * 0.66F));
        tri(consumer, pose, cx, ym, cz, cx, cy, zm, xm, cy, cz, modulate(color, brightness * 0.52F));
        tri(consumer, pose, cx, ym, cz, xp, cy, cz, cx, cy, zm, modulate(color, brightness * 0.56F));
    }

    // 四棱锥尖刺：底环中心 base，径向偏移 u/v，尖端 tip
    private static void spike(VertexConsumer consumer, PoseStack.Pose pose,
                              float bx, float by, float bz,
                              float tx, float ty, float tz,
                              float ux, float uy, float uz,
                              float vx, float vy, float vz,
                              int color, float brightness) {
        float p0x = bx + ux, p0y = by + uy, p0z = bz + uz;
        float p1x = bx + vx, p1y = by + vy, p1z = bz + vz;
        float p2x = bx - ux, p2y = by - uy, p2z = bz - uz;
        float p3x = bx - vx, p3y = by - vy, p3z = bz - vz;
        int bright = modulate(color, brightness);
        int shade = modulate(color, brightness * 0.66F);
        tri(consumer, pose, p0x, p0y, p0z, p1x, p1y, p1z, tx, ty, tz, bright);
        tri(consumer, pose, p1x, p1y, p1z, p2x, p2y, p2z, tx, ty, tz, shade);
        tri(consumer, pose, p2x, p2y, p2z, p3x, p3y, p3z, tx, ty, tz, bright);
        tri(consumer, pose, p3x, p3y, p3z, p0x, p0y, p0z, tx, ty, tz, shade);
    }

    // 水平环（XZ 平面，围绕 y 轴）
    private static void ringXZ(VertexConsumer consumer, PoseStack.Pose pose,
                               float cx, float cy, float cz, float radius, float width, int segments, int color) {
        float inner = Math.max(0.0F, radius - width * 0.5F);
        float outer = radius + width * 0.5F;
        for (int i = 0; i < segments; ++i) {
            float a0 = TAU * (i / (float) segments);
            float a1 = TAU * ((i + 1) / (float) segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(consumer, pose,
                    cx + c0 * inner, cy, cz + s0 * inner,
                    cx + c0 * outer, cy, cz + s0 * outer,
                    cx + c1 * outer, cy, cz + s1 * outer,
                    cx + c1 * inner, cy, cz + s1 * inner, color);
        }
    }

    // 竖向环（XY 平面，面向 -Z/+Z）
    private static void ringXY(VertexConsumer consumer, PoseStack.Pose pose,
                               float cx, float cy, float cz, float radius, float width, int segments, int color) {
        float inner = Math.max(0.0F, radius - width * 0.5F);
        float outer = radius + width * 0.5F;
        for (int i = 0; i < segments; ++i) {
            float a0 = TAU * (i / (float) segments);
            float a1 = TAU * ((i + 1) / (float) segments);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(consumer, pose,
                    cx + c0 * inner, cy + s0 * inner, cz,
                    cx + c0 * outer, cy + s0 * outer, cz,
                    cx + c1 * outer, cy + s1 * outer, cz,
                    cx + c1 * inner, cy + s1 * inner, cz, color);
        }
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose pose,
                             float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, int color) {
        tri(consumer, pose, x1, y1, z1, x2, y2, z2, x3, y3, z3, color);
        tri(consumer, pose, x1, y1, z1, x3, y3, z3, x4, y4, z4, color);
    }

    private static void tri(VertexConsumer consumer, PoseStack.Pose pose,
                            float x1, float y1, float z1,
                            float x2, float y2, float z2,
                            float x3, float y3, float z3, int color) {
        consumer.addVertex(pose, x1, y1, z1).setColor(color);
        consumer.addVertex(pose, x2, y2, z2).setColor(color);
        consumer.addVertex(pose, x3, y3, z3).setColor(color);
    }

    private static int tone(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int argb(float alpha, int r, int g, int b) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private static int modulate(int color, float scale) {
        int a = (color >>> 24) & 0xFF;
        int r = Math.min(255, Math.round(((color >> 16) & 0xFF) * scale));
        int g = Math.min(255, Math.round(((color >> 8) & 0xFF) * scale));
        int b = Math.min(255, Math.round((color & 0xFF) * scale));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float hash(int index, int salt) {
        float value = Mth.sin(index * 12.9898F + salt * 78.233F) * 43758.5453F;
        return value - Mth.floor(value);
    }
}
