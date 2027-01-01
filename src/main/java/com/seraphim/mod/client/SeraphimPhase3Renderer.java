package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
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

public class SeraphimPhase3Renderer extends GeoEntityRenderer<SeraphimPhase3Entity> {
    // 第三阶段低血量狂暴残影：按 tick 记录位置快照，重复绘制半透明发光残影并随年龄衰减
    private static final int GHOST_MAX_AGE = 7;
    private static final float GHOST_BASE_ALPHA = 0.34F;
    private final Map<Integer, GhostTrail> trails = new HashMap<>();
    private final EagleEyeAnchorLayer eagleEyeAnchorLayer;
    private final BullEyeAnchorLayer bullEyeAnchorLayer;

    private static final class GhostTrail {
        final Deque<GhostSnapshot> snapshots = new ArrayDeque<>();
        Vec3 lastSamplePos;
        int lastSampleTick = Integer.MIN_VALUE;
    }

    private record GhostSnapshot(Vec3 pos, int tick) {}

    public SeraphimPhase3Renderer(EntityRendererProvider.Context context) {
        super(context, new SeraphimPhase3Model());
        this.shadowRadius = 2.5F;
        this.addRenderLayer(new Phase3DeathRenderLayer(this));
        this.eagleEyeAnchorLayer = new EagleEyeAnchorLayer(this);
        this.addRenderLayer(this.eagleEyeAnchorLayer);
        this.bullEyeAnchorLayer = new BullEyeAnchorLayer(this);
        this.addRenderLayer(this.bullEyeAnchorLayer);
    }

    // 苏醒演出与死亡演出期间使用半透明渲染；苏醒淡入，死亡末段整体淡出
    @Override
    public RenderType getRenderType(SeraphimPhase3Entity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        if (animatable.isPhase3Awakening() || animatable.isPhase3DeathActive()) {
            return RenderType.entityTranslucent(texture);
        }
        return super.getRenderType(animatable, texture, bufferSource, partialTick);
    }

    @Override
    public int getPackedOverlay(SeraphimPhase3Entity animatable, float u, float partialTick) {
        if (animatable.isPhase3Awakening() || animatable.isPhase3DeathActive()) {
            return OverlayTexture.NO_OVERLAY;
        }
        return super.getPackedOverlay(animatable, u, partialTick);
    }

    @Override
    public Color getRenderColor(SeraphimPhase3Entity animatable, float partialTick, int packedLight) {
        if (animatable.isPhase3Awakening()) {
            float ticks = animatable.getAwakeningTicks() + partialTick;
            float t = Mth.clamp(ticks / SeraphimStats.PHASE3_AWAKENING_FADE_IN_TICKS, 0.0F, 1.0F);
            float eased = t * t * (3.0F - 2.0F * t);
            int alpha = Mth.clamp((int) (eased * 255.0F), 0, 255);
            return Color.ofARGB(alpha, 255, 246, 222);
        }
        if (animatable.isPhase3DeathActive()) {
            float ticks = animatable.getPhase3DeathTicks() + partialTick;
            float t = Mth.clamp((ticks - SeraphimStats.PHASE3_DEATH_ALPHA_FADE_START)
                    / (float) (SeraphimStats.PHASE3_DEATH_ALPHA_FADE_END
                    - SeraphimStats.PHASE3_DEATH_ALPHA_FADE_START), 0.0F, 1.0F);
            float eased = t * t * (3.0F - 2.0F * t);
            int alpha = Mth.clamp((int) ((1.0F - eased) * 255.0F), 0, 255);
            return Color.ofARGB(alpha, 255, 255, 255);
        }
        return super.getRenderColor(animatable, partialTick, packedLight);
    }

    @Override
    public void render(SeraphimPhase3Entity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        renderAfterimages(entity, partialTick, poseStack, bufferSource, packedLight);
        this.eagleEyeAnchorLayer.beginFrame();
        this.bullEyeAnchorLayer.beginFrame();
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (entity.getEagleEyeSkillTicks() > 0 && this.eagleEyeAnchorLayer.hasHeadMatrix()) {
            // 使用捕获的鹰头骨骼模型空间矩阵渲染万目天视几何，使其严格跟随鹰头动画
            poseStack.pushPose();
            poseStack.last().pose().set(this.eagleEyeAnchorLayer.getHeadMatrix());
            EagleEyeGeometry.render(entity, partialTick, poseStack, bufferSource);
            poseStack.popPose();
        }
        if (entity.getBullEyeSkillState() != 0 && this.bullEyeAnchorLayer.hasBullHeadMatrix()) {
            // 牛眼·混沌虹蚀纯代码几何：胸口牛眼/蓄力几何使用 bull_head 真实骨骼矩阵，光束使用实体身体朝向局部空间
            poseStack.pushPose();
            BullEyeGeometry.render(entity, entityYaw, partialTick, poseStack, bufferSource,
                    this.bullEyeAnchorLayer.getBullHeadMatrix());
            poseStack.popPose();
        }
        if (entity.getRoarSkillState() != 0) {
            // 狮首·神威战吼纯几何狮首虚影与拖影/能量环：跟随实体位置、水平朝向与俯仰
            poseStack.pushPose();
            RoarLionGeometry.render(entity, entityYaw, partialTick, poseStack, bufferSource);
            poseStack.popPose();
        }
        if (entity.isPhase3DeathActive()) {
            // 与 GeoEntityRenderer 内部模型空间对齐，使用模型局部坐标（16 像素 = 1 格）绘制死亡特效几何
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
            Phase3DeathGeometry.render(entity, partialTick, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderAfterimages(SeraphimPhase3Entity entity, float partialTick, PoseStack poseStack,
                                   MultiBufferSource bufferSource, int packedLight) {
        if (!entity.isAlive() || entity.isPhase3Awakening() || entity.isPhase3DeathActive()) {
            this.trails.remove(entity.getId());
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
            boolean acting = entity.isRoarSkillActive() || entity.isBullEyeSkillActive()
                    || entity.getEagleEyeSkillTicks() > 0 || entity.isDarkGoldFeathersCasting()
                    || entity.swinging || entity.attackAnim > 0.0F || entity.hurtTime > 0;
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
