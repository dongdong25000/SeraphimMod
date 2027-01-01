package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.CoreDaggerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;

// 核心匕首渲染：垂直悬浮的猩红匕首几何体，带轻微脉动光晕，销毁时淡出；名称由原版 EntityRenderer.renderNameTag 绘制
public class CoreDaggerRenderer extends EntityRenderer<CoreDaggerEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/blood_slash.png");

    public CoreDaggerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(CoreDaggerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(CoreDaggerEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float age = entity.tickCount + partialTick;
        float alpha = entity.isDeadOrDying()
                ? Mth.clamp(1.0F - (entity.deathTime + partialTick) / 20.0F, 0.0F, 1.0F)
                : 1.0F;
        if (alpha <= 0.0F) {
            return;
        }
        float pulse = 1.0F + 0.06F * Mth.sin(age * 0.35F);
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.65F, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(age * 2.5F));
        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());
        poseStack.scale(1.5F * pulse, 1.5F * pulse, 1.5F * pulse);
        BloodDaggerGeometry.render(poseStack.last(), consumer, 1.0F, alpha,
                BloodDaggerGeometry.CORE_COLOR, BloodDaggerGeometry.EDGE_COLOR);
        poseStack.scale(1.35F, 1.35F, 1.35F);
        BloodDaggerGeometry.render(poseStack.last(), consumer, 1.0F, alpha * 0.35F,
                0xFFFF8A92, BloodDaggerGeometry.EDGE_COLOR);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
