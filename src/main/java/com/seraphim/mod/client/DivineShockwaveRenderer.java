package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.DivineShockwaveEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class DivineShockwaveRenderer extends EntityRenderer<DivineShockwaveEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/divine_ring.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int SEGMENTS = 56;

    public DivineShockwaveRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(DivineShockwaveEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(DivineShockwaveEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        poseStack.pushPose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        PoseStack.Pose pose = poseStack.last();
        if (entity.getPhase() == DivineShockwaveEntity.PHASE_CHARGE) {
            this.renderChargeHalo(consumer, pose, age);
        } else {
            this.renderBurstWave(consumer, pose, age);
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    // 蓄力：贴地金色光环，半径 0.8 -> 8.0 格逐渐扩大，透明度渐显并带轻微脉动
    private void renderChargeHalo(VertexConsumer consumer, PoseStack.Pose pose, float age) {
        float progress = Mth.clamp(age / (float) SeraphimStats.DIVINE_SHOCKWAVE_HALO_LIFETIME_TICKS, 0.0F, 1.0F);
        float radius = 0.8F + (float) SeraphimStats.DIVINE_SHOCKWAVE_RADIUS * progress;
        float fade = 0.35F + 0.6F * progress;
        float pulse = 0.9F + 0.1F * Mth.sin(age * 0.6F);

        addGroundRing(consumer, pose, radius, 0.55F, 255, 236, 178, fade * pulse);
        addGroundRing(consumer, pose, radius + 0.45F, 0.35F, 255, 205, 120, fade * 0.55F * pulse);
        float innerAngle = age * 0.08F;
        addGroundRing(consumer, pose, radius * 0.68F, 0.28F, 255, 228, 160, fade * 0.45F, innerAngle);
        addGroundRing(consumer, pose, radius * 0.36F, 0.2F, 255, 242, 200, fade * 0.3F);
    }

    // 释放：快速向外扩散的厚环 + 次级拖尾环 + 垂直光幕，随后淡出
    private void renderBurstWave(VertexConsumer consumer, PoseStack.Pose pose, float age) {
        float progress = Mth.clamp(age / (float) SeraphimStats.DIVINE_SHOCKWAVE_BURST_LIFETIME_TICKS, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
        float radius = Math.max(0.6F, (float) SeraphimStats.DIVINE_SHOCKWAVE_RADIUS * eased);
        float fade = 1.0F - progress * progress;

        addGroundRing(consumer, pose, radius, 1.0F, 255, 244, 210, 0.95F * fade);
        addGroundRing(consumer, pose, radius * 0.78F, 0.5F, 255, 215, 140, 0.6F * fade);
        addVerticalCurtain(consumer, pose, radius, 2.4F, 255, 232, 170, 0.6F * fade);
        addVerticalCurtain(consumer, pose, radius * 0.78F, 1.2F, 255, 250, 230, 0.3F * fade);
    }

    private static void addGroundRing(VertexConsumer consumer, PoseStack.Pose pose, float radius, float thickness,
                                      int r, int g, int b, float alpha) {
        addGroundRing(consumer, pose, radius, thickness, r, g, b, alpha, 0.0F);
    }

    private static void addGroundRing(VertexConsumer consumer, PoseStack.Pose pose, float radius, float thickness,
                                      int r, int g, int b, float alpha, float angleOffset) {
        float inner = Math.max(0.05F, radius - thickness * 0.5F);
        float outer = radius + thickness * 0.5F;
        float y = 0.02F;
        int alphaInt = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        for (int i = 0; i < SEGMENTS; i++) {
            float u0 = i / (float) SEGMENTS;
            float u1 = (i + 1) / (float) SEGMENTS;
            double a0 = angleOffset + u0 * Math.PI * 2.0D;
            double a1 = angleOffset + u1 * Math.PI * 2.0D;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);
            vertex(consumer, pose, cos0 * inner, y, sin0 * inner, u0, 0.0F, r, g, b, alphaInt);
            vertex(consumer, pose, cos0 * outer, y, sin0 * outer, u0, 1.0F, r, g, b, alphaInt);
            vertex(consumer, pose, cos1 * outer, y, sin1 * outer, u1, 1.0F, r, g, b, alphaInt);
            vertex(consumer, pose, cos1 * inner, y, sin1 * inner, u1, 0.0F, r, g, b, alphaInt);
        }
    }

    private static void addVerticalCurtain(VertexConsumer consumer, PoseStack.Pose pose, float radius, float height,
                                           int r, int g, int b, float alpha) {
        int alphaBottom = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        for (int i = 0; i < SEGMENTS; i++) {
            float u0 = i / (float) SEGMENTS;
            float u1 = (i + 1) / (float) SEGMENTS;
            double a0 = u0 * Math.PI * 2.0D;
            double a1 = u1 * Math.PI * 2.0D;
            float cos0 = (float) Math.cos(a0);
            float sin0 = (float) Math.sin(a0);
            float cos1 = (float) Math.cos(a1);
            float sin1 = (float) Math.sin(a1);
            vertex(consumer, pose, cos0 * radius, 0.0F, sin0 * radius, u0, 0.0F, r, g, b, alphaBottom);
            vertex(consumer, pose, cos0 * radius, height, sin0 * radius, u0, 1.0F, r, g, b, 0);
            vertex(consumer, pose, cos1 * radius, height, sin1 * radius, u1, 1.0F, r, g, b, 0);
            vertex(consumer, pose, cos1 * radius, 0.0F, sin1 * radius, u1, 0.0F, r, g, b, alphaBottom);
        }
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, int r, int g, int b, int alpha) {
        consumer.addVertex(pose.pose(), x, y, z)
                .setColor(r, g, b, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
