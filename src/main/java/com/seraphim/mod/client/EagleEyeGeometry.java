package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.EagleEyeLayout;
import com.seraphim.mod.entity.EagleEyeVisualSource;
import com.seraphim.mod.entity.PlayerEagleEyeCastEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// 「鹰首·万目天视」纯代码几何渲染（无模型/贴图）：36 只立体眼睛、几何光环、鹰头原眼发光、
// 三环逐环显现/收束以及暗金圣光射线。所有坐标位于第三阶段模型局部空间，由鹰头骨骼 head_right 的捕获矩阵定位
final class EagleEyeGeometry {
    private static final int DARK_GOLD = 0xFFB07A24;
    private static final int DEEP_GOLD = 0xFF76501A;
    private static final int SHADOW_GOLD = 0xFF3C2810;
    private static final int BRIGHT_GOLD = 0xFFFFC65A;
    private static final int WHITE_GOLD = 0xFFFFF2CC;
    private static final int IVORY_LIGHT = 0xFFFFFCF0;
    private static final int IVORY = 0xFFFFF3D6;
    private static final int IVORY_SHADE = 0xFFE6D0A0;
    private static final int PUPIL_BLACK = 0xFF050403;
    private static final int GOLD_EDGE = 0xFFFFDD88;

    private static final Map<Integer, EyeVisualState> STATES = new HashMap<>();
    private static final float[] PUPIL_SCRATCH = new float[2];

    private static final class EyeVisualState {
        final ResourceKey<Level> dimension;
        final EagleEyeLayout.EyeGaze[] decodedGaze = new EagleEyeLayout.EyeGaze[EagleEyeLayout.TOTAL_EYES];
        final float[] liveYaw = new float[EagleEyeLayout.TOTAL_EYES];
        final float[] livePitch = new float[EagleEyeLayout.TOTAL_EYES];
        final int[] mode = new int[EagleEyeLayout.TOTAL_EYES];
        final float[] targetYaw = new float[EagleEyeLayout.TOTAL_EYES];
        final float[] targetPitch = new float[EagleEyeLayout.TOTAL_EYES];
        final int[] targetMode = new int[EagleEyeLayout.TOTAL_EYES];
        String lastGazeString = "\u0000";
        String lastRaysString = "\u0000";
        List<EagleEyeLayout.RayVisual> rays = List.of();
        float lastUpdateTime;
        long lastSeenGameTime;
        long seed;
        boolean initialized;

        EyeVisualState(int entityId, ResourceKey<Level> dimension) {
            this.dimension = dimension;
            this.seed = entityId * 7919L + 17L;
            for (int i = 0; i < EagleEyeLayout.TOTAL_EYES; ++i) {
                this.decodedGaze[i] = new EagleEyeLayout.EyeGaze();
            }
        }
    }

    private EagleEyeGeometry() {}

    static void render(EagleEyeVisualSource entity, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource) {
        int syncedTicks = entity.getEagleEyeSkillTicks();
        long gameTime = entity.level().getGameTime();
        pruneStates(entity, gameTime);
        if (syncedTicks <= 0) {
            // 技能结束/打断后立即丢弃该实体的临时瞳孔状态，避免旧锁定残留到下一次释放
            STATES.remove(entity.getId());
            return;
        }
        EyeVisualState state = updateState(entity, partialTick, gameTime);
        float ticks = syncedTicks + partialTick;
        PoseStack.Pose pose = poseStack.last();
        boolean playerEyes = entity instanceof PlayerEagleEyeCastEntity;

        // 深度预写：先写完 dragonRaysDepth 的全部顶点，再获取 dragonRays 颜色缓冲，避免共享 BufferSource 被提前 endBatch
        VertexConsumer depthConsumer = bufferSource.getBuffer(RenderType.dragonRaysDepth());
        renderScene(state, ticks, pose, depthConsumer, true, null, null, null, playerEyes);

        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f inverse = new Matrix4f(pose.pose()).invert();
        Vector3f cameraLocal = inverse.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        VertexConsumer colorConsumer = bufferSource.getBuffer(RenderType.dragonRays());
        renderScene(state, ticks, pose, colorConsumer, false, camera, inverse, cameraLocal, playerEyes);
    }

    private static void pruneStates(EagleEyeVisualSource entity, long gameTime) {
        if ((gameTime & 63L) != 0L && STATES.size() <= 32) {
            return;
        }
        ResourceKey<Level> dimension = entity.level().dimension();
        Iterator<Map.Entry<Integer, EyeVisualState>> iterator = STATES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, EyeVisualState> entry = iterator.next();
            EyeVisualState state = entry.getValue();
            if (entry.getKey() != entity.getId()
                    && (!state.dimension.equals(dimension) || gameTime - state.lastSeenGameTime > 100L)) {
                iterator.remove();
            }
        }
    }

    private static EyeVisualState updateState(EagleEyeVisualSource entity, float partialTick, long gameTime) {
        int id = entity.getId();
        ResourceKey<Level> dimension = entity.level().dimension();
        EyeVisualState state = STATES.get(id);
        if (state == null || !state.dimension.equals(dimension)) {
            state = new EyeVisualState(id, dimension);
            STATES.put(id, state);
        }
        state.lastSeenGameTime = gameTime;
        float now = gameTime + partialTick;
        float dt = state.initialized ? Mth.clamp(now - state.lastUpdateTime, 0.0F, 2.5F) : 0.0F;
        state.lastUpdateTime = now;
        state.initialized = true;

        String gazeString = entity.getEagleEyeGaze();
        if (!gazeString.equals(state.lastGazeString)) {
            state.lastGazeString = gazeString;
            EagleEyeLayout.decodeGaze(gazeString, state.decodedGaze);
            for (int eye = 0; eye < EagleEyeLayout.TOTAL_EYES; ++eye) {
                EagleEyeLayout.EyeGaze gaze = state.decodedGaze[eye];
                state.targetMode[eye] = gaze.mode;
                state.targetYaw[eye] = gaze.yaw;
                state.targetPitch[eye] = gaze.pitch;
            }
        }
        String raysString = entity.getEagleEyeRays();
        if (!raysString.equals(state.lastRaysString)) {
            state.lastRaysString = raysString;
            state.rays = EagleEyeLayout.decodeRays(raysString);
        }

        for (int eye = 0; eye < EagleEyeLayout.TOTAL_EYES; ++eye) {
            int targetMode = state.targetMode[eye];
            float scanYaw = scanYaw(eye, now, state.seed);
            float scanPitch = scanPitch(eye, now, state.seed);
            if (targetMode <= 0) {
                if (state.mode[eye] <= 0) {
                    state.liveYaw[eye] = scanYaw;
                    state.livePitch[eye] = scanPitch;
                } else {
                    float factor = dt <= 0.0F ? 0.0F : 1.0F - (float) Math.exp(-dt / 0.22F);
                    state.liveYaw[eye] = lerpAngle(state.liveYaw[eye], scanYaw, factor);
                    state.livePitch[eye] = state.livePitch[eye] + (scanPitch - state.livePitch[eye]) * factor;
                }
            } else {
                float tau = targetMode == 2 ? 0.095F : 0.15F;
                float factor = dt <= 0.0F ? 0.0F : 1.0F - (float) Math.exp(-dt / tau);
                state.liveYaw[eye] = lerpAngle(state.liveYaw[eye], state.targetYaw[eye], factor);
                state.livePitch[eye] = state.livePitch[eye]
                        + (state.targetPitch[eye] - state.livePitch[eye]) * factor;
            }
            state.mode[eye] = targetMode;
        }
        return state;
    }

    // 无目标时每只眼睛拥有独立相位与速度，缓慢扫视不同方向
    private static float scanYaw(int eye, float time, long seed) {
        float phase = eye * 2.399F + (seed % 997L) * 0.01F;
        float speed = 0.026F + (eye % 5) * 0.0035F;
        return (float) (Math.sin(time * speed + phase) * 56.0D
                + Math.sin(time * speed * 0.53D + phase * 1.7D) * 16.0D);
    }

    private static float scanPitch(int eye, float time, long seed) {
        float phase = eye * 1.73F + (seed % 613L) * 0.013F;
        float speed = 0.021F + (eye % 4) * 0.003F;
        return (float) (Math.sin(time * speed + phase * 1.3D) * 22.0D
                + Math.sin(time * speed * 0.61D + phase) * 7.0D);
    }

    private static float lerpAngle(float from, float to, float factor) {
        float delta = Mth.wrapDegrees(to - from);
        return from + delta * factor;
    }

    private static float revealFactor(int eye, float ticks) {
        int ring = EagleEyeLayout.EYE_RING[eye];
        int index = EagleEyeLayout.EYE_LOCAL_INDEX[eye];
        float start = SeraphimStats.EAGLE_EYE_RING_REVEAL_START[ring] + index * 0.55F;
        float duration = SeraphimStats.EAGLE_EYE_RING_REVEAL_DURATION[ring];
        float t = Mth.clamp((ticks - start) / duration, 0.0F, 1.0F);
        return 1.0F - (1.0F - t) * (1.0F - t);
    }

    private static float closeFactor(int eye, float ticks) {
        int ring = EagleEyeLayout.EYE_RING[eye];
        int index = EagleEyeLayout.EYE_LOCAL_INDEX[eye];
        float start = SeraphimStats.EAGLE_EYE_RING_CLOSE_START[ring] + index * 0.32F;
        float duration = SeraphimStats.EAGLE_EYE_RING_CLOSE_DURATION[ring];
        float t = Mth.clamp((ticks - start) / duration, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ============================================================
    // 场景总装
    // ============================================================
    private static void renderScene(EyeVisualState state, float ticks,
                                    PoseStack.Pose pose, VertexConsumer consumer, boolean depthOnly,
                                    Vec3 camera, Matrix4f inverse, Vector3f cameraLocal, boolean playerEyes) {
        if (!depthOnly) {
            emitHeadHalo(consumer, pose, ticks);
            emitOriginalEyeGlow(consumer, pose, ticks, playerEyes);
        }
        for (int eye = 0; eye < EagleEyeLayout.TOTAL_EYES; ++eye) {
            float reveal = revealFactor(eye, ticks);
            float close = closeFactor(eye, ticks);
            float alpha = reveal * (1.0F - close);
            if (alpha <= 0.01F) {
                continue;
            }
            float scale = (0.30F + 0.70F * reveal) * (1.0F - 0.72F * close);
            float radiusFactor = (0.55F + 0.45F * reveal) * (1.0F - 0.58F * close);
            float cx = EagleEyeLayout.WHEEL_CENTER_X
                    + (EagleEyeLayout.EYE_X[eye] - EagleEyeLayout.WHEEL_CENTER_X) * radiusFactor;
            float cy = EagleEyeLayout.WHEEL_CENTER_Y
                    + (EagleEyeLayout.EYE_Y[eye] - EagleEyeLayout.WHEEL_CENTER_Y) * radiusFactor;
            float cz = EagleEyeLayout.WHEEL_CENTER_Z
                    + (EagleEyeLayout.EYE_Z[eye] - EagleEyeLayout.WHEEL_CENTER_Z) * radiusFactor;
            computePupilOffset(eye, state.liveYaw[eye], state.livePitch[eye]);
            float px = PUPIL_SCRATCH[0];
            float py = PUPIL_SCRATCH[1];
            emitEyeBody(consumer, pose, eye, cx, cy, cz, scale, alpha, px, py,
                    state.mode[eye], ticks, depthOnly);
        }
        if (!depthOnly) {
            renderRays(consumer, pose, state, ticks, camera, inverse, cameraLocal);
        }
    }

    // 眼睛平面内的瞳孔偏移：不旋转整个眼球，只平移虹膜/瞳孔并限制在眼白范围内
    private static void computePupilOffset(int eye, float yawDegrees, float pitchDegrees) {
        Vec3 dir = EagleEyeLayout.directionFromGaze(yawDegrees, pitchDegrees);
        float dirRight = (float) (dir.x * EagleEyeLayout.RIGHT_X[eye] + dir.y * EagleEyeLayout.RIGHT_Y[eye]
                + dir.z * EagleEyeLayout.RIGHT_Z[eye]);
        float dirUp = (float) (dir.x * EagleEyeLayout.UP_X[eye] + dir.y * EagleEyeLayout.UP_Y[eye]
                + dir.z * EagleEyeLayout.UP_Z[eye]);
        float px = dirRight * EagleEyeLayout.PUPIL_MAX_SHIFT;
        float py = dirUp * EagleEyeLayout.PUPIL_MAX_SHIFT;
        float len = Mth.sqrt(px * px + py * py);
        if (len > EagleEyeLayout.PUPIL_MAX_SHIFT) {
            float k = EagleEyeLayout.PUPIL_MAX_SHIFT / len;
            px *= k;
            py *= k;
        }
        PUPIL_SCRATCH[0] = px;
        PUPIL_SCRATCH[1] = py;
    }

    // ============================================================
    // 单只眼睛几何：眼眶 + 眼白 + 多层虹膜 + 放射纹路 + 竖瞳 + 碎片
    // ============================================================
    private static void emitEyeBody(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                                    float cx, float cy, float cz, float scale, float alpha,
                                    float px, float py, int mode, float time, boolean depthOnly) {
        float a = depthOnly ? 1.0F : alpha;

        // 1) 暗金椭圆眼眶：有厚度的椭圆环带（前面 + 外侧面 + 内侧面）
        final int socketSegments = 12;
        for (int s = 0; s < socketSegments; ++s) {
            double t0 = Math.PI * 2.0D * s / socketSegments;
            double t1 = Math.PI * 2.0D * (s + 1) / socketSegments;
            float c0 = (float) Math.cos(t0);
            float s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1);
            float s1 = (float) Math.sin(t1);
            float ox0 = 0.315F * c0;
            float oy0 = 0.245F * s0;
            float ox1 = 0.315F * c1;
            float oy1 = 0.245F * s1;
            float ix0 = 0.238F * c0;
            float iy0 = 0.178F * s0;
            float ix1 = 0.238F * c1;
            float iy1 = 0.178F * s1;
            int frontColor = withAlpha((s & 1) == 0 ? DARK_GOLD : DEEP_GOLD, a * 0.95F);
            quadL(consumer, pose, eye, cx, cy, cz, scale,
                    ox0, oy0, -0.050F, ox1, oy1, -0.050F,
                    ix1, iy1, -0.050F, ix0, iy0, -0.050F, frontColor);
            int outerColor = withAlpha((s & 1) == 0 ? DEEP_GOLD : SHADOW_GOLD, a * 0.95F);
            quadL(consumer, pose, eye, cx, cy, cz, scale,
                    ox0, oy0, -0.050F, ox1, oy1, -0.050F,
                    ox1, oy1, 0.060F, ox0, oy0, 0.060F, outerColor);
            int innerColor = withAlpha(SHADOW_GOLD, a * 0.92F);
            quadL(consumer, pose, eye, cx, cy, cz, scale,
                    ix0, iy0, -0.050F, ix1, iy1, -0.050F,
                    ix1, iy1, 0.028F, ix0, iy0, 0.028F, innerColor);
        }

        // 2) 象牙白/淡金立体眼白弧面（前半球椭球壳）
        final int eyeballLongitudes = 12;
        final float[] latitudes = {0.0F, 0.46F, 0.92F, 1.36F};
        for (int band = 0; band < 3; ++band) {
            float lat0 = latitudes[band];
            float lat1 = latitudes[band + 1];
            float rad0 = Mth.cos(lat0);
            float rad1 = Mth.cos(lat1);
            float z0 = -EagleEyeLayout.EYE_DEPTH * Mth.sin(lat0);
            float z1 = -EagleEyeLayout.EYE_DEPTH * Mth.sin(lat1);
            int color = withAlpha(band == 0 ? IVORY_SHADE : (band == 1 ? IVORY : IVORY_LIGHT), a * 0.98F);
            for (int lon = 0; lon < eyeballLongitudes; ++lon) {
                double a0 = Math.PI * 2.0D * lon / eyeballLongitudes;
                double a1 = Math.PI * 2.0D * (lon + 1) / eyeballLongitudes;
                float c0 = (float) Math.cos(a0);
                float s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1);
                float s1 = (float) Math.sin(a1);
                quadL(consumer, pose, eye, cx, cy, cz, scale,
                        EagleEyeLayout.EYE_RADIUS_X * rad0 * c0, EagleEyeLayout.EYE_RADIUS_Y * rad0 * s0, z0,
                        EagleEyeLayout.EYE_RADIUS_X * rad0 * c1, EagleEyeLayout.EYE_RADIUS_Y * rad0 * s1, z0,
                        EagleEyeLayout.EYE_RADIUS_X * rad1 * c1, EagleEyeLayout.EYE_RADIUS_Y * rad1 * s1, z1,
                        EagleEyeLayout.EYE_RADIUS_X * rad1 * c0, EagleEyeLayout.EYE_RADIUS_Y * rad1 * s0, z1,
                        color);
            }
        }

        // 3) 虹膜三层同心金色环带（整体随瞳孔偏移平移）
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1002F,
                0.088F, 0.110F, 16, BRIGHT_GOLD, DEEP_GOLD, a * 0.95F);
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1012F,
                0.066F, 0.088F, 16, DEEP_GOLD, BRIGHT_GOLD, a * 0.95F);
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1022F,
                0.044F, 0.066F, 14, DARK_GOLD, BRIGHT_GOLD, a * 0.95F);

        // 4) 虹膜放射状纹路
        final int spokes = 12;
        for (int k = 0; k < spokes; ++k) {
            double angle = Math.PI * 2.0D * k / spokes;
            double half = 0.060D;
            float r0 = 0.045F;
            float r1 = 0.108F;
            int color = withAlpha((k & 1) == 0 ? WHITE_GOLD : BRIGHT_GOLD,
                    a * ((k & 1) == 0 ? 0.56F : 0.36F));
            triL(consumer, pose, eye, cx, cy, cz, scale,
                    px + (float) (Math.cos(angle) * r0), py + (float) (Math.sin(angle) * r0), -0.1032F, color,
                    px + (float) (Math.cos(angle - half) * r1), py + (float) (Math.sin(angle - half) * r1), -0.1032F, color,
                    px + (float) (Math.cos(angle + half) * r1), py + (float) (Math.sin(angle + half) * r1), -0.1032F, color);
        }

        // 5) 瞳孔：金色边缘环 + 漆黑竖瞳 + 金色边缘细节 + 白金光高
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1045F,
                0.036F, 0.045F, 12, GOLD_EDGE, DEEP_GOLD, a * 0.90F);
        final int pupilSegments = 10;
        final float pupilRx = 0.019F;
        final float pupilRy = 0.056F;
        int pupilColor = withAlpha(PUPIL_BLACK, a * 0.98F);
        for (int s = 0; s < pupilSegments; ++s) {
            double t0 = Math.PI * 2.0D * s / pupilSegments;
            double t1 = Math.PI * 2.0D * (s + 1) / pupilSegments;
            triL(consumer, pose, eye, cx, cy, cz, scale,
                    px, py, -0.1060F, pupilColor,
                    px + pupilRx * (float) Math.cos(t0), py + pupilRy * (float) Math.sin(t0), -0.1060F, pupilColor,
                    px + pupilRx * (float) Math.cos(t1), py + pupilRy * (float) Math.sin(t1), -0.1060F, pupilColor);
        }
        int pupilEdgeColor = withAlpha(GOLD_EDGE, a * 0.78F);
        triL(consumer, pose, eye, cx, cy, cz, scale,
                px, py + pupilRy * 0.92F, -0.1066F, pupilEdgeColor,
                px - 0.007F, py + pupilRy * 0.42F, -0.1066F, pupilEdgeColor,
                px + 0.007F, py + pupilRy * 0.42F, -0.1066F, pupilEdgeColor);
        triL(consumer, pose, eye, cx, cy, cz, scale,
                px, py - pupilRy * 0.92F, -0.1066F, pupilEdgeColor,
                px - 0.007F, py - pupilRy * 0.42F, -0.1066F, pupilEdgeColor,
                px + 0.007F, py - pupilRy * 0.42F, -0.1066F, pupilEdgeColor);
        int highlightColor = withAlpha(WHITE_GOLD, a * 0.92F);
        triL(consumer, pose, eye, cx, cy, cz, scale,
                px - 0.009F, py + 0.036F, -0.1070F, highlightColor,
                px - 0.018F, py + 0.021F, -0.1070F, highlightColor,
                px, py + 0.021F, -0.1070F, highlightColor);
        triL(consumer, pose, eye, cx, cy, cz, scale,
                px - 0.009F, py + 0.006F, -0.1070F, highlightColor,
                px, py + 0.021F, -0.1070F, highlightColor,
                px - 0.018F, py + 0.021F, -0.1070F, highlightColor);

        // 6) 外围少量漂浮暗金/黑金几何碎片（每眼 2 枚，独立轨道与速度）
        float orbit = 0.045F + (eye % 3) * 0.012F;
        for (int frag = 0; frag < 2; ++frag) {
            double angle = time * orbit * ((frag & 1) == 0 ? 1.0D : -1.0D) + eye * 1.31D + frag * 2.094D;
            float radius = frag == 0 ? 0.335F : 0.395F;
            float fx = (float) (Math.cos(angle) * radius);
            float fy = (float) (Math.sin(angle) * radius * 0.78D);
            float fz = (float) (Math.sin(angle * 1.7D + eye) * 0.018D) + (frag - 0.5F) * 0.045F;
            float size = 0.042F + 0.010F * (eye % 3) + (frag == 1 ? 0.012F : 0.0F);
            emitOctaLocal(consumer, pose, eye, cx, cy, cz, scale, fx, fy, fz,
                    size * 0.70F, size, size * 0.60F,
                    withAlpha(frag == 1 ? DEEP_GOLD : SHADOW_GOLD, a * 0.94F),
                    withAlpha(BRIGHT_GOLD, a * 0.70F));
        }

        if (depthOnly) {
            return;
        }
        // 7) 发光层：虹膜外光晕、锁定高亮环、贴眼白内侧的淡金辉光
        float pulse = 0.82F + 0.18F * Mth.sin(time * 0.36F + eye * 1.7F);
        float boost = mode == 2 ? 1.30F : (mode == 1 ? 1.06F : 0.78F);
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.0982F,
                0.112F, 0.136F, 16, BRIGHT_GOLD, WHITE_GOLD, a * 0.24F * pulse * boost);
        annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1048F,
                0.046F, 0.055F, 12, WHITE_GOLD, GOLD_EDGE, a * 0.32F * pulse);
        if (mode == 2) {
            float lockPulse = 0.65F + 0.35F * Mth.sin(time * 0.55F + eye);
            annulusL(consumer, pose, eye, cx, cy, cz, scale, px, py, -0.1075F,
                    0.136F, 0.151F, 16, BRIGHT_GOLD, WHITE_GOLD, a * 0.38F * lockPulse);
        }
    }

    private static void annulusL(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                                 float cx, float cy, float cz, float scale,
                                 float centerX, float centerY, float z,
                                 float radiusInner, float radiusOuter, int segments,
                                 int colorEven, int colorOdd, float alpha) {
        int even = withAlpha(colorEven, alpha);
        int odd = withAlpha(colorOdd, alpha);
        for (int s = 0; s < segments; ++s) {
            double t0 = Math.PI * 2.0D * s / segments;
            double t1 = Math.PI * 2.0D * (s + 1) / segments;
            float c0 = (float) Math.cos(t0);
            float s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1);
            float s1 = (float) Math.sin(t1);
            int color = (s & 1) == 0 ? even : odd;
            quadL(consumer, pose, eye, cx, cy, cz, scale,
                    centerX + radiusInner * c0, centerY + radiusInner * s0, z,
                    centerX + radiusOuter * c0, centerY + radiusOuter * s0, z,
                    centerX + radiusOuter * c1, centerY + radiusOuter * s1, z,
                    centerX + radiusInner * c1, centerY + radiusInner * s1, z,
                    color);
        }
    }

    // 局部空间八面体（碎片/冲击/高亮）
    private static void emitOctaLocal(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                                      float cx, float cy, float cz, float scale,
                                      float fx, float fy, float fz,
                                      float sx, float sy, float sz, int bodyColor, int topColor) {
        float topX = fx;
        float topY = fy + sy;
        float topZ = fz;
        float bottomY = fy - sy;
        float rightX = fx + sx;
        float leftX = fx - sx;
        float frontZ = fz - sz;
        float backZ = fz + sz;
        triL(consumer, pose, eye, cx, cy, cz, scale, topX, topY, topZ, topColor, fx + sx, fy, fz, bodyColor, fx, fy, frontZ, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, topX, topY, topZ, topColor, fx, fy, frontZ, bodyColor, leftX, fy, fz, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, topX, topY, topZ, topColor, leftX, fy, fz, bodyColor, fx, fy, backZ, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, topX, topY, topZ, topColor, fx, fy, backZ, bodyColor, rightX, fy, fz, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, fx, bottomY, fz, bodyColor, rightX, fy, fz, bodyColor, fx, fy, frontZ, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, fx, bottomY, fz, bodyColor, fx, fy, frontZ, bodyColor, leftX, fy, fz, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, fx, bottomY, fz, bodyColor, leftX, fy, fz, bodyColor, fx, fy, backZ, bodyColor);
        triL(consumer, pose, eye, cx, cy, cz, scale, fx, bottomY, fz, bodyColor, fx, fy, backZ, bodyColor, rightX, fy, fz, bodyColor);
    }

    // ============================================================
    // 鹰头周围暗金几何光环
    // ============================================================
    private static void emitHeadHalo(VertexConsumer consumer, PoseStack.Pose pose, float ticks) {
        float fadeIn = Mth.clamp((ticks - 2.0F) / 20.0F, 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp((ticks - 112.0F) / 34.0F, 0.0F, 1.0F);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.01F) {
            return;
        }
        float centerX = EagleEyeLayout.WHEEL_CENTER_X;
        float centerY = EagleEyeLayout.WHEEL_CENTER_Y;
        // 内圈细环：贴近鹰头
        emitModelRing(consumer, pose, centerX, centerY, EagleEyeLayout.WHEEL_CENTER_Z + 0.60F,
                0.520F, 0.556F, 24, ticks * 0.012F, BRIGHT_GOLD, DARK_GOLD, alpha * 0.50F);
        // 外圈光环 + 12 道放射刻度
        emitModelRing(consumer, pose, centerX, centerY, EagleEyeLayout.WHEEL_CENTER_Z + 0.66F,
                1.100F, 1.142F, 36, -ticks * 0.008F, DARK_GOLD, BRIGHT_GOLD, alpha * 0.45F);
        int notchColor = withAlpha(BRIGHT_GOLD, alpha * 0.55F);
        int notchDark = withAlpha(SHADOW_GOLD, alpha * 0.55F);
        for (int i = 0; i < 12; ++i) {
            double angle = Math.PI * 2.0D * i / 12.0D - ticks * 0.008D;
            double half = 0.035D;
            float z = EagleEyeLayout.WHEEL_CENTER_Z + 0.67F;
            float x0 = centerX + (float) (Math.cos(angle - half) * 1.150D);
            float y0 = centerY + (float) (Math.sin(angle - half) * 1.150D);
            float x1 = centerX + (float) (Math.cos(angle + half) * 1.150D);
            float y1 = centerY + (float) (Math.sin(angle + half) * 1.150D);
            float x2 = centerX + (float) (Math.cos(angle) * 1.300D);
            float y2 = centerY + (float) (Math.sin(angle) * 1.300D);
            int color = (i & 1) == 0 ? notchColor : notchDark;
            triM(consumer, pose, x0, y0, z, color, x1, y1, z, color, x2, y2, z, color);
        }
    }

    private static void emitModelRing(VertexConsumer consumer, PoseStack.Pose pose,
                                      float centerX, float centerY, float z,
                                      float innerRadius, float outerRadius, int segments, float angleOffset,
                                      int colorEven, int colorOdd, float alpha) {
        int even = withAlpha(colorEven, alpha);
        int odd = withAlpha(colorOdd, alpha);
        for (int s = 0; s < segments; ++s) {
            double t0 = Math.PI * 2.0D * s / segments + angleOffset;
            double t1 = Math.PI * 2.0D * (s + 1) / segments + angleOffset;
            float c0 = (float) Math.cos(t0);
            float s0 = (float) Math.sin(t0);
            float c1 = (float) Math.cos(t1);
            float s1 = (float) Math.sin(t1);
            int color = (s & 1) == 0 ? even : odd;
            quadM(consumer, pose,
                    centerX + innerRadius * c0, centerY + innerRadius * s0, z, color,
                    centerX + outerRadius * c0, centerY + outerRadius * s0, z, color,
                    centerX + outerRadius * c1, centerY + outerRadius * s1, z, color,
                    centerX + innerRadius * c1, centerY + innerRadius * s1, z, color);
        }
    }

    // 鹰头原本双眼的短暂暗金/亮金发光（代码几何星芒，不改动原模型与贴图）；
    // 玩家施法时眼轮中心就是玩家眼睛，发光点需落在玩家脸部正前方而非鹰头模型坐标
    private static void emitOriginalEyeGlow(VertexConsumer consumer, PoseStack.Pose pose, float ticks, boolean playerEyes) {
        float fadeIn = Mth.clamp((ticks - 0.5F) / 8.0F, 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp((ticks - 108.0F) / 34.0F, 0.0F, 1.0F);
        float base = fadeIn * fadeOut;
        if (base <= 0.01F) {
            return;
        }
        float pulse = 0.65F + 0.35F * Mth.sin(ticks * 0.45F);
        float flash = 0.0F;
        for (int volleyTick : SeraphimStats.EAGLE_EYE_VOLLEY_TICKS) {
            float delta = ticks - volleyTick;
            if (delta > -1.5F && delta < 3.5F) {
                flash = Math.max(flash, 1.0F - Math.abs(delta - 0.5F) / 3.5F);
            }
        }
        float awaken = 1.0F - Mth.clamp(ticks / 24.0F, 0.0F, 1.0F);
        float intensity = base * (0.30F + 0.22F * pulse + 0.55F * awaken + 0.75F * flash);
        float radius = 0.085F + 0.030F * flash + 0.020F * pulse;
        for (int side = -1; side <= 1; side += 2) {
            float ex;
            float ey;
            float ez;
            if (playerEyes) {
                // 模型局部 -Z 为玩家正前方，头部前面位于 z=-0.25，发光点再前移一点避免被头部遮挡
                ex = EagleEyeLayout.WHEEL_CENTER_X + side * 0.12F;
                ey = EagleEyeLayout.WHEEL_CENTER_Y;
                ez = EagleEyeLayout.WHEEL_CENTER_Z - 0.29F;
            } else {
                ex = EagleEyeLayout.HEAD_CENTER_X + side * EagleEyeLayout.ORIGINAL_EYE_OFFSET_X;
                ey = EagleEyeLayout.ORIGINAL_EYE_Y;
                ez = EagleEyeLayout.ORIGINAL_EYE_Z;
            }
            emitModelStar(consumer, pose, ex, ey, ez, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F,
                    radius, withAlpha(WHITE_GOLD, intensity), withAlpha(BRIGHT_GOLD, intensity * 0.85F));
            emitModelOcta(consumer, pose, ex, ey, ez,
                    1.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F,
                    radius * 0.30F, radius * 0.42F, radius * 0.35F,
                    withAlpha(DARK_GOLD, intensity * 0.85F), withAlpha(BRIGHT_GOLD, intensity));
        }
    }

    // ============================================================
    // 万目齐射：暗金圣光射线（相机朝向光束 + 发射闪光 + 命中暗金冲击）
    // ============================================================
    private static void renderRays(VertexConsumer consumer, PoseStack.Pose pose, EyeVisualState state,
                                   float ticks, Vec3 camera, Matrix4f inverse, Vector3f cameraLocal) {
        if (state.rays.isEmpty() || camera == null || inverse == null || cameraLocal == null) {
            return;
        }
        for (EagleEyeLayout.RayVisual ray : state.rays) {
            float age = ticks - ray.startTick();
            if (age < 0.0F || age > SeraphimStats.EAGLE_EYE_RAY_VISUAL_TICKS) {
                continue;
            }
            int eye = Mth.clamp(ray.eyeIndex(), 0, EagleEyeLayout.TOTAL_EYES - 1);
            computePupilOffset(eye, state.liveYaw[eye], state.livePitch[eye]);
            float px = PUPIL_SCRATCH[0];
            float py = PUPIL_SCRATCH[1];
            float localZ = -0.110F;
            float startX = EagleEyeLayout.EYE_X[eye] + EagleEyeLayout.RIGHT_X[eye] * px
                    + EagleEyeLayout.UP_X[eye] * py + EagleEyeLayout.BACK_X[eye] * localZ;
            float startY = EagleEyeLayout.EYE_Y[eye] + EagleEyeLayout.RIGHT_Y[eye] * px
                    + EagleEyeLayout.UP_Y[eye] * py + EagleEyeLayout.BACK_Y[eye] * localZ;
            float startZ = EagleEyeLayout.EYE_Z[eye] + EagleEyeLayout.RIGHT_Z[eye] * px
                    + EagleEyeLayout.UP_Z[eye] * py + EagleEyeLayout.BACK_Z[eye] * localZ;

            Vector3f endCamRelative = new Vector3f(
                    (float) (ray.endX() - camera.x), (float) (ray.endY() - camera.y),
                    (float) (ray.endZ() - camera.z));
            Vector3f endLocal = inverse.transformPosition(endCamRelative);
            float endX = endLocal.x;
            float endY = endLocal.y;
            float endZ = endLocal.z;

            float dx = endX - startX;
            float dy = endY - startY;
            float dz = endZ - startZ;
            float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < 0.05F) {
                continue;
            }
            float dirX = dx / length;
            float dirY = dy / length;
            float dirZ = dz / length;

            // 相机朝向的侧向量，保证光束面片始终正对镜头
            float viewX = cameraLocal.x - startX;
            float viewY = cameraLocal.y - startY;
            float viewZ = cameraLocal.z - startZ;
            float sideX = dirY * viewZ - dirZ * viewY;
            float sideY = dirZ * viewX - dirX * viewZ;
            float sideZ = dirX * viewY - dirY * viewX;
            float sideLen = Mth.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
            if (sideLen < 1.0E-4F) {
                sideX = dirY;
                sideY = -dirX;
                sideZ = 0.0F;
                sideLen = Mth.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
                if (sideLen < 1.0E-4F) {
                    continue;
                }
            }
            sideX /= sideLen;
            sideY /= sideLen;
            sideZ /= sideLen;
            float perpX = dirY * sideZ - dirZ * sideY;
            float perpY = dirZ * sideX - dirX * sideZ;
            float perpZ = dirX * sideY - dirY * sideX;

            float life = Mth.clamp(1.0F - age / SeraphimStats.EAGLE_EYE_RAY_VISUAL_TICKS, 0.0F, 1.0F);
            float grow = Mth.clamp((age + 0.35F) / 1.05F, 0.0F, 1.0F);
            float beamAlpha = grow * (0.30F + 0.70F * life);
            float taper = 0.75F + 0.30F * Mth.clamp(age / (float) SeraphimStats.EAGLE_EYE_RAY_VISUAL_TICKS, 0.0F, 1.0F);

            // 外侧暗金轮廓 → 暗金主束 → 亮金中层 → 白金芯
            emitBeam(consumer, pose, startX, startY, startZ, endX, endY, endZ, sideX, sideY, sideZ,
                    0.115F, 0.145F * taper, withAlpha(SHADOW_GOLD, beamAlpha * 0.38F));
            emitBeam(consumer, pose, startX, startY, startZ, endX, endY, endZ, sideX, sideY, sideZ,
                    0.074F, 0.092F * taper, withAlpha(DARK_GOLD, beamAlpha * 0.82F));
            emitBeam(consumer, pose, startX, startY, startZ, endX, endY, endZ, sideX, sideY, sideZ,
                    0.042F, 0.054F * taper, withAlpha(BRIGHT_GOLD, beamAlpha * 0.92F));
            emitBeam(consumer, pose, startX, startY, startZ, endX, endY, endZ, sideX, sideY, sideZ,
                    0.016F, 0.022F * taper, withAlpha(WHITE_GOLD, beamAlpha * 0.96F));

            // 发射瞬间亮金闪光
            if (age < 2.2F) {
                float flash = Mth.clamp(1.0F - age / 2.2F, 0.0F, 1.0F);
                float radius = 0.10F + 0.22F * (age / 2.2F);
                emitModelStar(consumer, pose, startX, startY, startZ, sideX, sideY, sideZ, perpX, perpY, perpZ,
                        radius, withAlpha(WHITE_GOLD, flash * 0.95F), withAlpha(BRIGHT_GOLD, flash * 0.82F));
                emitModelOcta(consumer, pose, startX, startY, startZ, sideX, sideY, sideZ, perpX, perpY, perpZ,
                        dirX, dirY, dirZ, radius * 0.34F, radius * 0.42F, radius * 0.34F,
                        withAlpha(DARK_GOLD, flash * 0.72F), withAlpha(WHITE_GOLD, flash * 0.92F));
            }
            // 命中时小范围暗金冲击
            if (age < 3.4F) {
                float progress = Mth.clamp(age / 3.4F, 0.0F, 1.0F);
                float radius = 0.10F + 0.26F * progress;
                float alpha = (1.0F - progress) * (1.0F - progress);
                emitModelOcta(consumer, pose, endX, endY, endZ, sideX, sideY, sideZ, perpX, perpY, perpZ,
                        dirX, dirY, dirZ, radius * 0.85F, radius * 0.85F, radius * 1.05F,
                        withAlpha(DARK_GOLD, alpha * 0.82F), withAlpha(BRIGHT_GOLD, alpha * 0.88F));
                emitModelOcta(consumer, pose, endX, endY, endZ, sideX, sideY, sideZ, perpX, perpY, perpZ,
                        dirX, dirY, dirZ, radius * 0.42F, radius * 0.42F, radius * 0.55F,
                        withAlpha(BRIGHT_GOLD, alpha * 0.80F), withAlpha(WHITE_GOLD, alpha * 0.90F));
                emitModelStar(consumer, pose, endX, endY, endZ, sideX, sideY, sideZ, perpX, perpY, perpZ,
                        radius * 1.75F, withAlpha(BRIGHT_GOLD, alpha * 0.70F), withAlpha(DARK_GOLD, alpha * 0.62F));
            }
        }
    }

    private static void emitBeam(VertexConsumer consumer, PoseStack.Pose pose,
                                 float sx, float sy, float sz, float ex, float ey, float ez,
                                 float sideX, float sideY, float sideZ,
                                 float widthStart, float widthEnd, int color) {
        quadM(consumer, pose,
                sx + sideX * widthStart, sy + sideY * widthStart, sz + sideZ * widthStart, color,
                sx - sideX * widthStart, sy - sideY * widthStart, sz - sideZ * widthStart, color,
                ex - sideX * widthEnd, ey - sideY * widthEnd, ez - sideZ * widthEnd, color,
                ex + sideX * widthEnd, ey + sideY * widthEnd, ez + sideZ * widthEnd, color);
    }

    // 相机朝向的十字星芒
    private static void emitModelStar(VertexConsumer consumer, PoseStack.Pose pose,
                                      float x, float y, float z,
                                      float a1x, float a1y, float a1z, float a2x, float a2y, float a2z,
                                      float radius, int colorLong, int colorShort) {
        float shortAxis = radius * 0.24F;
        // 长轴 along a1，短轴 along a2
        quadM(consumer, pose,
                x + a1x * radius, y + a1y * radius, z + a1z * radius, colorLong,
                x + a2x * shortAxis, y + a2y * shortAxis, z + a2z * shortAxis, colorShort,
                x - a1x * radius, y - a1y * radius, z - a1z * radius, colorLong,
                x - a2x * shortAxis, y - a2y * shortAxis, z - a2z * shortAxis, colorShort);
        // 长轴 along a2，短轴 along a1
        quadM(consumer, pose,
                x + a2x * radius, y + a2y * radius, z + a2z * radius, colorLong,
                x - a1x * shortAxis, y - a1y * shortAxis, z - a1z * shortAxis, colorShort,
                x - a2x * radius, y - a2y * radius, z - a2z * radius, colorLong,
                x + a1x * shortAxis, y + a1y * shortAxis, z + a1z * shortAxis, colorShort);
    }

    private static void emitModelOcta(VertexConsumer consumer, PoseStack.Pose pose,
                                      float x, float y, float z,
                                      float a1x, float a1y, float a1z,
                                      float a2x, float a2y, float a2z,
                                      float a3x, float a3y, float a3z,
                                      float s1, float s2, float s3,
                                      int bodyColor, int tipColor) {
        float px = a1x * s1;
        float py = a1y * s1;
        float pz = a1z * s1;
        float qx = a2x * s2;
        float qy = a2y * s2;
        float qz = a2z * s2;
        float rx = a3x * s3;
        float ry = a3y * s3;
        float rz = a3z * s3;
        // 8 个三角面：沿 ±a1 极点与 ±a2/±a3 赤道
        triM(consumer, pose, x + px, y + py, z + pz, tipColor, x + qx, y + qy, z + qz, bodyColor, x + rx, y + ry, z + rz, bodyColor);
        triM(consumer, pose, x + px, y + py, z + pz, tipColor, x + rx, y + ry, z + rz, bodyColor, x - qx, y - qy, z - qz, bodyColor);
        triM(consumer, pose, x + px, y + py, z + pz, tipColor, x - qx, y - qy, z - qz, bodyColor, x - rx, y - ry, z - rz, bodyColor);
        triM(consumer, pose, x + px, y + py, z + pz, tipColor, x - rx, y - ry, z - rz, bodyColor, x + qx, y + qy, z + qz, bodyColor);
        triM(consumer, pose, x - px, y - py, z - pz, tipColor, x + qx, y + qy, z + qz, bodyColor, x + rx, y + ry, z + rz, bodyColor);
        triM(consumer, pose, x - px, y - py, z - pz, tipColor, x + rx, y + ry, z + rz, bodyColor, x - qx, y - qy, z - qz, bodyColor);
        triM(consumer, pose, x - px, y - py, z - pz, tipColor, x - qx, y - qy, z - qz, bodyColor, x - rx, y - ry, z - rz, bodyColor);
        triM(consumer, pose, x - px, y - py, z - pz, tipColor, x - rx, y - ry, z - rz, bodyColor, x + qx, y + qy, z + qz, bodyColor);
    }

    // ============================================================
    // 顶点输出辅助：局部眼坐标 / 模型坐标，全部双面发射
    // ============================================================
    private static void addLocalVertex(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                                       float cx, float cy, float cz, float scale,
                                       float lx, float ly, float lz, int color) {
        float x = cx + (EagleEyeLayout.RIGHT_X[eye] * lx + EagleEyeLayout.UP_X[eye] * ly
                + EagleEyeLayout.BACK_X[eye] * lz) * scale;
        float y = cy + (EagleEyeLayout.RIGHT_Y[eye] * lx + EagleEyeLayout.UP_Y[eye] * ly
                + EagleEyeLayout.BACK_Y[eye] * lz) * scale;
        float z = cz + (EagleEyeLayout.RIGHT_Z[eye] * lx + EagleEyeLayout.UP_Z[eye] * ly
                + EagleEyeLayout.BACK_Z[eye] * lz) * scale;
        consumer.addVertex(pose, x, y, z).setColor(color);
    }

    private static void triL(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                             float cx, float cy, float cz, float scale,
                             float x1, float y1, float z1, int c1,
                             float x2, float y2, float z2, int c2,
                             float x3, float y3, float z3, int c3) {
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x1, y1, z1, c1);
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x2, y2, z2, c2);
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x3, y3, z3, c3);
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x1, y1, z1, c1);
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x3, y3, z3, c3);
        addLocalVertex(consumer, pose, eye, cx, cy, cz, scale, x2, y2, z2, c2);
    }

    private static void quadL(VertexConsumer consumer, PoseStack.Pose pose, int eye,
                              float cx, float cy, float cz, float scale,
                              float x1, float y1, float z1, float x2, float y2, float z2,
                              float x3, float y3, float z3, float x4, float y4, float z4, int color) {
        triL(consumer, pose, eye, cx, cy, cz, scale,
                x1, y1, z1, color, x2, y2, z2, color, x3, y3, z3, color);
        triL(consumer, pose, eye, cx, cy, cz, scale,
                x1, y1, z1, color, x3, y3, z3, color, x4, y4, z4, color);
    }

    private static void triM(VertexConsumer consumer, PoseStack.Pose pose,
                             float x1, float y1, float z1, int c1,
                             float x2, float y2, float z2, int c2,
                             float x3, float y3, float z3, int c3) {
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
    }

    private static void quadM(VertexConsumer consumer, PoseStack.Pose pose,
                              float x1, float y1, float z1, int c1,
                              float x2, float y2, float z2, int c2,
                              float x3, float y3, float z3, int c3,
                              float x4, float y4, float z4, int c4) {
        triM(consumer, pose, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
        triM(consumer, pose, x1, y1, z1, c1, x3, y3, z3, c3, x4, y4, z4, c4);
    }

    private static int withAlpha(int argb, float mul) {
        float clamped = Mth.clamp(mul, 0.0F, 1.0F);
        int alpha = Math.round(((argb >>> 24) & 0xFF) * clamped);
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }
}
