package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.DaggerProjectionEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// 匕首投影渲染：刀身沿下落方向竖直朝下，不渲染名称
public class DaggerProjectionRenderer extends EntityRenderer<DaggerProjectionEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/blood_slash.png");

    public DaggerProjectionRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(DaggerProjectionEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(DaggerProjectionEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        Vec3 movement = entity.getDeltaMovement();
        Vector3f direction = movement.lengthSqr() > 1.0E-6D
                ? new Vector3f((float) movement.x, (float) movement.y, (float) movement.z).normalize()
                : new Vector3f(0.0F, -1.0F, 0.0F);
        poseStack.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), direction));
        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());
        BloodDaggerGeometry.render(poseStack.last(), consumer, 1.0F, 1.0F,
                BloodDaggerGeometry.CORE_COLOR, BloodDaggerGeometry.EDGE_COLOR);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
