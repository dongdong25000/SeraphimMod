package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.PlayerDarkGoldFeatherEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// 玩家技能羽毛渲染：复用 BOSS 羽毛的纯代码几何与旋转/摆动表现，不依赖模型或贴图
public class PlayerDarkGoldFeatherRenderer extends EntityRenderer<PlayerDarkGoldFeatherEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    public PlayerDarkGoldFeatherRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerDarkGoldFeatherEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlayerDarkGoldFeatherEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        Vec3 direction = entity.getRenderDirection(partialTick);
        Vector3f dir = new Vector3f((float) direction.x, (float) direction.y, (float) direction.z).normalize();
        float alpha = Mth.clamp((ticks + 0.5F) / 2.0F, 0.25F, 1.0F);

        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), dir));
        float phase = entity.getId() * 0.73F;
        float spin = entity.getId() * 41.0F + ticks * 8.5F;
        poseStack.mulPose(new Quaternionf().rotationAxis(spin * Mth.DEG_TO_RAD, 0.0F, 1.0F, 0.0F));
        poseStack.translate(Mth.sin(ticks * 0.42F + phase) * 0.035F,
                Mth.sin(ticks * 0.31F + phase * 1.7F) * 0.018F,
                Mth.cos(ticks * 0.37F + phase) * 0.035F);

        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());
        DarkGoldGeometry.renderFeather(poseStack.last(), consumer, alpha);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
