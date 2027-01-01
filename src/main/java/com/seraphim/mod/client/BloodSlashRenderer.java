package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.BloodSlashEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class BloodSlashRenderer extends EntityRenderer<BloodSlashEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/blood_slash.png");
    private static final int SEGMENTS = 16;
    private static final double SPAN = Math.toRadians(44.0D);
    private static final double RADIUS = 2.2D;
    private static final double BOW = 0.55D;
    private static final float TILT_DEGREES = -16.0F;
    private static final int FULL_BRIGHT = 0xF000F0;
    // 从外到内的三层：半径、顶点颜色(ARGB 分量)
    private static final double[] RING_RADIUS_OFFSET = {0.0D, 0.17D, 0.36D};
    private static final float[] RING_V = {0.0F, 0.5F, 1.0F};
    private static final int[][] RING_COLOR = {
            {150, 10, 20, 30},
            {255, 110, 100, 235},
            {150, 0, 15, 25}
    };

    public BloodSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(BloodSlashEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(BloodSlashEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float progress = Mth.clamp((entity.tickCount + partialTick) / (float) SeraphimStats.BLOOD_SLASH_LIFETIME_TICKS, 0.0F, 1.0F);
        float grow = 0.8F + 0.35F * progress;
        float fade = 1.0F - progress * progress;
        float scale = grow * (entity.isEnhanced() ? (float) SeraphimStats.BLOOD_SLASH_PHASE2_SCALE : 1.0F);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(entity.getXRot()));
        poseStack.mulPose(Axis.ZP.rotationDegrees(TILT_DEGREES));
        poseStack.scale(scale, scale, scale);

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        double arcOffsetX = RADIUS * Math.cos(SPAN);

        for (int ring = 0; ring < RING_RADIUS_OFFSET.length - 1; ring++) {
            double radiusOuter = RADIUS - RING_RADIUS_OFFSET[ring];
            double radiusInner = RADIUS - RING_RADIUS_OFFSET[ring + 1];
            float vOuter = RING_V[ring];
            float vInner = RING_V[ring + 1];
            int[] colorOuter = RING_COLOR[ring];
            int[] colorInner = RING_COLOR[ring + 1];
            for (int i = 0; i < SEGMENTS; i++) {
                float u0 = i / (float) SEGMENTS;
                float u1 = (i + 1) / (float) SEGMENTS;
                double a0 = -SPAN + 2.0D * SPAN * u0;
                double a1 = -SPAN + 2.0D * SPAN * u1;
                double bow0 = BOW * (1.0D - (a0 / SPAN) * (a0 / SPAN));
                double bow1 = BOW * (1.0D - (a1 / SPAN) * (a1 / SPAN));
                double sin0 = Math.sin(a0);
                double cos0 = Math.cos(a0);
                double sin1 = Math.sin(a1);
                double cos1 = Math.cos(a1);

                vertex(consumer, pose, cos0 * radiusOuter - arcOffsetX, sin0 * radiusOuter, bow0, u0, vOuter, colorOuter, fade);
                vertex(consumer, pose, cos1 * radiusOuter - arcOffsetX, sin1 * radiusOuter, bow1, u1, vOuter, colorOuter, fade);
                vertex(consumer, pose, cos1 * radiusInner - arcOffsetX, sin1 * radiusInner, bow1, u1, vInner, colorInner, fade);
                vertex(consumer, pose, cos0 * radiusInner - arcOffsetX, sin0 * radiusInner, bow0, u0, vInner, colorInner, fade);
            }
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, double x, double y, double z,
                               float u, float v, int[] color, float fade) {
        int alpha = Math.min(255, Math.round(color[3] * fade));
        consumer.addVertex(pose.pose(), (float) x, (float) y, (float) z)
                .setColor(color[0], color[1], color[2], alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0.0F, 0.0F, 1.0F);
    }
}
