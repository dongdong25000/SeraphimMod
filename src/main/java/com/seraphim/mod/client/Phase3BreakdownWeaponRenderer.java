package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seraphim.mod.entity.Phase3BreakdownWeaponEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Axis;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

// 独立武器实体渲染器：以武器在二阶段绑定姿态下的模型中心作为实体原点，叠加翻滚/俯仰/落地倒平与下沉淡出
public class Phase3BreakdownWeaponRenderer extends GeoEntityRenderer<Phase3BreakdownWeaponEntity> {
    public Phase3BreakdownWeaponRenderer(EntityRendererProvider.Context context) {
        super(context, new Phase3BreakdownWeaponModel());
        this.shadowRadius = 0.35F;
        this.addRenderLayer(new Phase3BreakdownWeaponLayer(this));
    }

    @Override
    public RenderType getRenderType(Phase3BreakdownWeaponEntity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(Phase3BreakdownWeaponEntity animatable, float partialTick, int packedLight) {
        int alpha = Math.max(0, Math.min(255, Math.round(animatable.getSyncedAlpha() * 255.0F)));
        return Color.ofARGB(alpha, 255, 255, 255);
    }

    @Override
    protected void applyRotations(Phase3BreakdownWeaponEntity animatable, PoseStack poseStack,
                                  float ageInTicks, float rotationYaw, float partialTick) {
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - animatable.getRenderYaw(partialTick)));
        poseStack.mulPose(Axis.XP.rotationDegrees(animatable.getRenderPitch(partialTick)));
        poseStack.mulPose(Axis.ZP.rotationDegrees(animatable.getRenderRoll(partialTick)));
        Vec3 center = animatable.getLocalCenterBlocks();
        poseStack.translate(-center.x, -center.y, -center.z);
    }
}
