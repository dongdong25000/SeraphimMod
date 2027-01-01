package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.EagleEyeLayout;
import com.seraphim.mod.entity.PlayerEagleEyeCastEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// 玩家鹰面头颅「鹰首·万目天视」渲染：复用与 BOSS 完全相同的 EagleEyeGeometry，
// 以实体位置（玩家眼睛位置）为眼轮中心、玩家水平朝向为基准，按与 BOSS 模型一致的坐标约定绘制
public class PlayerEagleEyeCastRenderer extends EntityRenderer<PlayerEagleEyeCastEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/solar_spirit.png");

    public PlayerEagleEyeCastRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerEagleEyeCastEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlayerEagleEyeCastEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        if (entity.getEagleEyeSkillTicks() <= 0) {
            return;
        }
        // EntityRenderDispatcher 已把 poseStack 平移到实体位置（玩家眼睛处），此处只负责朝向与模型空间原点修正
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        poseStack.pushPose();
        // 与 EagleEyeLayout.playerEyeCenterWorld 及 BOSS 模型空间坐标约定保持一致（局部 +X 对应世界 -X）
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        poseStack.translate(-EagleEyeLayout.WHEEL_CENTER_X, -EagleEyeLayout.WHEEL_CENTER_Y,
                -EagleEyeLayout.WHEEL_CENTER_Z);
        EagleEyeGeometry.render(entity, partialTick, poseStack, bufferSource);
        poseStack.popPose();
    }
}
