package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.Color;

// 第一阶段阶段结束动画期间的躯体自发光脉冲层（仅转换状态渲染，无粒子）
public class PhaseBreakGlowLayer extends GeoRenderLayer<SeraphimEntity> {
    public PhaseBreakGlowLayer(GeoRenderer<SeraphimEntity> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, SeraphimEntity animatable, BakedGeoModel bakedModel, RenderType renderType,
                       MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick, int packedLight,
                       int packedOverlay) {
        if (animatable.getPhaseState() != SeraphimEntity.PhaseState.PHASE1_TRANSITION) {
            return;
        }
        float p = SeraphimRenderer.phaseProgress(animatable, partialTick);
        float pulse = 0.5F + 0.5F * Mth.sin(p * Mth.PI * 12.0F);
        float appear = Mth.clamp(p / 0.12F, 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp((p - 0.88F) / 0.12F, 0.0F, 1.0F);
        float alpha = (0.16F + 0.42F * pulse) * appear * fadeOut;
        if (alpha <= 0.004F) {
            return;
        }
        float heat = Mth.clamp(p / 0.75F, 0.0F, 1.0F);
        // 早期金红脉冲，后段转炽白
        float r = 1.0F;
        float g = Mth.lerp(heat, Mth.lerp(pulse, 0.45F, 0.72F), Mth.lerp(pulse, 0.72F, 0.98F));
        float b = Mth.lerp(heat, Mth.lerp(pulse, 0.25F, 0.40F), Mth.lerp(pulse, 0.50F, 0.95F));
        int argb = Color.ofRGBA(r, g, b, Mth.clamp(alpha, 0.0F, 1.0F)).getColor();

        ResourceLocation texture = this.getTextureResource(animatable);
        RenderType glowType = RenderType.entityTranslucentEmissive(texture);
        VertexConsumer glowBuffer = bufferSource.getBuffer(glowType);
        this.renderer.reRender(bakedModel, poseStack, bufferSource, animatable, glowType, glowBuffer,
                partialTick, packedLight, packedOverlay, argb);
    }
}
