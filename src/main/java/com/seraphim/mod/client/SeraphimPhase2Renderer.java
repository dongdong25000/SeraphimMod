package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class SeraphimPhase2Renderer extends GeoEntityRenderer<SeraphimEntity> {
    // 第二阶段低血量狂暴残影：按 tick 记录位置快照，重复绘制半透明发光残影并随年龄衰减
    private static final int GHOST_MAX_AGE = 7;
    private static final float GHOST_BASE_ALPHA = 0.34F;
    private final Map<Integer, GhostTrail> trails = new HashMap<>();

    private static final class GhostTrail {
        final Deque<GhostSnapshot> snapshots = new ArrayDeque<>();
        Vec3 lastSamplePos;
        int lastSampleTick = Integer.MIN_VALUE;
    }

    private record GhostSnapshot(Vec3 pos, int tick) {}

    public SeraphimPhase2Renderer(EntityRendererProvider.Context context) {
        super(context, new SeraphimPhase2Model());
        this.shadowRadius = 2.0F;
        // 崩解层必须先执行以重置共享模型骨骼状态，随后强化状态层再按需隐藏匕首骨骼
        this.addRenderLayer(new Phase3BreakdownRenderLayer(this));
        this.addRenderLayer(new BloodSanctuaryWeaponLayer(this));
    }

    @Override
    public RenderType getRenderType(SeraphimEntity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        if (animatable.isPhase3BreakdownActive()) {
            return RenderType.entityTranslucent(texture);
        }
        return super.getRenderType(animatable, texture, bufferSource, partialTick);
    }

    @Override
    public int getPackedOverlay(SeraphimEntity animatable, float u, float partialTick) {
        if (animatable.isPhase3BreakdownActive()) {
            return OverlayTexture.NO_OVERLAY;
        }
        return super.getPackedOverlay(animatable, u, partialTick);
    }

    @Override
    public Color getRenderColor(SeraphimEntity animatable, float partialTick, int packedLight) {
        if (animatable.isPhase3BreakdownActive()) {
            if (animatable.getPhase3BreakdownStage() == SeraphimEntity.Phase3BreakdownStage.PHASE3_SPAWNING) {
                return Color.ofARGB(0, 255, 255, 255);
            }
            float ticks = animatable.getPhase3BreakdownTicks() + partialTick;
            float bodyLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_BODY_START;
            int alpha = 255;
            if (bodyLocal > SeraphimStats.BREAKDOWN_BODY_ALPHA_FADE_START) {
                float t = (bodyLocal - SeraphimStats.BREAKDOWN_BODY_ALPHA_FADE_START)
                        / (float) Math.max(1, SeraphimStats.PHASE3_BREAKDOWN_BODY_TICKS
                        - SeraphimStats.BREAKDOWN_BODY_ALPHA_FADE_START);
                alpha = Mth.clamp((int) ((1.0F - Mth.clamp(t, 0.0F, 1.0F)) * 255.0F), 0, 255);
            }
            return Color.ofARGB(alpha, 255, 255, 255);
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    @Override
    public void render(SeraphimEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        renderAfterimages(entity, partialTick, poseStack, bufferSource, packedLight);
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }

    private void renderAfterimages(SeraphimEntity entity, float partialTick, PoseStack poseStack,
                                   MultiBufferSource bufferSource, int packedLight) {
        if (!entity.isPhase2() || entity.isPhase3BreakdownActive()) {
            if (entity.isPhase3BreakdownActive()) {
                this.trails.remove(entity.getId());
            }
            return;
        }
        int id = entity.getId();
        int tick = entity.tickCount;
        GhostTrail trail = this.trails.get(id);
        if (trail == null) {
            trail = new GhostTrail();
            this.trails.put(id, trail);
        }
        Vec3 currentPos = entity.getPosition(partialTick);

        if (tick != trail.lastSampleTick) {
            boolean enraged = entity.isEnraged();
            boolean moved = trail.lastSamplePos != null
                    && currentPos.distanceToSqr(trail.lastSamplePos) > 0.0004D;
            boolean acting = entity.isCastingSkill() || entity.swinging || entity.attackAnim > 0.0F
                    || entity.hurtTime > 0;
            if (!enraged) {
                trail.snapshots.clear();
            } else if (moved || acting) {
                trail.snapshots.addLast(new GhostSnapshot(currentPos, tick));
                while (trail.snapshots.size() > GHOST_MAX_AGE) {
                    trail.snapshots.removeFirst();
                }
            }
            trail.lastSampleTick = tick;
            trail.lastSamplePos = currentPos;
            if (this.trails.size() > 32) {
                Iterator<Map.Entry<Integer, GhostTrail>> it = this.trails.entrySet().iterator();
                while (it.hasNext()) {
                    GhostTrail other = it.next().getValue();
                    if (other != trail && tick - other.lastSampleTick > 200) {
                        it.remove();
                    }
                }
            }
        }

        while (!trail.snapshots.isEmpty() && tick - trail.snapshots.peekFirst().tick() > GHOST_MAX_AGE) {
            trail.snapshots.removeFirst();
        }
        if (trail.snapshots.isEmpty() || entity.isDeadOrDying()) {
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
            float echoScale = 1.0F + 0.012F * age;
            poseStack.scale(echoScale, echoScale, echoScale);
            int color = (alpha << 24) | 0xFFFFFF;
            this.reRender(baked, poseStack, bufferSource, entity, ghostType,
                    bufferSource.getBuffer(ghostType), partialTick, packedLight, OverlayTexture.NO_OVERLAY, color);
            poseStack.popPose();
        }
        this.animatable = null;
    }
}
