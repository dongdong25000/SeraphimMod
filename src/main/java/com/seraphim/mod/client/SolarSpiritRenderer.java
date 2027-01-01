package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SolarSpiritEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// 太阳精灵纯代码几何渲染：中央六棱晶体 + 倾斜分段金环 + 四枚独立旋转浮游碎片 + 上下尖刺；附带基于真实移动轨迹的顶点几何拖尾
public class SolarSpiritRenderer extends EntityRenderer<SolarSpiritEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/solar_spirit.png");
    private static final float TAU = (float) (Math.PI * 2.0D);
    private static final float CENTER_Y = 0.4F;
    private static final double NORMAL_TRAIL_MAX_AGE = 11.0D;
    private static final double FAST_TRAIL_MAX_AGE = 19.0D;
    private static final int MAX_TRAIL_POINTS = 48;

    private static final class TrailHistory {
        final List<TrailPoint> points = new ArrayList<>();
        double lastSeenTime;
    }

    private record TrailPoint(float x, float y, float z, float time, boolean fast) {}

    private final Map<Integer, TrailHistory> trails = new HashMap<>();

    public SolarSpiritRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(SolarSpiritEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(SolarSpiritEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        int state = entity.getSpiritState();
        float intensity = state == SolarSpiritEntity.STATE_INTERCEPT ? 1.0F
                : state == SolarSpiritEntity.STATE_COUNTER ? 0.65F : 0.0F;
        boolean fastTrail = state == SolarSpiritEntity.STATE_INTERCEPT;
        Vec3 currentFeet = entity.getPosition(partialTick);
        Vec3 currentCenter = currentFeet.add(0.0D, CENTER_Y, 0.0D);
        double now = entity.level().getGameTime() + partialTick;
        List<TrailPoint> trail = this.updateTrail(entity, currentCenter, now, fastTrail, ticks);

        // 深度预写：先写完 dragonRaysDepth 的全部顶点，再获取 dragonRays 缓冲，避免共享 BufferSource 被提前 endBatch
        poseStack.pushPose();
        poseStack.translate(0.0F, CENTER_Y, 0.0F);
        VertexConsumer depthConsumer = bufferSource.getBuffer(RenderType.dragonRaysDepth());
        renderBody(depthConsumer, poseStack.last(), ticks, intensity);
        poseStack.popPose();

        VertexConsumer colorConsumer = bufferSource.getBuffer(RenderType.dragonRays());
        poseStack.pushPose();
        poseStack.translate(0.0F, CENTER_Y, 0.0F);
        renderTrail(colorConsumer, poseStack.last(), trail, currentCenter, now, fastTrail);
        renderBody(colorConsumer, poseStack.last(), ticks, intensity);
        poseStack.popPose();

        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    // ===== 拖尾轨迹采样：只记录真实位置变化，静止时停止添加新点并让旧点按存在时间自然缩短消失 =====

    private List<TrailPoint> updateTrail(SolarSpiritEntity entity, Vec3 currentCenter, double now,
                                         boolean fast, float ticks) {
        int id = entity.getId();
        TrailHistory history = this.trails.computeIfAbsent(id, key -> new TrailHistory());
        history.lastSeenTime = now;
        if (this.trails.size() > 1 && ((int) ticks & 31) == 0) {
            Iterator<Map.Entry<Integer, TrailHistory>> iterator = this.trails.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, TrailHistory> entry = iterator.next();
                if (entry.getKey() != id && now - entry.getValue().lastSeenTime > 200.0D) {
                    iterator.remove();
                }
            }
        }
        TrailPoint last = history.points.isEmpty() ? null : history.points.get(history.points.size() - 1);
        boolean shouldAdd = last == null;
        if (last != null) {
            double dx = currentCenter.x - last.x();
            double dy = currentCenter.y - last.y();
            double dz = currentCenter.z - last.z();
            double distSq = dx * dx + dy * dy + dz * dz;
            double timeDelta = now - last.time();
            boolean tickAdvanced = timeDelta >= 0.5D;
            if (fast) {
                shouldAdd = distSq > 0.0001D || (tickAdvanced && distSq > 0.00002D);
            } else {
                shouldAdd = distSq > 0.0025D || (tickAdvanced && distSq > 0.0004D);
            }
        }
        if (shouldAdd) {
            history.points.add(new TrailPoint((float) currentCenter.x, (float) currentCenter.y,
                    (float) currentCenter.z, (float) now, fast));
            while (history.points.size() > MAX_TRAIL_POINTS) {
                history.points.remove(0);
            }
        }
        for (int i = 0; i < history.points.size(); ) {
            TrailPoint point = history.points.get(i);
            double maxAge = point.fast() ? FAST_TRAIL_MAX_AGE : NORMAL_TRAIL_MAX_AGE;
            if (now - point.time() > maxAge) {
                history.points.remove(i);
            } else {
                i++;
            }
        }
        return history.points;
    }

    private static void renderTrail(VertexConsumer consumer, PoseStack.Pose pose, List<TrailPoint> points,
                                    Vec3 currentCenter, double now, boolean fast) {
        if (points.size() < 2) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < points.size() - 1; i++) {
            TrailPoint a = points.get(i);
            TrailPoint b = points.get(i + 1);
            float maxAgeA = a.fast() ? (float) FAST_TRAIL_MAX_AGE : (float) NORMAL_TRAIL_MAX_AGE;
            float maxAgeB = b.fast() ? (float) FAST_TRAIL_MAX_AGE : (float) NORMAL_TRAIL_MAX_AGE;
            float fadeA = Mth.clamp(1.0F - (float) (now - a.time()) / maxAgeA, 0.0F, 1.0F);
            float fadeB = Mth.clamp(1.0F - (float) (now - b.time()) / maxAgeB, 0.0F, 1.0F);
            if (fadeA <= 0.005F && fadeB <= 0.005F) {
                continue;
            }
            Vec3 pa = new Vec3(a.x(), a.y(), a.z()).subtract(currentCenter);
            Vec3 pb = new Vec3(b.x(), b.y(), b.z()).subtract(currentCenter);
            Vec3 dir = pb.subtract(pa);
            if (dir.lengthSqr() < 1.0E-8D) {
                continue;
            }
            Vec3 worldA = currentCenter.add(pa);
            Vec3 worldB = currentCenter.add(pb);
            Vec3 toCamera = camera.subtract(worldA.add(worldB).scale(0.5D));
            Vec3 side = dir.cross(toCamera);
            if (side.lengthSqr() < 1.0E-8D) {
                side = dir.cross(new Vec3(0.0D, 0.0D, 1.0D));
            }
            if (side.lengthSqr() < 1.0E-8D) {
                continue;
            }
            side = side.normalize();
            boolean segmentFast = fast || a.fast() || b.fast();
            float baseWidth = segmentFast ? 0.165F : 0.095F;
            float widthA = baseWidth * (0.22F + 0.78F * fadeA) * (a.fast() ? 1.25F : 1.0F);
            float widthB = baseWidth * (0.22F + 0.78F * fadeB) * (b.fast() ? 1.25F : 1.0F);

            int outerA = trailColor(fadeA * (segmentFast ? 205.0F : 150.0F), false);
            int outerB = trailColor(fadeB * (segmentFast ? 205.0F : 150.0F), false);
            quadDouble(consumer, pose,
                    (float) (pa.x + side.x * widthA), (float) (pa.y + side.y * widthA), (float) (pa.z + side.z * widthA), outerA,
                    (float) (pa.x - side.x * widthA), (float) (pa.y - side.y * widthA), (float) (pa.z - side.z * widthA), outerA,
                    (float) (pb.x - side.x * widthB), (float) (pb.y - side.y * widthB), (float) (pb.z - side.z * widthB), outerB,
                    (float) (pb.x + side.x * widthB), (float) (pb.y + side.y * widthB), (float) (pb.z + side.z * widthB), outerB);

            float coreA = widthA * 0.42F;
            float coreB = widthB * 0.42F;
            int innerA = trailColor(fadeA * (segmentFast ? 240.0F : 195.0F), true);
            int innerB = trailColor(fadeB * (segmentFast ? 240.0F : 195.0F), true);
            quadDouble(consumer, pose,
                    (float) (pa.x + side.x * coreA), (float) (pa.y + side.y * coreA), (float) (pa.z + side.z * coreA), innerA,
                    (float) (pa.x - side.x * coreA), (float) (pa.y - side.y * coreA), (float) (pa.z - side.z * coreA), innerA,
                    (float) (pb.x - side.x * coreB), (float) (pb.y - side.y * coreB), (float) (pb.z - side.z * coreB), innerB,
                    (float) (pb.x + side.x * coreB), (float) (pb.y + side.y * coreB), (float) (pb.z + side.z * coreB), innerB);

            // 高速拦截时的少量短暂金色碎光（纯几何小八面体，数量受拖尾段数上限约束）
            if (segmentFast && (a.fast() || b.fast()) && fadeB > 0.25F && (i & 1) == 0) {
                Vec3 mid = pa.add(pb).scale(0.5D);
                float offsetSign = (i % 4 == 0) ? 0.55F : -0.55F;
                Vec3 sparkPos = mid.add(side.scale(offsetSign * widthB));
                float sparkSize = 0.026F * (0.45F + 0.55F * fadeB);
                int sparkColor = argb((int) (fadeB * 225.0F), 255, 244, 202);
                octahedron(consumer, pose, (float) sparkPos.x, (float) sparkPos.y, (float) sparkPos.z,
                        sparkSize * 0.72F, 0.0F, 0.0F,
                        0.0F, 0.0F, sparkSize * 0.72F,
                        sparkSize * 1.55F, sparkColor);
            }
        }
    }

    private static int trailColor(float alpha, boolean core) {
        float a = Mth.clamp(alpha, 0.0F, 255.0F);
        float near = Mth.clamp(a / 220.0F, 0.0F, 1.0F);
        int red = 255;
        int green = core ? (int) (238.0F + 12.0F * near) : (int) (210.0F + 34.0F * near);
        int blue = core ? (int) (185.0F + 45.0F * near) : (int) (128.0F + 76.0F * near);
        return argb((int) a, red, green, blue);
    }

    // ===== 本体系列几何：同一套顶点数据分别写入深度预写通道与加色发光通道 =====

    private static void renderBody(VertexConsumer consumer, PoseStack.Pose pose, float ticks, float intensity) {
        float bob = Mth.sin(ticks * 0.085F) * 0.032F;
        float pulse = 0.84F + 0.16F * Mth.sin(ticks * 0.115F);
        float brightness = Mth.clamp(pulse * (1.0F + 0.25F * intensity), 0.55F, 1.35F);
        float spinBoost = 1.0F + intensity;

        renderCrystal(consumer, pose, ticks, bob, brightness);
        renderRing(consumer, pose, ticks, bob, pulse, brightness, spinBoost);
        renderShards(consumer, pose, ticks, bob, brightness, spinBoost);
    }

    private static void renderCrystal(VertexConsumer consumer, PoseStack.Pose pose, float ticks, float bob,
                                      float brightness) {
        float spin = ticks * 0.010F;
        float radius = 0.092F;
        float topY = bob + 0.145F;
        float bottomY = bob - 0.145F;
        float topApexY = bob + 0.238F;
        float bottomApexY = bob - 0.225F;
        float[] ringX = new float[6];
        float[] ringZ = new float[6];
        for (int i = 0; i < 6; i++) {
            float angle = spin + i * TAU / 6.0F;
            ringX[i] = Mth.cos(angle) * radius;
            ringZ[i] = Mth.sin(angle) * radius;
        }
        // 六棱柱六个切面：每个面沿高度方向做顶点明暗渐变，面之间深浅交替形成立体切面
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            int bottomColor = facetColor(i, false, brightness);
            int topColor = facetColor(i, true, brightness);
            quadDouble(consumer, pose,
                    ringX[i], bottomY, ringZ[i], bottomColor,
                    ringX[j], bottomY, ringZ[j], bottomColor,
                    ringX[j], topY, ringZ[j], topColor,
                    ringX[i], topY, ringZ[i], topColor);
        }
        // 上下锥面盖
        int topApexColor = argb((int) (255.0F * brightness), 255, 247, 219);
        int bottomApexColor = argb((int) (225.0F * brightness), 255, 216, 140);
        for (int i = 0; i < 6; i++) {
            int j = (i + 1) % 6;
            int topEdgeColor = facetColor(i, true, brightness);
            triDouble(consumer, pose,
                    0.0F, topApexY, 0.0F, topApexColor,
                    ringX[j], topY, ringZ[j], topEdgeColor,
                    ringX[i], topY, ringZ[i], topEdgeColor);
            int bottomEdgeColor = facetColor(i, false, brightness);
            triDouble(consumer, pose,
                    0.0F, bottomApexY, 0.0F, bottomApexColor,
                    ringX[i], bottomY, ringZ[i], bottomEdgeColor,
                    ringX[j], bottomY, ringZ[j], bottomEdgeColor);
        }
        // 六条竖向亮金棱线
        int edgeColor = argb((int) (235.0F * brightness), 255, 210, 112);
        float edgeRadius = radius + 0.004F;
        float edgeWidth = 0.007F;
        for (int i = 0; i < 6; i++) {
            float angle = spin + i * TAU / 6.0F;
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            float outX = cos * edgeRadius;
            float outZ = sin * edgeRadius;
            float tanX = -sin * edgeWidth;
            float tanZ = cos * edgeWidth;
            quadDouble(consumer, pose,
                    outX - tanX, bottomY, outZ - tanZ, edgeColor,
                    outX + tanX, bottomY, outZ + tanZ, edgeColor,
                    outX + tanX, topY, outZ + tanZ, edgeColor,
                    outX - tanX, topY, outZ - tanZ, edgeColor);
        }
        renderSpike(consumer, pose, bob + 0.170F, 0.036F, bob + 0.402F, ticks * 0.02F, brightness);
        renderSpike(consumer, pose, bob - 0.160F, 0.032F, bob - 0.390F, -ticks * 0.02F, brightness);
    }

    private static int facetColor(int face, boolean top, float brightness) {
        float shade = top ? 1.0F : 0.68F;
        float tint = (face % 2 == 0) ? 1.0F : 0.86F;
        float variation = 0.94F + 0.06F * Mth.sin(face * 1.9F);
        int red = (int) (255.0F * tint * shade * variation * brightness);
        int green = (int) ((face % 2 == 0 ? 242.0F : 216.0F) * tint * shade * variation * brightness);
        int blue = (int) ((face % 2 == 0 ? 208.0F : 152.0F) * tint * shade * variation * brightness);
        int alpha = (int) (232.0F * brightness);
        return argb(alpha, red, green, blue);
    }

    private static void renderSpike(VertexConsumer consumer, PoseStack.Pose pose, float baseY, float baseRadius,
                                    float tipY, float spin, float brightness) {
        int sides = 4;
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float a0 = spin + i * TAU / sides;
            float a1 = spin + j * TAU / sides;
            float x0 = Mth.cos(a0) * baseRadius;
            float z0 = Mth.sin(a0) * baseRadius;
            float x1 = Mth.cos(a1) * baseRadius;
            float z1 = Mth.sin(a1) * baseRadius;
            int baseColor = (i % 2 == 0)
                    ? argb((int) (225.0F * brightness), 255, 198, 96)
                    : argb((int) (215.0F * brightness), 255, 226, 158);
            int tipColor = argb((int) (255.0F * brightness), 255, 242, 200);
            triDouble(consumer, pose,
                    x0, baseY, z0, baseColor,
                    x1, baseY, z1, baseColor,
                    0.0F, tipY, 0.0F, tipColor);
        }
    }

    private static void renderRing(VertexConsumer consumer, PoseStack.Pose pose, float ticks, float bob,
                                   float pulse, float brightness, float spinBoost) {
        float tiltX = 0.40F;
        float tiltZ = 0.27F;
        float centerY = bob * 0.35F;
        float spin = ticks * 0.035F * spinBoost;
        int alpha = (int) (225.0F * brightness);
        // 主环：36 段环形带，每 9 段留 1 段缺口形成多段几何结构，截面为有厚度的矩形环带
        renderRingBand(consumer, pose, 0.212F, 0.262F, 0.015F, 36, 8, spin, tiltX, tiltZ, centerY,
                argb(alpha, 255, 202, 98),
                argb(alpha, 255, 230, 164),
                argb((int) (alpha * 0.86F), 198, 132, 42),
                argb((int) (alpha * 0.82F), 168, 108, 30));
        // 外层细光环：淡金辅助发光层次，反向缓慢旋转
        renderRingBand(consumer, pose, 0.276F, 0.286F, 0.0045F, 28, 6, -ticks * 0.018F,
                tiltX * 0.82F, tiltZ * 0.82F, centerY,
                argb((int) (alpha * 0.42F * pulse), 255, 228, 158),
                argb((int) (alpha * 0.34F * pulse), 255, 238, 192),
                argb((int) (alpha * 0.28F * pulse), 235, 184, 96),
                argb((int) (alpha * 0.26F * pulse), 214, 158, 74));
    }

    private static void renderRingBand(VertexConsumer consumer, PoseStack.Pose pose,
                                       float innerRadius, float outerRadius, float halfHeight,
                                       int segments, int gapMod, float spin, float tiltX, float tiltZ,
                                       float centerY, int outerColor, int topColor, int innerColor,
                                       int bottomColor) {
        float[] p = new float[3];
        for (int i = 0; i < segments; i++) {
            if (i % gapMod == gapMod - 1) {
                continue;
            }
            float a0 = (i / (float) segments) * TAU;
            float a1 = ((i + 1) / (float) segments) * TAU;
            float segmentShade = (i % 2 == 0) ? 1.0F : 0.86F;
            int outer = modulate(outerColor, segmentShade);
            int top = modulate(topColor, segmentShade);
            int inner = modulate(innerColor, segmentShade);
            int bottom = modulate(bottomColor, segmentShade);

            ringPoint(p, outerRadius, halfHeight, a0, spin, tiltX, tiltZ, centerY);
            float ot0x = p[0], ot0y = p[1], ot0z = p[2];
            ringPoint(p, outerRadius, halfHeight, a1, spin, tiltX, tiltZ, centerY);
            float ot1x = p[0], ot1y = p[1], ot1z = p[2];
            ringPoint(p, outerRadius, -halfHeight, a1, spin, tiltX, tiltZ, centerY);
            float ob1x = p[0], ob1y = p[1], ob1z = p[2];
            ringPoint(p, outerRadius, -halfHeight, a0, spin, tiltX, tiltZ, centerY);
            float ob0x = p[0], ob0y = p[1], ob0z = p[2];
            ringPoint(p, innerRadius, halfHeight, a0, spin, tiltX, tiltZ, centerY);
            float it0x = p[0], it0y = p[1], it0z = p[2];
            ringPoint(p, innerRadius, halfHeight, a1, spin, tiltX, tiltZ, centerY);
            float it1x = p[0], it1y = p[1], it1z = p[2];
            ringPoint(p, innerRadius, -halfHeight, a1, spin, tiltX, tiltZ, centerY);
            float ib1x = p[0], ib1y = p[1], ib1z = p[2];
            ringPoint(p, innerRadius, -halfHeight, a0, spin, tiltX, tiltZ, centerY);
            float ib0x = p[0], ib0y = p[1], ib0z = p[2];

            // 外侧面 / 内侧面 / 顶面 / 底面
            quadDouble(consumer, pose,
                    ob0x, ob0y, ob0z, outer,
                    ob1x, ob1y, ob1z, outer,
                    ot1x, ot1y, ot1z, outer,
                    ot0x, ot0y, ot0z, outer);
            quadDouble(consumer, pose,
                    it0x, it0y, it0z, inner,
                    it1x, it1y, it1z, inner,
                    ib1x, ib1y, ib1z, inner,
                    ib0x, ib0y, ib0z, inner);
            quadDouble(consumer, pose,
                    it0x, it0y, it0z, top,
                    ot0x, ot0y, ot0z, top,
                    ot1x, ot1y, ot1z, top,
                    it1x, it1y, it1z, top);
            quadDouble(consumer, pose,
                    ob0x, ob0y, ob0z, bottom,
                    ib0x, ib0y, ib0z, bottom,
                    ib1x, ib1y, ib1z, bottom,
                    ob1x, ob1y, ob1z, bottom);
        }
    }

    private static void ringPoint(float[] out, float radius, float y, float angle, float spin,
                                  float tiltX, float tiltZ, float centerY) {
        float x = radius * Mth.cos(angle);
        float z = radius * Mth.sin(angle);
        float cosX = Mth.cos(tiltX);
        float sinX = Mth.sin(tiltX);
        float y1 = y * cosX - z * sinX;
        float z1 = y * sinX + z * cosX;
        float cosZ = Mth.cos(tiltZ);
        float sinZ = Mth.sin(tiltZ);
        float x2 = x * cosZ - y1 * sinZ;
        float y2 = x * sinZ + y1 * cosZ;
        float cosS = Mth.cos(spin);
        float sinS = Mth.sin(spin);
        out[0] = x2 * cosS + z1 * sinS;
        out[1] = y2 + centerY;
        out[2] = -x2 * sinS + z1 * cosS;
    }

    private static void renderShards(VertexConsumer consumer, PoseStack.Pose pose, float ticks, float bob,
                                     float brightness, float spinBoost) {
        float orbitSpeed = ticks * 0.05F * (0.85F + 0.65F * spinBoost);
        float orbitRadius = 0.155F;
        float[] p = new float[3];
        for (int i = 0; i < 4; i++) {
            float angle = orbitSpeed + i * TAU / 4.0F;
            float cx = Mth.cos(angle) * orbitRadius;
            float cz = Mth.sin(angle) * orbitRadius;
            float cy = bob * 0.25F + Mth.sin(ticks * 0.07F + i * 1.7F) * 0.048F;
            float spinY = ticks * (0.060F + 0.010F * i) * spinBoost + i * 1.13F;
            float spinX = ticks * (0.045F + 0.012F * (i % 2)) * spinBoost + i * 0.71F;
            float size = 0.043F * (i % 2 == 0 ? 0.96F : 0.88F) * (1.0F + 0.10F * (spinBoost - 1.0F));
            renderShard(consumer, pose, p, cx, cy, cz, size, spinY, spinX, brightness, i);
        }
    }

    private static void renderShard(VertexConsumer consumer, PoseStack.Pose pose, float[] p,
                                    float cx, float cy, float cz, float size, float spinY, float spinX,
                                    float brightness, int index) {
        float halfHeight = size * 1.9F;
        float radius = size;
        float cosY = Mth.cos(spinY);
        float sinY = Mth.sin(spinY);
        float cosX = Mth.cos(spinX);
        float sinX = Mth.sin(spinX);
        // 8 个顶点：上下尖顶 + 四个环顶点
        rotateLocal(p, 0.0F, halfHeight, 0.0F, cosY, sinY, cosX, sinX);
        float tipTopX = cx + p[0], tipTopY = cy + p[1], tipTopZ = cz + p[2];
        rotateLocal(p, 0.0F, -halfHeight, 0.0F, cosY, sinY, cosX, sinX);
        float tipBotX = cx + p[0], tipBotY = cy + p[1], tipBotZ = cz + p[2];
        float[] ringX = new float[4];
        float[] ringY = new float[4];
        float[] ringZ = new float[4];
        for (int k = 0; k < 4; k++) {
            float lx;
            float lz;
            if (k == 0) {
                lx = radius;
                lz = 0.0F;
            } else if (k == 1) {
                lx = 0.0F;
                lz = radius;
            } else if (k == 2) {
                lx = -radius;
                lz = 0.0F;
            } else {
                lx = 0.0F;
                lz = -radius;
            }
            rotateLocal(p, lx, 0.0F, lz, cosY, sinY, cosX, sinX);
            ringX[k] = cx + p[0];
            ringY[k] = cy + p[1];
            ringZ[k] = cz + p[2];
        }
        int tipTopColor = argb((int) (245.0F * brightness), 255, 247, 216);
        int tipBotColor = argb((int) (225.0F * brightness), 255, 205, 104);
        int ringColorA = argb((int) (215.0F * brightness), 255, 226, 156);
        int ringColorB = argb((int) (205.0F * brightness), 240, 188, 92);
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            int ringColor = ((k ^ index) & 1) == 0 ? ringColorA : ringColorB;
            int ringColorNext = ((n ^ index) & 1) == 0 ? ringColorA : ringColorB;
            triDouble(consumer, pose,
                    tipTopX, tipTopY, tipTopZ, tipTopColor,
                    ringX[k], ringY[k], ringZ[k], ringColor,
                    ringX[n], ringY[n], ringZ[n], ringColorNext);
            triDouble(consumer, pose,
                    tipBotX, tipBotY, tipBotZ, tipBotColor,
                    ringX[n], ringY[n], ringZ[n], ringColorNext,
                    ringX[k], ringY[k], ringZ[k], ringColor);
        }
    }

    private static void rotateLocal(float[] out, float x, float y, float z,
                                    float cosY, float sinY, float cosX, float sinX) {
        float x1 = x * cosY + z * sinY;
        float z1 = -x * sinY + z * cosY;
        float y2 = y * cosX - z1 * sinX;
        float z2 = y * sinX + z1 * cosX;
        out[0] = x1;
        out[1] = y2;
        out[2] = z2;
    }

    // ===== 基础图元：全部双面发射并支持逐顶点颜色 =====

    private static void octahedron(VertexConsumer consumer, PoseStack.Pose pose,
                                   float cx, float cy, float cz,
                                   float ux, float uy, float uz,
                                   float vx, float vy, float vz,
                                   float wy, int color) {
        float topX = cx, topY = cy + wy, topZ = cz;
        float botX = cx, botY = cy - wy, botZ = cz;
        float x0 = cx + ux, y0 = cy + uy, z0 = cz + uz;
        float x1 = cx + vx, y1 = cy + vy, z1 = cz + vz;
        float x2 = cx - ux, y2 = cy - uy, z2 = cz - uz;
        float x3 = cx - vx, y3 = cy - vy, z3 = cz - vz;
        triDouble(consumer, pose, topX, topY, topZ, color, x0, y0, z0, color, x1, y1, z1, color);
        triDouble(consumer, pose, topX, topY, topZ, color, x1, y1, z1, color, x2, y2, z2, color);
        triDouble(consumer, pose, topX, topY, topZ, color, x2, y2, z2, color, x3, y3, z3, color);
        triDouble(consumer, pose, topX, topY, topZ, color, x3, y3, z3, color, x0, y0, z0, color);
        triDouble(consumer, pose, botX, botY, botZ, color, x1, y1, z1, color, x0, y0, z0, color);
        triDouble(consumer, pose, botX, botY, botZ, color, x2, y2, z2, color, x1, y1, z1, color);
        triDouble(consumer, pose, botX, botY, botZ, color, x3, y3, z3, color, x2, y2, z2, color);
        triDouble(consumer, pose, botX, botY, botZ, color, x0, y0, z0, color, x3, y3, z3, color);
    }

    private static void quadDouble(VertexConsumer consumer, PoseStack.Pose pose,
                                   float x1, float y1, float z1, int c1,
                                   float x2, float y2, float z2, int c2,
                                   float x3, float y3, float z3, int c3,
                                   float x4, float y4, float z4, int c4) {
        triDouble(consumer, pose, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
        triDouble(consumer, pose, x1, y1, z1, c1, x3, y3, z3, c3, x4, y4, z4, c4);
    }

    private static void triDouble(VertexConsumer consumer, PoseStack.Pose pose,
                                  float x1, float y1, float z1, int c1,
                                  float x2, float y2, float z2, int c2,
                                  float x3, float y3, float z3, int c3) {
        tri(consumer, pose, x1, y1, z1, c1, x2, y2, z2, c2, x3, y3, z3, c3);
        tri(consumer, pose, x1, y1, z1, c1, x3, y3, z3, c3, x2, y2, z2, c2);
    }

    private static void tri(VertexConsumer consumer, PoseStack.Pose pose,
                            float x1, float y1, float z1, int c1,
                            float x2, float y2, float z2, int c2,
                            float x3, float y3, float z3, int c3) {
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
    }

    private static int modulate(int argb, float scale) {
        int a = (argb >>> 24) & 0xFF;
        int r = Mth.clamp(Math.round(((argb >> 16) & 0xFF) * scale), 0, 255);
        int g = Mth.clamp(Math.round(((argb >> 8) & 0xFF) * scale), 0, 255);
        int b = Mth.clamp(Math.round((argb & 0xFF) * scale), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int argb(int alpha, int red, int green, int blue) {
        int a = Mth.clamp(alpha, 0, 255);
        return (a << 24) | (Mth.clamp(red, 0, 255) << 16) | (Mth.clamp(green, 0, 255) << 8)
                | Mth.clamp(blue, 0, 255);
    }
}
