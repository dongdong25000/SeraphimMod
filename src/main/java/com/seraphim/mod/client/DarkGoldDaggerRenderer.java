package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.DarkGoldDaggerEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// 暗金匕首纯代码几何渲染：刀尖沿飞行方向缓慢自旋，附带基于真实轨迹的受限暗金拖尾
public class DarkGoldDaggerRenderer extends EntityRenderer<DarkGoldDaggerEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/dark_gold_dagger.png");
    private static final float TRAIL_MAX_AGE = 5.5F;
    private static final int MAX_TRAIL_POINTS = 12;

    private static final class TrailHistory {
        final List<TrailPoint> points = new ArrayList<>();
        float lastSeenTime;
    }

    private record TrailPoint(float x, float y, float z, float time) {}

    private final Map<Integer, TrailHistory> trails = new HashMap<>();

    public DarkGoldDaggerRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(DarkGoldDaggerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(DarkGoldDaggerEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        float now = entity.level().getGameTime() + partialTick;
        Vec3 position = entity.getPosition(partialTick);
        List<TrailPoint> trail = this.updateTrail(entity, position, now);
        Vec3 direction = entity.getRenderDirection(partialTick);
        Vector3f dir = new Vector3f((float) direction.x, (float) direction.y, (float) direction.z).normalize();
        float alpha = Mth.clamp((ticks + 0.5F) / 2.0F, 0.25F, 1.0F);

        poseStack.pushPose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());
        renderTrail(consumer, poseStack.last(), trail, position, now);
        poseStack.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), dir));
        // 绕刀身长轴轻微旋转，保持刀尖朝飞行方向
        float spin = entity.getId() * 29.0F + ticks * 6.0F;
        poseStack.mulPose(new Quaternionf().rotationAxis(spin * Mth.DEG_TO_RAD, 0.0F, 1.0F, 0.0F));
        DarkGoldGeometry.renderDagger(poseStack.last(), consumer, alpha);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private List<TrailPoint> updateTrail(DarkGoldDaggerEntity entity, Vec3 position, float now) {
        int id = entity.getId();
        TrailHistory history = this.trails.computeIfAbsent(id, key -> new TrailHistory());
        history.lastSeenTime = now;
        if (this.trails.size() > 1 && ((int) (now + 0.5F) & 31) == 0) {
            Iterator<Map.Entry<Integer, TrailHistory>> iterator = this.trails.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, TrailHistory> entry = iterator.next();
                if (entry.getKey() != id) {
                    float delta = now - entry.getValue().lastSeenTime;
                    if (delta > 40.0F || delta < -20.0F) {
                        iterator.remove();
                    }
                }
            }
        }
        TrailPoint last = history.points.isEmpty() ? null : history.points.get(history.points.size() - 1);
        boolean shouldAdd = last == null
                || position.distanceToSqr(last.x(), last.y(), last.z()) > 0.0025D
                || now - last.time() >= 0.45F;
        if (shouldAdd) {
            history.points.add(new TrailPoint((float) position.x, (float) position.y,
                    (float) position.z, now));
            while (history.points.size() > MAX_TRAIL_POINTS) {
                history.points.remove(0);
            }
        }
        for (int i = 0; i < history.points.size(); ) {
            if (now - history.points.get(i).time() > TRAIL_MAX_AGE) {
                history.points.remove(i);
            } else {
                i++;
            }
        }
        return history.points;
    }

    private static void renderTrail(VertexConsumer consumer, PoseStack.Pose pose, List<TrailPoint> points,
                                    Vec3 currentPosition, float now) {
        if (points.size() < 2) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i < points.size() - 1; ++i) {
            TrailPoint a = points.get(i);
            TrailPoint b = points.get(i + 1);
            float fadeA = Mth.clamp(1.0F - (now - a.time()) / TRAIL_MAX_AGE, 0.0F, 1.0F);
            float fadeB = Mth.clamp(1.0F - (now - b.time()) / TRAIL_MAX_AGE, 0.0F, 1.0F);
            if (fadeA <= 0.005F && fadeB <= 0.005F) {
                continue;
            }
            Vec3 pa = new Vec3(a.x(), a.y(), a.z()).subtract(currentPosition);
            Vec3 pb = new Vec3(b.x(), b.y(), b.z()).subtract(currentPosition);
            Vec3 dir = pb.subtract(pa);
            if (dir.lengthSqr() < 1.0E-8D) {
                continue;
            }
            Vec3 worldA = currentPosition.add(pa);
            Vec3 worldB = currentPosition.add(pb);
            Vec3 toCamera = camera.subtract(worldA.add(worldB).scale(0.5D));
            Vec3 side = dir.cross(toCamera);
            if (side.lengthSqr() < 1.0E-8D) {
                side = dir.cross(new Vec3(0.0D, 0.0D, 1.0D));
            }
            if (side.lengthSqr() < 1.0E-8D) {
                continue;
            }
            side = side.normalize();
            float widthA = 0.062F * (0.20F + 0.80F * fadeA);
            float widthB = 0.062F * (0.20F + 0.80F * fadeB);
            int outerA = argb((int) (fadeA * 145.0F), 176, 122, 36);
            int outerB = argb((int) (fadeB * 145.0F), 176, 122, 36);
            quadDouble(consumer, pose,
                    (float) (pa.x + side.x * widthA), (float) (pa.y + side.y * widthA), (float) (pa.z + side.z * widthA), outerA,
                    (float) (pa.x - side.x * widthA), (float) (pa.y - side.y * widthA), (float) (pa.z - side.z * widthA), outerA,
                    (float) (pb.x - side.x * widthB), (float) (pb.y - side.y * widthB), (float) (pb.z - side.z * widthB), outerB,
                    (float) (pb.x + side.x * widthB), (float) (pb.y + side.y * widthB), (float) (pb.z + side.z * widthB), outerB);

            float coreA = widthA * 0.42F;
            float coreB = widthB * 0.42F;
            int innerA = argb((int) (fadeA * 190.0F), 255, 198, 90);
            int innerB = argb((int) (fadeB * 190.0F), 255, 198, 90);
            quadDouble(consumer, pose,
                    (float) (pa.x + side.x * coreA), (float) (pa.y + side.y * coreA), (float) (pa.z + side.z * coreA), innerA,
                    (float) (pa.x - side.x * coreA), (float) (pa.y - side.y * coreA), (float) (pa.z - side.z * coreA), innerA,
                    (float) (pb.x - side.x * coreB), (float) (pb.y - side.y * coreB), (float) (pb.z - side.z * coreB), innerB,
                    (float) (pb.x + side.x * coreB), (float) (pb.y + side.y * coreB), (float) (pb.z + side.z * coreB), innerB);
        }
    }

    private static void quadDouble(VertexConsumer consumer, PoseStack.Pose pose,
                                   float x1, float y1, float z1, int c1,
                                   float x2, float y2, float z2, int c2,
                                   float x3, float y3, float z3, int c3,
                                   float x4, float y4, float z4, int c4) {
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x4, y4, z4).setColor(c4);
        consumer.addVertex(pose, x1, y1, z1).setColor(c1);
        consumer.addVertex(pose, x4, y4, z4).setColor(c4);
        consumer.addVertex(pose, x3, y3, z3).setColor(c3);
        consumer.addVertex(pose, x2, y2, z2).setColor(c2);
    }

    private static int argb(int alpha, int red, int green, int blue) {
        int a = Mth.clamp(alpha, 0, 255);
        return (a << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }
}
