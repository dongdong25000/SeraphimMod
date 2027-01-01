package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.HeadFeedbackEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// 三首命中反馈渲染（位置固定在各自头颅处，面向相机）：金环 / 白十字光芒 / 猩红环
public class HeadFeedbackRenderer extends EntityRenderer<HeadFeedbackEntity> {
    private static final ResourceLocation RING_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/head_ring.png");
    private static final ResourceLocation BEAM_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/holy_beam.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    public HeadFeedbackRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(HeadFeedbackEntity entity) {
        return entity.getBeamType() == HeadFeedbackEntity.TYPE_WHITE ? BEAM_TEXTURE : RING_TEXTURE;
    }

    @Override
    public void render(HeadFeedbackEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float p = Mth.clamp(age / (float) SeraphimStats.TRI_HEAD_FEEDBACK_LIFETIME_TICKS, 0.0F, 1.0F);
        float fade = 1.0F - p * p;
        float eased = 1.0F - (1.0F - p) * (1.0F - p);

        poseStack.pushPose();
        // 面向相机（entityRenderDispatcher 已把坐标系平移到实体位置）
        poseStack.mulPose(this.entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose pose = poseStack.last();

        switch (entity.getBeamType()) {
            case HeadFeedbackEntity.TYPE_GOLD -> {
                VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(RING_TEXTURE));
                float r1 = 0.8F + 1.3F * eased;
                addBillboardQuad(consumer, pose, r1, 255, 205, 90, 1.0F * fade);
                float r2 = 0.5F + 0.65F * eased;
                addBillboardQuad(consumer, pose, r2, 255, 240, 190, 0.85F * fade);
                float r3 = 0.3F + 2.6F * eased;
                addBillboardQuad(consumer, pose, r3, 255, 180, 60, 0.55F * fade);
            }
            case HeadFeedbackEntity.TYPE_CRIMSON -> {
                VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(RING_TEXTURE));
                float flicker = 0.8F + 0.2F * Mth.sin(age * 2.4F);
                float r1 = 0.75F + 1.35F * eased;
                addBillboardQuad(consumer, pose, r1, 255, 65, 75, 1.0F * fade * flicker);
                float r2 = 0.45F + 0.75F * eased;
                addBillboardQuad(consumer, pose, r2, 220, 25, 35, 0.85F * fade);
                float r3 = 0.3F + 2.6F * eased;
                addBillboardQuad(consumer, pose, r3, 255, 40, 50, 0.55F * fade * flicker);
            }
            default -> {
                VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(BEAM_TEXTURE));
                float scale = 0.9F + 0.8F * eased;
                float alpha = 1.0F * fade;
                // 白色十字光芒：竖直与水平两条发光条相交
                addCrossBar(consumer, pose, 0.0F, -1.6F * scale, 0.0F, 1.6F * scale, 0.22F * scale, 255, 250, 235, alpha);
                addCrossBar(consumer, pose, -1.2F * scale, 0.0F, 1.2F * scale, 0.0F, 0.20F * scale, 255, 250, 235, alpha);
                addCrossBar(consumer, pose, 0.0F, -1.35F * scale, 0.0F, 1.35F * scale, 0.09F * scale, 255, 255, 255, alpha);
                addCrossBar(consumer, pose, -1.0F * scale, 0.0F, 1.0F * scale, 0.0F, 0.08F * scale, 255, 255, 255, alpha);
                VertexConsumer ringConsumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(RING_TEXTURE));
                addBillboardQuad(ringConsumer, pose, 0.55F + 1.0F * eased, 255, 252, 240, 0.75F * fade);
            }
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void addBillboardQuad(VertexConsumer consumer, PoseStack.Pose pose, float radius,
                                         int r, int g, int b, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        vertex(consumer, pose, -radius, -radius, 0.0F, 0.0F, 0.0F, r, g, b, a);
        vertex(consumer, pose, radius, -radius, 0.0F, 1.0F, 0.0F, r, g, b, a);
        vertex(consumer, pose, radius, radius, 0.0F, 1.0F, 1.0F, r, g, b, a);
        vertex(consumer, pose, -radius, radius, 0.0F, 0.0F, 1.0F, r, g, b, a);
    }

    private static void addCrossBar(VertexConsumer consumer, PoseStack.Pose pose, float x0, float y0, float x1, float y1,
                                    float halfWidth, int r, int g, int b, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-4F) {
            return;
        }
        float nx = -dy / len * halfWidth;
        float ny = dx / len * halfWidth;
        vertex(consumer, pose, x0 - nx, y0 - ny, 0.0F, 0.0F, 0.0F, r, g, b, a);
        vertex(consumer, pose, x0 + nx, y0 + ny, 0.0F, 1.0F, 0.0F, r, g, b, a);
        vertex(consumer, pose, x1 + nx, y1 + ny, 0.0F, 1.0F, 1.0F, r, g, b, a);
        vertex(consumer, pose, x1 - nx, y1 - ny, 0.0F, 0.0F, 1.0F, r, g, b, a);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, int r, int g, int b, int a) {
        consumer.addVertex(pose.pose(), x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}
