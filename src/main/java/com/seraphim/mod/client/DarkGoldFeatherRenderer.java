package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.DarkGoldFeatherEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// 暗金羽毛纯代码几何渲染：羽尖沿飞行方向，绕自身轴线缓慢旋转并轻微摆动，不依赖任何模型/贴图
public class DarkGoldFeatherRenderer extends EntityRenderer<DarkGoldFeatherEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/dark_gold_feather.png");

    public DarkGoldFeatherRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(DarkGoldFeatherEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(DarkGoldFeatherEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        float ticks = entity.tickCount + partialTick;
        Vec3 direction = entity.getRenderDirection(partialTick);
        Vector3f dir = new Vector3f((float) direction.x, (float) direction.y, (float) direction.z).normalize();
        float alpha = Mth.clamp((ticks + 0.5F) / 2.0F, 0.25F, 1.0F);

        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), dir));
        // 绕羽轴（局部 Y）缓慢旋转 + 轻微横向摆动，每片按实体 ID 错开相位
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
