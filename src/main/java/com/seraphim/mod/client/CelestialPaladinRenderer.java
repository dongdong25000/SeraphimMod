package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

// 天界圣骑士 GeckoLib 模型渲染：白金色神圣重甲、全封闭头盔、金色发光眼缝、白色羽翼、巨型双手十字圣剑；
// 狂暴状态追加黄金拖尾光带、全身金色虚影残像与头部骨骼空间的金色眼芒（纯代码几何）
public class CelestialPaladinRenderer extends GeoEntityRenderer<CelestialPaladinEntity> {
    private static final int GHOST_MAX_AGE = 8;
    private static final float GHOST_BASE_ALPHA = 0.32F;
    private static final int GHOST_TINT = 0xFFE4AE;
    private static final float TRAIL_MAX_AGE = 10.0F;
    private static final int MAX_TRAIL_POINTS = 16;

    private final Map<Integer, GhostTrail> ghostTrails = new HashMap<>();
    private final Map<Integer, TrailHistory> goldenTrails = new HashMap<>();

    private static final class GhostTrail {
        final Deque<GhostSnapshot> snapshots = new ArrayDeque<>();
        Vec3 lastSamplePos;
        int lastSampleTick = Integer.MIN_VALUE;
    }

    private record GhostSnapshot(Vec3 pos, int tick) {}

    private static final class TrailHistory {
        final List<CelestialPaladinEnrageGeometry.TrailPoint> points = new ArrayList<>();
        int lastSampleTick = Integer.MIN_VALUE;
    }

    public CelestialPaladinRenderer(EntityRendererProvider.Context context) {
        super(context, new CelestialPaladinModel());
        this.shadowRadius = 0.9F;
        this.addRenderLayer(new CelestialPaladinEnrageLayer(this));
    }

    @Override
    public void render(CelestialPaladinEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        renderGoldenTrail(entity, partialTick, poseStack, bufferSource);
        renderAfterimages(entity, partialTick, poseStack, bufferSource, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private void renderGoldenTrail(CelestialPaladinEntity entity, float partialTick, PoseStack poseStack,
                                   MultiBufferSource bufferSource) {
        int id = entity.getId();
        if (!entity.isEnraged() || !entity.isAlive() || entity.isDeadOrDying()) {
            this.goldenTrails.remove(id);
            return;
        }
        TrailHistory history = this.goldenTrails.computeIfAbsent(id, key -> new TrailHistory());
        int tick = entity.tickCount;
        Vec3 currentPos = entity.getPosition(partialTick);
        float now = entity.level().getGameTime() + partialTick;
        if (tick != history.lastSampleTick) {
            CelestialPaladinEnrageGeometry.TrailPoint last = history.points.isEmpty()
                    ? null : history.points.get(history.points.size() - 1);
            boolean moved = last == null
                    || currentPos.distanceToSqr(last.x(), last.y(), last.z()) > 0.0015D;
            if (moved || now - last.time() >= 0.5F) {
                history.points.add(new CelestialPaladinEnrageGeometry.TrailPoint(
                        currentPos.x, currentPos.y, currentPos.z, now));
                while (history.points.size() > MAX_TRAIL_POINTS) {
                    history.points.remove(0);
                }
            }
            history.lastSampleTick = tick;
            if (this.goldenTrails.size() > 32) {
                Iterator<Map.Entry<Integer, TrailHistory>> it = this.goldenTrails.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<Integer, TrailHistory> entry = it.next();
                    if (entry.getKey() != id && entry.getValue().lastSampleTick != tick) {
                        List<CelestialPaladinEnrageGeometry.TrailPoint> pts = entry.getValue().points;
                        if (!pts.isEmpty() && now - pts.get(pts.size() - 1).time() > 40.0F) {
                            it.remove();
                        }
                    }
                }
            }
        }
        while (!history.points.isEmpty() && now - history.points.get(0).time() > TRAIL_MAX_AGE) {
            history.points.remove(0);
        }
        if (history.points.size() < 2) {
            return;
        }
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.dragonRays());
        CelestialPaladinEnrageGeometry.renderTrail(consumer, poseStack.last(), history.points, currentPos, now, partialTick);
    }

    private void renderAfterimages(CelestialPaladinEntity entity, float partialTick, PoseStack poseStack,
                                   MultiBufferSource bufferSource, int packedLight) {
        if (!entity.isEnraged() || !entity.isAlive() || entity.isDeadOrDying()) {
            this.ghostTrails.remove(entity.getId());
            return;
        }
        int id = entity.getId();
        int tick = entity.tickCount;
        GhostTrail trail = this.ghostTrails.computeIfAbsent(id, key -> new GhostTrail());
        Vec3 currentPos = entity.getPosition(partialTick);
        if (tick != trail.lastSampleTick) {
            boolean moved = trail.lastSamplePos != null
                    && currentPos.distanceToSqr(trail.lastSamplePos) > 0.0004D;
            boolean acting = entity.getSkillId() != CelestialPaladinEntity.SKILL_NONE
                    || entity.swinging || entity.attackAnim > 0.0F || entity.hurtTime > 0;
            if (moved || acting) {
                trail.snapshots.addLast(new GhostSnapshot(currentPos, tick));
                while (trail.snapshots.size() > GHOST_MAX_AGE) {
                    trail.snapshots.removeFirst();
                }
            }
            trail.lastSampleTick = tick;
            trail.lastSamplePos = currentPos;
            if (this.ghostTrails.size() > 32) {
                Iterator<Map.Entry<Integer, GhostTrail>> it = this.ghostTrails.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<Integer, GhostTrail> entry = it.next();
                    if (entry.getKey() != id && tick - entry.getValue().lastSampleTick > 200) {
                        it.remove();
                    }
                }
            }
        }
        while (!trail.snapshots.isEmpty() && tick - trail.snapshots.peekFirst().tick() > GHOST_MAX_AGE) {
            trail.snapshots.removeFirst();
        }
        if (trail.snapshots.isEmpty()) {
            return;
        }
        BakedGeoModel baked = this.getGeoModel().getBakedModel(this.getGeoModel().getModelResource(entity));
        RenderType ghostType = RenderType.entityTranslucentEmissive(this.getTextureLocation(entity));
        this.animatable = entity;
        for (GhostSnapshot snapshot : trail.snapshots) {
            int age = tick - snapshot.tick();
            if (age <= 0) {
                continue;
            }
            float fade = 1.0F - (float) age / (GHOST_MAX_AGE + 1.0F);
            int alpha = Mth.clamp((int) (GHOST_BASE_ALPHA * fade * 255.0F), 0, 255);
            if (alpha <= 2) {
                continue;
            }
            Vec3 delta = snapshot.pos().subtract(currentPos);
            poseStack.pushPose();
            poseStack.translate(delta.x, delta.y, delta.z);
            float echoScale = 1.0F + 0.016F * age;
            poseStack.scale(echoScale, echoScale, echoScale);
            int color = (alpha << 24) | GHOST_TINT;
            this.reRender(baked, poseStack, bufferSource, entity, ghostType,
                    bufferSource.getBuffer(ghostType), partialTick, packedLight, OverlayTexture.NO_OVERLAY, color);
            poseStack.popPose();
        }
        this.animatable = null;
    }
}
