package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerThrownBloodDaggerEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// 玩家投掷鲜血匕首渲染：刀身沿飞行方向对齐，命中后由核心匕首渲染接管
public class PlayerThrownBloodDaggerRenderer extends EntityRenderer<PlayerThrownBloodDaggerEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/blood_slash.png");

    public PlayerThrownBloodDaggerRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerThrownBloodDaggerEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlayerThrownBloodDaggerEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        Vec3 movement = entity.getDeltaMovement();
        if (movement.lengthSqr() > 1.0E-6D) {
            Vector3f direction = new Vector3f((float) movement.x, (float) movement.y, (float) movement.z).normalize();
            poseStack.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), direction));
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());
        BloodDaggerGeometry.render(poseStack.last(), consumer, 1.15F, 1.0F,
                BloodDaggerGeometry.CORE_COLOR, BloodDaggerGeometry.EDGE_COLOR);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
