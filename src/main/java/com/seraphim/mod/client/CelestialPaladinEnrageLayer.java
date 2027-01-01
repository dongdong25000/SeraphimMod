package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

// 狂暴状态头部骨骼层：在 head 骨骼空间绘制金色眼芒几何，使其随头部动画严格对齐
public class CelestialPaladinEnrageLayer extends GeoRenderLayer<CelestialPaladinEntity> {
    public static final String HEAD_BONE = "head";

    public CelestialPaladinEnrageLayer(GeoRenderer<CelestialPaladinEntity> renderer) {
        super(renderer);
    }

    @Override
    public void renderForBone(PoseStack poseStack, CelestialPaladinEntity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (!animatable.isEnraged() || !animatable.isAlive() || !HEAD_BONE.equals(bone.getName())) {
            return;
        }
        float timeSec = (animatable.tickCount + partialTick) / 20.0F;
        VertexConsumer glow = bufferSource.getBuffer(RenderType.dragonRays());
        CelestialPaladinEnrageGeometry.renderEyes(poseStack.last(), glow, timeSec, 1.0F);
    }
}
