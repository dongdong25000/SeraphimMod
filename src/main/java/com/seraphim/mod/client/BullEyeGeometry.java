package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3BullEyeSkillController.BullEyeState;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.PlayerBullEyeCastEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 第三阶段终极技能「牛眼·混沌虹蚀」纯代码自定义几何：不新增任何模型/贴图/材质文件
// 黑核使用 debugQuads 的 POSITION_COLOR 正常混色保证纯黑不透明；虹彩/暗金发光层使用 dragonRaysDepth + dragonRays 加色
final class BullEyeGeometry {
    private static final float TAU = (float) (Math.PI * 2.0D);
    private static final int[] IRIDESCENT = {
            0xFF3028, 0xFF8A20, 0xFFE050, 0x48F070, 0x2CE2F0, 0x3C70FF, 0xC050FF
    };
    private static final int PURE_BLACK = 0xFF000000;
    private static final int DEEP_OBSIDIAN = 0xFF020206;
    private static final int DARK_FACET = 0xFF08080E;

    private BullEyeGeometry() {}

    private static final class Params {
        BullEyeState state;
        float ticks;
        float time;
        float eyeOpen;
        float eyeWide;
        float charge;
        float fire;
        float recover;
        float beamLen;
        float beamAlpha;
        float coreThin;
        boolean beamVisible;
        List<Float> visualHits;
    }

    // 渲染输入：BOSS 使用 bull_head 骨骼矩阵与胸口偏移，玩家使用实体锚点（胸口）+ 视角朝向 + 前向偏移
    private static final class RenderInput {
        Entity entity;
        BullEyeState state;
        float stateTicks;
        float tickCount;
        float yaw;
        float pitch;
        float partialTick;
        Vec3 visualPosition;
        float syncedBeamLength;
        Matrix4f bullHeadMatrix;
        boolean mergedCharge;
        boolean playerSource;
        UUID casterUuid;
        double eyeLocalX;
        double eyeLocalY;
        double eyeLocalZ;
        float mergedChargeTicks;
    }

    static void render(SeraphimPhase3Entity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, Matrix4f bullHeadMatrix) {
        BullEyeState state = entity.getBullEyeState();
        if (state == BullEyeState.IDLE) {
            return;
        }
        RenderInput in = new RenderInput();
        in.entity = entity;
        in.state = state;
        in.stateTicks = entity.getBullEyeStateTicks();
        in.tickCount = entity.tickCount;
        in.yaw = entityYaw;
        in.pitch = entity.getXRot();
        in.partialTick = partialTick;
        in.visualPosition = entity.getPosition(partialTick);
        in.syncedBeamLength = entity.getBullEyeBeamLength();
        in.bullHeadMatrix = bullHeadMatrix;
        in.mergedCharge = false;
        in.playerSource = false;
        in.casterUuid = null;
        in.eyeLocalX = SeraphimStats.BULL_EYE_LOCAL_X;
        in.eyeLocalY = SeraphimStats.BULL_EYE_LOCAL_Y;
        in.eyeLocalZ = SeraphimStats.BULL_EYE_LOCAL_Z;
        in.mergedChargeTicks = 0.0F;
        renderInternal(in, poseStack, bufferSource);
    }

    // 玩家版：不渲染 BOSS 全身能量环，45 刻蓄力合并「睁眼 + 蓄力」曲线，其余光束/命中/收束几何完全复用
    static void renderPlayer(PlayerBullEyeCastEntity entity, float yaw, float pitch, float partialTick,
                             PoseStack poseStack, MultiBufferSource bufferSource) {
        BullEyeState state = entity.getBullEyeState();
        if (state == BullEyeState.IDLE) {
            return;
        }
        RenderInput in = new RenderInput();
        in.entity = entity;
        in.state = state;
        in.stateTicks = entity.getBullEyeStateTicks();
        in.tickCount = entity.tickCount;
        in.yaw = yaw;
        in.pitch = pitch;
        in.partialTick = partialTick;
        in.visualPosition = entity.getPosition(partialTick);
        in.syncedBeamLength = entity.getBullEyeBeamLength();
        in.bullHeadMatrix = null;
        in.mergedCharge = true;
        in.playerSource = true;
        in.casterUuid = entity.getCasterUuid();
        in.eyeLocalX = PlayerBullEyeCastEntity.PLAYER_EYE_LOCAL_X;
        in.eyeLocalY = PlayerBullEyeCastEntity.PLAYER_EYE_LOCAL_Y;
        in.eyeLocalZ = PlayerBullEyeCastEntity.PLAYER_EYE_LOCAL_Z;
        in.mergedChargeTicks = PlayerBullEyeCastEntity.CHARGE_TICKS;
        renderInternal(in, poseStack, bufferSource);
    }

    private static void renderInternal(RenderInput in, PoseStack poseStack, MultiBufferSource bufferSource) {
        Params p = buildParams(in);
        p.visualHits = collectVisualHits(in, p.beamLen, p.beamVisible);

        // 1) 纯黑/深黑几何：不透明正常混合，先占据黑色主体并写入深度
        VertexConsumer black = bufferSource.getBuffer(RenderType.debugQuads());
        renderBlackPass(black, poseStack, in, p);

        // 2) 加色发光几何：深度预写 + 虹彩/暗金颜色层，确保多相机角度体积感且不把黑核洗白
        VertexConsumer depth = bufferSource.getBuffer(RenderType.dragonRaysDepth());
        renderGlowPass(depth, poseStack, in, p);
        VertexConsumer glow = bufferSource.getBuffer(RenderType.dragonRays());
        renderGlowPass(glow, poseStack, in, p);
    }

    private static Params buildParams(RenderInput in) {
        Params p = new Params();
        p.state = in.state;
        p.ticks = in.stateTicks + in.partialTick;
        p.time = in.tickCount + in.partialTick;
        p.eyeOpen = 1.0F;
        p.eyeWide = 1.0F;
        p.charge = 1.0F;
        p.fire = 0.0F;
        p.recover = 0.0F;
        p.beamLen = 0.0F;
        p.beamAlpha = 1.0F;
        p.coreThin = 1.0F;
        p.beamVisible = false;
        switch (in.state) {
            case EYE_OPEN -> {
                float t = Mth.clamp(p.ticks / SeraphimStats.BULL_EYE_EYE_OPEN_TICKS, 0.0F, 1.0F);
                p.eyeOpen = smoothstep(0.0F, 1.0F, t);
                p.charge = 0.0F;
            }
            case CHARGING -> {
                if (in.mergedCharge) {
                    // 玩家 45 刻蓄力：前 15 刻（1/3）完成睁眼，全程继续聚能与眼球扩张
                    float t = Mth.clamp(p.ticks / in.mergedChargeTicks, 0.0F, 1.0F);
                    float openFraction = SeraphimStats.BULL_EYE_EYE_OPEN_TICKS
                            / (float) (SeraphimStats.BULL_EYE_EYE_OPEN_TICKS + SeraphimStats.BULL_EYE_CHARGING_TICKS);
                    p.eyeOpen = smoothstep(0.0F, openFraction, t);
                    p.eyeWide = 1.0F + 0.22F * smoothstep(0.0F, 1.0F, t);
                    p.charge = t;
                    p.fire = 0.0F;
                } else {
                    float t = Mth.clamp(p.ticks / SeraphimStats.BULL_EYE_CHARGING_TICKS, 0.0F, 1.0F);
                    p.eyeOpen = 1.0F;
                    p.eyeWide = 1.0F + 0.22F * smoothstep(0.0F, 1.0F, t);
                    p.charge = t;
                    p.fire = 0.0F;
                }
            }
            case FIRING -> {
                p.eyeOpen = 1.0F;
                p.eyeWide = 1.22F;
                p.charge = 1.0F;
                p.fire = 1.0F;
                float synced = in.syncedBeamLength;
                p.beamLen = synced > 0.05F ? synced : (float) SeraphimStats.BULL_EYE_BEAM_RANGE;
                p.beamVisible = true;
            }
            case RECOVERY -> {
                float t = Mth.clamp(p.ticks / SeraphimStats.BULL_EYE_RECOVERY_TICKS, 0.0F, 1.0F);
                p.recover = t;
                p.eyeOpen = 1.0F - smoothstep(0.0F, 1.0F, t);
                p.eyeWide = 1.22F;
                p.charge = 1.0F - t;
                p.fire = 0.0F;
                float synced = in.syncedBeamLength;
                float baseLen = synced > 0.05F ? synced : (float) SeraphimStats.BULL_EYE_BEAM_RANGE;
                p.beamLen = baseLen * (1.0F - smoothstep(0.10F, 1.0F, t));
                p.beamAlpha = 1.0F - smoothstep(0.25F, 1.0F, t);
                p.coreThin = 1.0F - 0.88F * smoothstep(0.0F, 1.0F, t);
                p.beamVisible = p.beamLen > 0.15F && p.beamAlpha > 0.03F;
            }
            default -> {
                p.eyeOpen = 0.0F;
            }
        }
        return p;
    }

    // ===== 黑色/深黑主体通道（QUADS） =====
    private static void renderBlackPass(VertexConsumer consumer, PoseStack poseStack, RenderInput in, Params p) {
        // 胸口/胸前牛眼与蓄力黑色多面体：BOSS 锚定 bull_head 骨骼真实矩阵；玩家锚定实体的胸前朝向偏移点
        poseStack.pushPose();
        if (in.bullHeadMatrix != null) {
            poseStack.last().pose().set(in.bullHeadMatrix);
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - in.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-in.pitch));
        }
        poseStack.translate((float) in.eyeLocalX, (float) in.eyeLocalY, (float) in.eyeLocalZ);
        drawEyeBlack(consumer, poseStack.last(), p);
        poseStack.popPose();

        // 光束与命中点：实体身体坐标系（局部 -Z 为前方）
        if (p.beamVisible || p.state == BullEyeState.RECOVERY) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - in.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-in.pitch));
            poseStack.translate((float) in.eyeLocalX, (float) in.eyeLocalY, (float) in.eyeLocalZ);
            drawBeamBlack(consumer, poseStack.last(), p);
            poseStack.popPose();
        }
    }

    // ===== 虹彩/暗金发光通道（TRIANGLES 加色） =====
    private static void renderGlowPass(VertexConsumer c, PoseStack poseStack, RenderInput in, Params p) {
        // 1) 胸口/胸前牛眼纹路、虹彩与蓄力几何
        poseStack.pushPose();
        if (in.bullHeadMatrix != null) {
            poseStack.last().pose().set(in.bullHeadMatrix);
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - in.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-in.pitch));
        }
        poseStack.translate((float) in.eyeLocalX, (float) in.eyeLocalY, (float) in.eyeLocalZ);
        drawEyeGlow(c, poseStack.last(), p);
        poseStack.popPose();

        // 2) 全身短暂虹彩能量（仅 BOSS 睁眼/蓄力早期；玩家版只保留牛眼/光束避免全身特效套在玩家身上）
        if (!in.playerSource
                && (p.state == BullEyeState.EYE_OPEN || (p.state == BullEyeState.CHARGING && p.ticks < 14.0F))) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - in.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-in.pitch));
            drawBodyEnergy(c, poseStack.last(), p);
            poseStack.popPose();
        }

        // 3) 光束与命中点
        if (p.beamVisible || p.state == BullEyeState.RECOVERY) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - in.yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(-in.pitch));
            poseStack.translate((float) in.eyeLocalX, (float) in.eyeLocalY, (float) in.eyeLocalZ);
            drawBeamGlow(c, poseStack.last(), p);
            poseStack.popPose();
        }
    }

    private static void drawEyeBlack(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float open = p.eyeOpen;
        if (open > 0.01F) {
            float wide = p.eyeWide;
            // 眼眶黑底与竖瞳黑核：纯黑填充，黑核高度随睁眼缓慢张开
            float socketRy = (0.06F + 0.58F * open) * wide;
            filledEllipseQuads(c, pose, 0.0F, 0.0F, -0.015F, 0.80F * wide, socketRy, 10, DARK_FACET);
            float irisRy = (0.03F + 0.42F * open) * wide;
            filledEllipseQuads(c, pose, 0.0F, 0.0F, -0.035F, 0.52F * wide, irisRy, 8, PURE_BLACK);
            float pupilScale = 0.72F + 0.22F * p.charge;
            filledEllipseQuads(c, pose, 0.0F, 0.0F, -0.055F, 0.36F * wide * pupilScale,
                    Math.max(0.02F, irisRy * 0.72F * pupilScale), 8, DEEP_OBSIDIAN);
        }
        if (p.charge > 0.02F && p.state != BullEyeState.RECOVERY) {
            // 蓄力核心：眼内黑核与前方多层旋转黑色多面体（少量固定对象）
            for (int i = 0; i < 3; ++i) {
                float phase = p.time * (0.09F + 0.03F * i) + i * 2.1F;
                float orbit = 1.05F + 0.18F * i;
                float px = Mth.cos(phase) * orbit;
                float py = Mth.sin(phase) * orbit * 0.85F;
                float pz = -0.65F - 0.35F * Mth.sin(phase * 1.3F + i) - 0.25F * p.charge;
                float size = (0.16F + 0.07F * i) * (0.45F + 0.55F * p.charge);
                blackDiamond(c, pose, px, py, pz, size, size * 1.45F, size, p.time * 0.7F + i);
            }
            float coreSize = (0.20F + 0.26F * p.charge) * (0.9F + 0.06F * Mth.sin(p.time * 0.45F));
            blackDiamond(c, pose, 0.0F, 0.0F, -1.15F - 0.55F * p.charge, coreSize * 0.9F,
                    coreSize * 1.35F, coreSize * 0.9F, p.time * 0.55F);
        }
    }

    private static void drawBeamBlack(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float len = p.beamLen;
        if (len > 0.05F) {
            float radius = 0.80F * p.coreThin;
            if (p.state == BullEyeState.FIRING) {
                // 核心半径仅做极轻微稳定呼吸，避免剧烈闪烁
                radius *= 1.0F + 0.015F * Mth.sin(p.time * 0.22F);
            }
            if (radius > 0.03F) {
                int sides = 12;
                float zStart = -0.08F;
                float zEnd = -len;
                for (int i = 0; i < sides; ++i) {
                    float a0 = TAU * (i / (float) sides);
                    float a1 = TAU * ((i + 1) / (float) sides);
                    float x0 = Mth.cos(a0) * radius;
                    float y0 = Mth.sin(a0) * radius;
                    float x1 = Mth.cos(a1) * radius;
                    float y1 = Mth.sin(a1) * radius;
                    // 每段圆柱面用不透明纯黑四边形，保证连续无缝隙且不被彩色层覆盖洗白
                    c.addVertex(pose, x0, y0, zStart).setColor(PURE_BLACK);
                    c.addVertex(pose, x1, y1, zStart).setColor(PURE_BLACK);
                    c.addVertex(pose, x1, y1, zEnd).setColor(PURE_BLACK);
                    c.addVertex(pose, x0, y0, zEnd).setColor(PURE_BLACK);
                }
                // 末端封口黑面，防止从正前方看到中空
                filledEllipseQuads(c, pose, 0.0F, 0.0F, zEnd + 0.02F, radius * 0.98F, radius * 0.98F, 6, PURE_BLACK);
                // 眼口处黑核根封口
                filledEllipseQuads(c, pose, 0.0F, 0.0F, zStart - 0.01F, radius * 0.6F, radius * 0.6F, 5, PURE_BLACK);
            }
        }
        // 命中点黑色扩张几何（末端与光束沿途实体命中点）
        if (p.state == BullEyeState.FIRING && len > 0.05F) {
            drawHitBlack(c, pose, 0.0F, 0.0F, -len, 1.0F, p.time, 0);
            if (p.visualHits != null) {
                for (int i = 0; i < p.visualHits.size(); ++i) {
                    drawHitBlack(c, pose, 0.0F, 0.0F, -p.visualHits.get(i), 0.62F, p.time, i + 1);
                }
            }
        }
    }

    private static void drawHitBlack(VertexConsumer c, PoseStack.Pose pose, float x, float y, float z,
                                     float scale, float time, int salt) {
        float cycle = fract(time * 0.55F + hash(salt, 13) * 0.97F);
        float expand = scale * (0.55F + 1.85F * cycle);
        int alpha = Mth.clamp((int) ((1.0F - cycle) * (1.0F - cycle) * 205.0F), 0, 255);
        int black = (alpha << 24) | 0x000000;
        blackStarQuads(c, pose, x, y, z + 0.05F, expand, expand * 0.72F, 6, time * 0.4F + salt, black);
        filledEllipseQuads(c, pose, x, y, z + 0.04F, expand * 0.42F, expand * 0.42F, 5, black);
    }

    private static void drawEyeGlow(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float open = p.eyeOpen;
        float wide = p.eyeWide;
        float goldPulse = 0.82F + 0.18F * Mth.sin(p.time * 0.5F);
        if (open > 0.02F) {
            // 暗金能量外环（带旋转缺口分段，围绕胸口眼）
            float ringAlpha = smoothstep(0.0F, 0.45F, open);
            arcRing(c, pose, 0.0F, 0.0F, -0.03F, 0.86F * wide, 0.93F * wide, 36, p.time * 0.06F,
                    0.0F, TAU, tone(0xC79538, 0.62F * ringAlpha * goldPulse), 0.15F, 0.85F, 0);
            arcRing(c, pose, 0.0F, 0.0F, -0.02F, 1.10F * wide, 1.15F * wide, 40, -p.time * 0.045F,
                    0.0F, TAU, tone(0xF0C866, 0.46F * ringAlpha * goldPulse), 0.22F, 0.72F, 1);
            if (p.charge > 0.05F) {
                float chargeAlpha = 0.25F + 0.55F * p.charge;
                arcRing(c, pose, 0.0F, 0.0F, -0.01F, 1.30F * wide, 1.36F * wide, 32, p.time * 0.11F,
                        0.0F, TAU, tone(0x8E5F1E, 0.5F * chargeAlpha), 0.35F, 0.65F, 2);
                arcRing(c, pose, 0.0F, 0.0F, -0.02F, 1.52F, 1.56F, 28, -p.time * 0.14F,
                        0.0F, TAU, tone(0xD9A84A, 0.30F * chargeAlpha), 0.45F, 0.55F, 3);
            }
            // 暗金菱形放射纹路（8 个固定方向）
            for (int i = 0; i < 8; ++i) {
                float angle = TAU * (i / 8.0F) + 0.10F * Mth.sin(p.time * 0.35F + i);
                float outer = 0.90F + 0.40F * p.charge;
                float inner = 0.66F;
                float cx = Mth.cos(angle);
                float cy = Mth.sin(angle);
                float px = -cy;
                float py = cx;
                float tx = cx * inner;
                float ty = cy * inner;
                float ox = cx * outer;
                float oy = cy * outer;
                float halfW = 0.070F + 0.035F * p.charge;
                int col = tone(0xE3B657, (0.42F + 0.35F * p.charge) * open * goldPulse * (0.7F + 0.3F * hash(i, 3)));
                tri(c, pose, ox, oy, -0.025F, tx + px * halfW, ty + py * halfW, -0.025F,
                        ox - cx * 0.22F, oy - cy * 0.22F, -0.04F, col);
                tri(c, pose, ox, oy, -0.025F, ox - cx * 0.22F, oy - cy * 0.22F, -0.04F,
                        tx - px * halfW, ty - py * halfW, -0.025F, modulate(col, 0.8F));
            }
            // 眼内黑色虹彩能量：细弧沿黑核表面流动，颜色交织但不遮满黑核
            if (open > 0.18F) {
                for (int k = 0; k < 3; ++k) {
                    float radius = (0.20F + 0.085F * k) * wide;
                    arcRingIridescent(c, pose, 0.0F, 0.0F, -0.065F, radius, radius + 0.035F, 20,
                            p.time * (0.10F + 0.03F * k) * (k % 2 == 0 ? 1.0F : -1.0F) + k * 1.9F,
                            0.0F, TAU, 0.34F * open, p.time * 0.07F + k * 0.29F, 0.55F);
                }
            }
        }
        if (p.charge > 0.02F && p.state != BullEyeState.RECOVERY) {
            drawChargingGlow(c, pose, p, wide);
        }
        if (p.state == BullEyeState.RECOVERY) {
            drawRecoveryEyeFragments(c, pose, p);
        }
    }

    private static void drawChargingGlow(VertexConsumer c, PoseStack.Pose pose, Params p, float wide) {
        float charge = p.charge;
        // 前方聚能：多层收缩环与汇聚楔形
        float centerZ = -1.45F - 0.75F * charge;
        for (int i = 0; i < 3; ++i) {
            float phase = fract(p.time * 0.12F + i * 0.33F);
            float r = Mth.lerp(phase, 1.25F, 0.18F) * (0.75F + 0.25F * charge);
            int col = tone(0xD9AE52, (0.34F + 0.36F * charge) * (1.0F - phase) * (0.7F + 0.3F * openFactor(p)));
            arcRing(c, pose, 0.0F, 0.0F, centerZ - 0.18F * i, r, r + 0.055F, 24, p.time * 0.25F * (i % 2 == 0 ? 1.0F : -1.0F),
                    0.0F, TAU, col, 0.1F, 0.9F, i);
        }
        // 能量汇聚线：从外圈沿径向向中心收束
        int streaks = 10;
        for (int i = 0; i < streaks; ++i) {
            float angle = TAU * (i / (float) streaks) + 0.22F * i + p.time * 0.035F;
            float phase = fract(p.time * 0.16F + hash(i, 21));
            float r0 = Mth.lerp(phase, 1.85F, 0.42F);
            float r1 = r0 + 0.34F;
            float cx = Mth.cos(angle);
            float cy = Mth.sin(angle);
            float px = -cy;
            float py = cx;
            float z = -0.55F - 0.40F * phase;
            float w = 0.045F * (1.0F - phase * 0.6F);
            int col = tone(i % 3 == 0 ? 0xE6BC64 : 0x9B6C26,
                    (0.24F + 0.40F * charge) * (1.0F - phase) * (0.65F + 0.35F * hash(i, 5)));
            tri(c, pose, cx * r0, cy * r0, z, cx * r1 + px * w, cy * r1 + py * w, z,
                    cx * r1 - px * w, cy * r1 - py * w, z, col);
        }
        // 环绕眼部的旋转暗金菱形轮廓（对应黑色多面体的金色棱光）
        for (int i = 0; i < 3; ++i) {
            float phase = p.time * (0.09F + 0.03F * i) + i * 2.1F;
            float orbit = 1.05F + 0.18F * i;
            float px = Mth.cos(phase) * orbit;
            float py = Mth.sin(phase) * orbit * 0.85F;
            float pz = -0.65F - 0.35F * Mth.sin(phase * 1.3F + i) - 0.25F * charge;
            float size = (0.16F + 0.07F * i) * (0.45F + 0.55F * charge);
            diamondGlow(c, pose, px, py, pz, size * 1.35F, size * 1.75F, size * 1.35F,
                    tone(0xF2CA70, 0.42F * (0.5F + 0.5F * charge)), p.time * 0.7F + i);
        }
        // 正面轻微彩虹折射/空间扭曲大弧环（低透明，不同颜色缓慢错位）
        if (charge > 0.18F) {
            float distortion = smoothstep(0.18F, 1.0F, charge);
            for (int k = 0; k < 2; ++k) {
                float radius = (1.72F + 0.24F * k) * wide;
                arcRingIridescent(c, pose, 0.0F, 0.0F, -0.45F - 0.2F * k, radius, radius + 0.05F, 30,
                        p.time * (0.035F + 0.018F * k) * (k == 0 ? 1.0F : -1.0F), 0.0F, TAU,
                        0.16F * distortion, p.time * 0.05F + k * 0.41F, 0.72F);
            }
        }
    }

    private static float openFactor(Params p) {
        return Mth.clamp(p.charge, 0.0F, 1.0F);
    }

    private static void drawRecoveryEyeFragments(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float t = p.recover;
        // 外环几何向外扩散并淡出，黑核收束
        for (int i = 0; i < 12; ++i) {
            float angle = TAU * (i / 12.0F) + hash(i, 31) * 0.8F + p.time * 0.06F * (i % 2 == 0 ? 1.0F : -1.0F);
            float radius = 0.55F + 1.55F * t + 0.25F * hash(i, 33) * t;
            float size = (0.11F + 0.07F * hash(i, 37)) * (1.0F - t * 0.65F);
            float px = Mth.cos(angle) * radius;
            float py = Mth.sin(angle) * radius * 0.82F;
            float pz = -0.10F - 0.5F * t * hash(i, 41);
            int rgb = (i % 3 == 0) ? 0xE8BE66 : iridescent(p.time * 0.05F + i * 0.137F);
            int col = withAlpha(rgb, 0.58F * (1.0F - t) * (1.0F - t));
            diamondGlow(c, pose, px, py, pz, size, size * 1.5F, size, col, angle);
        }
        // 收束内环
        arcRing(c, pose, 0.0F, 0.0F, -0.05F, 0.85F * (1.0F - 0.35F * t), 0.92F * (1.0F - 0.35F * t), 32,
                p.time * 0.08F, 0.0F, TAU, tone(0xD9AE52, 0.45F * (1.0F - t)), 0.2F, 0.8F, 4);
    }

    private static void drawBodyEnergy(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float alpha;
        if (p.state == BullEyeState.EYE_OPEN) {
            float t = Mth.clamp(p.ticks / SeraphimStats.BULL_EYE_EYE_OPEN_TICKS, 0.0F, 1.0F);
            alpha = Mth.sin(t * (float) Math.PI) * 0.22F;
        } else {
            alpha = 0.20F * (1.0F - Mth.clamp(p.ticks / 14.0F, 0.0F, 1.0F));
        }
        if (alpha <= 0.01F) {
            return;
        }
        for (int k = 0; k < 2; ++k) {
            float y = 2.35F + 1.05F * k + 0.12F * Mth.sin(p.time * 0.4F + k);
            float radius = 2.55F + 0.28F * k;
            for (int i = 0; i < 36; ++i) {
                float a0 = TAU * (i / 36.0F) + p.time * 0.04F * (k == 0 ? 1.0F : -1.0F);
                float a1 = TAU * ((i + 1) / 36.0F) + p.time * 0.04F * (k == 0 ? 1.0F : -1.0F);
                float wobble = 0.08F * Mth.sin(p.time * 0.2F + i * 0.7F + k);
                float inner = radius - 0.045F;
                float outer = radius + 0.045F + wobble;
                int col = withAlpha(iridescent(p.time * 0.05F + i * 0.055F + k * 0.3F), alpha);
                tri(c, pose, Mth.cos(a0) * inner, y, Mth.sin(a0) * inner,
                        Mth.cos(a0) * outer, y + wobble * 0.4F, Mth.sin(a0) * outer,
                        Mth.cos(a1) * outer, y + wobble * 0.4F, Mth.sin(a1) * outer, col);
                tri(c, pose, Mth.cos(a0) * inner, y, Mth.sin(a0) * inner,
                        Mth.cos(a1) * outer, y + wobble * 0.4F, Mth.sin(a1) * outer,
                        Mth.cos(a1) * inner, y, Mth.sin(a1) * inner, modulate(col, 0.8F));
            }
        }
    }

    private static void drawBeamGlow(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float len = p.beamLen;
        if (len <= 0.05F) {
            return;
        }
        float alphaMul = p.beamAlpha;
        // 第二层：表面动态虹彩折射带（多条不规则、不同速度、不同宽度，交织而非简单彩虹渐变）
        int axial = 22;
        int angular = 10;
        int bands = 4;
        float[] speeds = {0.42F, -0.27F, 0.21F, 0.56F};
        float[] offsets = {0.0F, 0.37F, 0.71F, 0.19F};
        for (int bandIndex = 0; bandIndex < bands; ++bandIndex) {
            float speed = speeds[bandIndex];
            float offset = offsets[bandIndex];
            for (int i = 0; i < axial; ++i) {
                float s0 = i / (float) axial;
                float s1 = (i + 1) / (float) axial;
                float z0 = -0.12F - len * s0;
                float z1 = -0.12F - len * s1;
                for (int j = 0; j < angular; ++j) {
                    float jitter = hash(i * 31 + j, bandIndex * 7 + 3);
                    float flow = len * s0 * 0.11F + p.time * speed * 0.085F + offset
                            + Mth.sin(j * 1.63F + bandIndex * 2.1F + i * 0.41F) * 0.16F + jitter * 0.12F;
                    float bandVal = fract(flow);
                    float width = 0.18F + 0.14F * hash(i * 17 + j * 5, bandIndex + 11);
                    if (bandVal >= width) {
                        continue;
                    }
                    float radius = 0.86F + 0.10F * hash(i * 13 + j, bandIndex + 19);
                    float a0 = TAU * (j / (float) angular) + p.time * (bandIndex % 2 == 0 ? 0.012F : -0.015F) * (1 + bandIndex);
                    float a1 = TAU * ((j + 1) / (float) angular) + p.time * (bandIndex % 2 == 0 ? 0.012F : -0.015F) * (1 + bandIndex);
                    // 每个四边形沿径向略错位形成凸起菱面，增加体积与折射感
                    float rOuter = radius + 0.085F + 0.03F * Mth.sin(p.time * 0.6F + i * 0.9F + j);
                    float hue = s0 * 0.37F + p.time * 0.045F + bandIndex * 0.23F + j * 0.061F;
                    int rgb = iridescent(hue);
                    float edgeFade = 1.0F - 0.55F * Math.abs(bandVal / width * 2.0F - 1.0F);
                    int col = withAlpha(rgb, (0.26F + 0.20F * jitter) * edgeFade * alphaMul);
                    float x0 = Mth.cos(a0);
                    float y0 = Mth.sin(a0);
                    float x1 = Mth.cos(a1);
                    float y1 = Mth.sin(a1);
                    tri(c, pose, x0 * radius, y0 * radius, z0, x1 * radius, y1 * radius, z1,
                            x1 * rOuter, y1 * rOuter, z1, col);
                    tri(c, pose, x0 * radius, y0 * radius, z0, x1 * rOuter, y1 * rOuter, z1,
                            x0 * rOuter, y0 * rOuter, z0, modulate(col, 0.78F));
                }
            }
        }
        // 第三层：外围黑金太空切面（固定 36 个，缓慢旋转、周期性显现/消散）
        int sliceCount = 12;
        int facetsPerSlice = 3;
        for (int slice = 0; slice < sliceCount; ++slice) {
            float s = (slice + 0.5F) / sliceCount;
            float zCenter = -0.35F - len * s;
            float sliceHalf = Math.min(0.42F, len / sliceCount * 0.42F);
            float spinDir = (slice % 2 == 0) ? 1.0F : -1.0F;
            for (int f = 0; f < facetsPerSlice; ++f) {
                int k = slice * facetsPerSlice + f;
                float cyclePhase = fract(p.time * 0.055F + hash(k, 51));
                float appear = Mth.sin(cyclePhase * (float) Math.PI);
                if (appear < 0.12F) {
                    continue;
                }
                float angle = timeAngle(k) + p.time * 0.045F * spinDir * (0.7F + 0.5F * hash(slice, 53));
                float span = 0.28F + 0.38F * hash(k, 57);
                float radius = 1.12F + 0.20F * hash(k, 59);
                float a0 = angle;
                float a1 = angle + span;
                float twist = 0.16F * (hash(k, 61) - 0.5F);
                float x0 = Mth.cos(a0);
                float y0 = Mth.sin(a0);
                float x1 = Mth.cos(a1);
                float y1 = Mth.sin(a1);
                int gold = (k % 4 == 0) ? 0xF0C466 : 0xB48633;
                int col = withAlpha(gold, (0.16F + 0.24F * appear) * alphaMul * (0.65F + 0.35F * hash(k, 63)));
                tri(c, pose, x0 * radius, y0 * radius, zCenter - sliceHalf,
                        x1 * radius, y1 * radius, zCenter - sliceHalf,
                        x1 * (radius + 0.06F), y1 * (radius + 0.06F), zCenter + sliceHalf + twist, col);
                tri(c, pose, x0 * radius, y0 * radius, zCenter - sliceHalf,
                        x1 * (radius + 0.06F), y1 * (radius + 0.06F), zCenter + sliceHalf + twist,
                        x0 * (radius + 0.06F), y0 * (radius + 0.06F), zCenter + sliceHalf - twist,
                        modulate(col, 0.72F));
            }
        }
        // 第四层：最外沿细彩色流动高光边（宽度窄、亮度克制，不盖过黑核）
        int edgeSegments = 18;
        for (int i = 0; i < edgeSegments; ++i) {
            float s0 = i / (float) edgeSegments;
            float s1 = (i + 1) / (float) edgeSegments;
            float z0 = -0.12F - len * s0;
            float z1 = -0.12F - len * s1;
            float radius = 1.43F + 0.03F * Mth.sin(p.time * 0.4F + i * 0.8F);
            float spin = p.time * 0.02F;
            float a0 = spin;
            float a1 = spin + 0.11F + 0.04F * Mth.sin(i * 1.3F + p.time * 0.25F);
            float x0 = Mth.cos(a0);
            float y0 = Mth.sin(a0);
            float x1 = Mth.cos(a1);
            float y1 = Mth.sin(a1);
            int col = withAlpha(iridescent(p.time * 0.07F + s0 * 1.4F), 0.26F * alphaMul);
            tri(c, pose, x0 * radius, y0 * radius, z0, x1 * radius, y1 * radius, z0,
                    x1 * radius, y1 * radius, z1, col);
            tri(c, pose, x0 * radius, y0 * radius, z0, x1 * radius, y1 * radius, z1,
                    x0 * radius, y0 * radius, z1, modulate(col, 0.72F));
        }
        // 命中点虹彩扩张环与飞散碎片
        if (p.state == BullEyeState.FIRING) {
            drawHitGlow(c, pose, 0.0F, 0.0F, -len, 1.0F, p.time, p, 0);
            if (p.visualHits != null) {
                for (int i = 0; i < p.visualHits.size(); ++i) {
                    drawHitGlow(c, pose, 0.0F, 0.0F, -p.visualHits.get(i), 0.62F, p.time, p, i + 1);
                }
            }
        }
        // 收束阶段：光束表面碎片向四周飞散
        if (p.state == BullEyeState.RECOVERY && p.recover > 0.05F) {
            drawRecoveryBeamFragments(c, pose, p);
        }
    }

    private static float timeAngle(int k) {
        return hash(k, 67) * TAU;
    }

    private static void drawHitGlow(VertexConsumer c, PoseStack.Pose pose, float x, float y, float z,
                                    float scale, float time, Params p, int salt) {
        float cycle = fract(time * 0.55F + hash(salt, 13) * 0.97F);
        float expand = scale * (0.55F + 1.85F * cycle);
        float fade = (1.0F - cycle);
        // 扩张虹彩环
        int ringCol = withAlpha(iridescent(time * 0.09F + salt * 0.31F), 0.52F * fade * fade);
        arcRing(c, pose, x, y, z + 0.03F, expand, expand + 0.085F * scale, 22, time * 0.35F,
                0.0F, TAU, ringCol, 0.0F, 1.0F, salt);
        // 向外飞散虹彩碎片
        int fragments = 10;
        for (int i = 0; i < fragments; ++i) {
            float angle = TAU * (i / (float) fragments) + hash(i, salt * 5 + 71) * 0.7F + time * 0.12F;
            float dist = expand * (0.55F + 0.75F * hash(i, salt * 3 + 73));
            float size = scale * (0.12F + 0.09F * hash(i, salt + 79)) * (1.0F - cycle * 0.55F);
            float px = x + Mth.cos(angle) * dist;
            float py = y + Mth.sin(angle) * dist;
            float pz = z + 0.08F + 0.55F * cycle * (0.3F + 0.7F * hash(i, salt + 83));
            int rgb = (i % 4 == 0) ? 0xE8BE66 : iridescent(time * 0.07F + i * 0.19F + salt * 0.17F);
            int col = withAlpha(rgb, (0.55F + 0.25F * hash(i, salt + 89)) * fade * fade);
            diamondGlow(c, pose, px, py, pz, size, size * 1.7F, size * 0.7F, col, angle + time * 0.4F);
            // 少量黑色/深金空间碎片提升命中体积
            if (i % 3 == 1) {
                diamondGlow(c, pose, px - Mth.cos(angle) * 0.14F * scale, py - Mth.sin(angle) * 0.14F * scale,
                        pz - 0.05F, size * 1.25F, size * 1.5F, size, tone(0x8C621F, 0.42F * fade), angle);
            }
        }
    }

    private static void drawRecoveryBeamFragments(VertexConsumer c, PoseStack.Pose pose, Params p) {
        float t = p.recover;
        float fade = (1.0F - t) * (1.0F - t);
        int count = 18;
        for (int i = 0; i < count; ++i) {
            float along = hash(i, 97);
            float z = -0.2F - along * Math.max(1.0F, p.beamLen + (float) SeraphimStats.BULL_EYE_BEAM_RANGE * 0.35F * t);
            float angle = hash(i, 101) * TAU + t * (1.6F + hash(i, 103) * 2.2F) * (i % 2 == 0 ? 1.0F : -1.0F);
            float radius = 0.5F + t * (1.5F + 1.2F * hash(i, 107));
            float size = (0.09F + 0.08F * hash(i, 109)) * (1.0F - 0.55F * t);
            float px = Mth.cos(angle) * radius;
            float py = Mth.sin(angle) * radius;
            int rgb = (i % 3 == 0) ? 0xD8AA4C : iridescent(p.time * 0.06F + along * 1.3F + i * 0.11F);
            int col = withAlpha(rgb, 0.55F * fade * (0.5F + 0.5F * hash(i, 113)));
            diamondGlow(c, pose, px, py, z, size, size * 1.6F, size, col, angle + p.time * 0.3F);
        }
    }

    // ===== 视觉命中点（仅客户端表现，不参与伤害判定） =====
    private static List<Float> collectVisualHits(RenderInput in, float beamLen, boolean beamVisible) {
        if (!beamVisible || beamLen <= 0.2F) {
            return null;
        }
        Vec3 origin = eyeWorldOriginVisual(in);
        Vec3 dir = Vec3.directionFromRotation(in.pitch, in.yaw);
        Vec3 end = origin.add(dir.scale(beamLen));
        AABB area = new AABB(origin, end).inflate(2.4D);
        List<LivingEntity> candidates = in.entity.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != in.entity && e.isAlive()
                        && (in.casterUuid == null || !e.getUUID().equals(in.casterUuid))
                        && (in.playerSource || (!(e instanceof SeraphimEntity)
                        && !(e instanceof SeraphimPhase3Entity))));
        List<Float> hits = null;
        for (LivingEntity candidate : candidates) {
            Vec3 center = candidate.getBoundingBox().getCenter();
            Vec3 rel = center.subtract(origin);
            double t = rel.dot(dir);
            if (t < 0.2D || t > beamLen) {
                continue;
            }
            Vec3 closest = origin.add(dir.scale(t));
            double radius = Math.max(candidate.getBbWidth(), candidate.getBbHeight()) * 0.5D
                    + SeraphimStats.BULL_EYE_BEAM_HALF_WIDTH * 0.8D;
            if (closest.distanceToSqr(center) > radius * radius) {
                continue;
            }
            if (hits == null) {
                hits = new ArrayList<>(4);
            }
            if (hits.size() < 4) {
                hits.add((float) t);
            }
        }
        return hits;
    }

    private static Vec3 eyeWorldOriginVisual(RenderInput in) {
        Vec3 pos = in.visualPosition;
        double lx = in.eyeLocalX;
        double ly = in.eyeLocalY;
        double lz = in.eyeLocalZ;
        double pitchRad = Math.toRadians(-in.pitch);
        double cosX = Math.cos(pitchRad);
        double sinX = Math.sin(pitchRad);
        double y1 = ly * cosX - lz * sinX;
        double z1 = ly * sinX + lz * cosX;
        double angleY = Math.PI - Math.toRadians(in.yaw);
        double cosY = Math.cos(angleY);
        double sinY = Math.sin(angleY);
        double x2 = lx * cosY + z1 * sinY;
        double z2 = -lx * sinY + z1 * cosY;
        return new Vec3(pos.x + x2, pos.y + y1, pos.z + z2);
    }

    // ===== 几何辅助 =====
    private static void fillQuad(VertexConsumer c, PoseStack.Pose pose,
                                 float x1, float y1, float z1, float x2, float y2, float z2,
                                 float x3, float y3, float z3, float x4, float y4, float z4, int color) {
        c.addVertex(pose, x1, y1, z1).setColor(color);
        c.addVertex(pose, x2, y2, z2).setColor(color);
        c.addVertex(pose, x3, y3, z3).setColor(color);
        c.addVertex(pose, x4, y4, z4).setColor(color);
    }

    private static void tri(VertexConsumer c, PoseStack.Pose pose,
                            float x1, float y1, float z1, float x2, float y2, float z2,
                            float x3, float y3, float z3, int color) {
        c.addVertex(pose, x1, y1, z1).setColor(color);
        c.addVertex(pose, x2, y2, z2).setColor(color);
        c.addVertex(pose, x3, y3, z3).setColor(color);
    }

    private static void filledEllipseQuads(VertexConsumer c, PoseStack.Pose pose,
                                           float cx, float cy, float cz, float rx, float ry,
                                           int bands, int color) {
        if (rx <= 0.0005F || ry <= 0.0005F) {
            return;
        }
        for (int j = 0; j < bands; ++j) {
            float t0 = -1.0F + 2.0F * (j / (float) bands);
            float t1 = -1.0F + 2.0F * ((j + 1) / (float) bands);
            float y0 = cy + ry * t0;
            float y1 = cy + ry * t1;
            float w0 = rx * Mth.sqrt(Math.max(0.0F, 1.0F - t0 * t0));
            float w1 = rx * Mth.sqrt(Math.max(0.0F, 1.0F - t1 * t1));
            fillQuad(c, pose, cx - w0, y0, cz, cx + w0, y0, cz, cx + w1, y1, cz, cx - w1, y1, cz, color);
        }
    }

    private static void blackDiamond(VertexConsumer c, PoseStack.Pose pose,
                                     float cx, float cy, float cz, float rx, float ry, float rz, float rot) {
        float cos = Mth.cos(rot);
        float sin = Mth.sin(rot);
        float xp = cx + rx * cos;
        float xm = cx - rx * cos;
        float yp = cy + ry;
        float ym = cy - ry;
        float zp = cz + rz * sin;
        float zm = cz - rz * sin;
        int bright = PURE_BLACK;
        int shade = DARK_FACET;
        triAsQuadBlack(c, pose, cx, yp, cz, xp, cy, cz, cx, cy, zp, bright);
        triAsQuadBlack(c, pose, cx, yp, cz, cx, cy, zp, xm, cy, cz, bright);
        triAsQuadBlack(c, pose, cx, yp, cz, xm, cy, cz, cx, cy, zm, shade);
        triAsQuadBlack(c, pose, cx, yp, cz, cx, cy, zm, xp, cy, cz, shade);
        triAsQuadBlack(c, pose, cx, ym, cz, cx, cy, zp, xp, cy, cz, shade);
        triAsQuadBlack(c, pose, cx, ym, cz, xm, cy, cz, cx, cy, zp, shade);
        triAsQuadBlack(c, pose, cx, ym, cz, cx, cy, zm, xm, cy, cz, shade);
        triAsQuadBlack(c, pose, cx, ym, cz, xp, cy, cz, cx, cy, zm, bright);
    }

    // QUADS 顶点格式下用退化四边形等价绘制黑色三角面
    private static void triAsQuadBlack(VertexConsumer c, PoseStack.Pose pose,
                                       float x1, float y1, float z1, float x2, float y2, float z2,
                                       float x3, float y3, float z3, int color) {
        c.addVertex(pose, x1, y1, z1).setColor(color);
        c.addVertex(pose, x2, y2, z2).setColor(color);
        c.addVertex(pose, x3, y3, z3).setColor(color);
        c.addVertex(pose, x3, y3, z3).setColor(color);
    }

    private static void blackStarQuads(VertexConsumer c, PoseStack.Pose pose,
                                       float cx, float cy, float cz, float rOuter, float rInner,
                                       int points, float rot, int color) {
        for (int i = 0; i < points; ++i) {
            float a0 = rot + TAU * (i / (float) points);
            float a1 = rot + TAU * ((i + 0.5F) / (float) points);
            float a2 = rot + TAU * ((i + 1.0F) / (float) points);
            triAsQuadBlack(c, pose, cx, cy, cz,
                    cx + Mth.cos(a0) * rOuter, cy + Mth.sin(a0) * rOuter, cz,
                    cx + Mth.cos(a1) * rInner, cy + Mth.sin(a1) * rInner, cz, color);
            triAsQuadBlack(c, pose, cx, cy, cz,
                    cx + Mth.cos(a1) * rInner, cy + Mth.sin(a1) * rInner, cz,
                    cx + Mth.cos(a2) * rOuter, cy + Mth.sin(a2) * rOuter, cz, modulate(color, 0.7F));
        }
    }

    private static void diamondGlow(VertexConsumer c, PoseStack.Pose pose,
                                    float cx, float cy, float cz, float rx, float ry, float rz,
                                    int color, float rot) {
        float cos = Mth.cos(rot);
        float sin = Mth.sin(rot);
        float xp = cx + rx * cos;
        float xm = cx - rx * cos;
        float yp = cy + ry;
        float ym = cy - ry;
        float zp = cz + rz * sin;
        float zm = cz - rz * sin;
        tri(c, pose, cx, yp, cz, xp, cy, cz, cx, cy, zp, color);
        tri(c, pose, cx, yp, cz, cx, cy, zp, xm, cy, cz, modulate(color, 0.9F));
        tri(c, pose, cx, yp, cz, xm, cy, cz, cx, cy, zm, modulate(color, 0.7F));
        tri(c, pose, cx, yp, cz, cx, cy, zm, xp, cy, cz, modulate(color, 0.78F));
        tri(c, pose, cx, ym, cz, cx, cy, zp, xp, cy, cz, modulate(color, 0.7F));
        tri(c, pose, cx, ym, cz, xm, cy, cz, cx, cy, zp, modulate(color, 0.62F));
        tri(c, pose, cx, ym, cz, cx, cy, zm, xm, cy, cz, modulate(color, 0.5F));
        tri(c, pose, cx, ym, cz, xp, cy, cz, cx, cy, zm, modulate(color, 0.56F));
    }

    // 固定颜色环：按分段加入旋转缺口与明暗变化
    private static void arcRing(VertexConsumer c, PoseStack.Pose pose,
                                float cx, float cy, float cz, float inner, float outer,
                                int segments, float rotation, float start, float sweep,
                                int color, float dashLow, float dashHigh, int salt) {
        for (int i = 0; i < segments; ++i) {
            float h = hash(i + salt * 31, salt + 17);
            float t = h;
            if (t > dashHigh) {
                continue;
            }
            float a0 = rotation + start + sweep * (i / (float) segments);
            float a1 = rotation + start + sweep * ((i + 1) / (float) segments);
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            int col = modulate(color, 0.65F + 0.35F * h);
            tri(c, pose, cx + c0 * inner, cy + s0 * inner, cz, cx + c0 * outer, cy + s0 * outer, cz,
                    cx + c1 * outer, cy + s1 * outer, cz, col);
            tri(c, pose, cx + c0 * inner, cy + s0 * inner, cz, cx + c1 * outer, cy + s1 * outer, cz,
                    cx + c1 * inner, cy + s1 * inner, cz, modulate(col, 0.78F));
        }
    }

    private static void arcRingIridescent(VertexConsumer c, PoseStack.Pose pose,
                                          float cx, float cy, float cz, float inner, float outer,
                                          int segments, float rotation, float start, float sweep,
                                          float alpha, float hueBase, float hueStep) {
        for (int i = 0; i < segments; ++i) {
            float a0 = rotation + start + sweep * (i / (float) segments);
            float a1 = rotation + start + sweep * ((i + 1) / (float) segments);
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);
            int col = withAlpha(iridescent(hueBase + i * hueStep), alpha * (0.55F + 0.45F * hash(i, 131)));
            tri(c, pose, cx + c0 * inner, cy + s0 * inner, cz, cx + c0 * outer, cy + s0 * outer, cz,
                    cx + c1 * outer, cy + s1 * outer, cz, col);
            tri(c, pose, cx + c0 * inner, cy + s0 * inner, cz, cx + c1 * outer, cy + s1 * outer, cz,
                    cx + c1 * inner, cy + s1 * inner, cz, modulate(col, 0.76F));
        }
    }

    private static int iridescent(float hue) {
        float wrapped = hue - Mth.floor(hue);
        float scaled = wrapped * IRIDESCENT.length;
        int idx = (int) scaled;
        float f = scaled - idx;
        int c0 = IRIDESCENT[idx % IRIDESCENT.length];
        int c1 = IRIDESCENT[(idx + 1) % IRIDESCENT.length];
        int r = Mth.lerpInt(f, (c0 >> 16) & 0xFF, (c1 >> 16) & 0xFF);
        int g = Mth.lerpInt(f, (c0 >> 8) & 0xFF, (c1 >> 8) & 0xFF);
        int b = Mth.lerpInt(f, c0 & 0xFF, c1 & 0xFF);
        return (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int tone(int rgb, float alpha) {
        return withAlpha(rgb, alpha);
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

    private static float fract(float value) {
        return value - Mth.floor(value);
    }

    private static float hash(int index, int salt) {
        float value = Mth.sin(index * 12.9898F + salt * 78.233F) * 43758.5453F;
        return value - Mth.floor(value);
    }
}
