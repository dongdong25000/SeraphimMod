package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;

// 玩家六翼渲染层：仅在服务端通知的技能窗口内出现，三对暗金羽翼展开、扇动并在末段淡出
public class PlayerSeraphimWingLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public PlayerSeraphimWingLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                       AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        float alpha = PlayerWingAnimationClient.getAlpha(player, partialTick);
        if (alpha <= 0.001F) {
            return;
        }
        float age = PlayerWingAnimationClient.getAge(player, partialTick);
        if (age < 0.0F) {
            return;
        }
        float unfold = Mth.clamp(age / 4.0F, 0.0F, 1.0F);
        // 实体渲染器会先 translate 到实体脚底，再 scale(-1,-1,1) 并 translate(0,-1.501,0)；
        // 因此此处模型空间：+Y 向下，-Y 向上，+Z 为玩家背后，肩颈处 y=0、脚底 y=1.5
        float flapPhase = age * 0.9F;
        float flap = Mth.sin(flapPhase) * 11.0F;
        float sweep = 16.0F + Mth.cos(flapPhase) * 4.0F;
        VertexConsumer consumer = buffer.getBuffer(RenderType.dragonRays());

        poseStack.pushPose();
        // 三对羽翼沿肩胛到后背依次排布，翼根位于身体背面 z=0.125 之后
        for (int layer = 0; layer < 3; ++layer) {
            float rootY = 0.08F + layer * 0.085F;
            float rootZ = 0.16F + layer * 0.02F;
            float baseSpread = 34.0F + layer * 14.0F;
            float scale = 2.25F - layer * 0.22F;
            for (int sideIndex = 0; sideIndex < 2; ++sideIndex) {
                float side = sideIndex == 0 ? 1.0F : -1.0F;
                poseStack.pushPose();
                poseStack.translate(side * 0.08F, rootY, rootZ);
                for (int i = 0; i < 5; ++i) {
                    poseStack.pushPose();
                    // 羽片从内向外展开：内层最竖直、外层最平展，扇动时整对羽翼同步张开/收拢
                    float spread = (baseSpread + i * 6.0F) * unfold + flap * (0.6F + i * 0.12F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F + side * spread));
                    poseStack.mulPose(Axis.XP.rotationDegrees(sweep));
                    float featherScale = scale * (0.84F + i * 0.06F) * (0.55F + 0.45F * unfold);
                    poseStack.scale(featherScale, featherScale, featherScale);
                    // 羽毛几何以中段为原点（-0.36~0.43），平移使羽根落在翼根枢轴上
                    poseStack.translate(0.0F, 0.36F, 0.0F);
                    DarkGoldGeometry.renderFeather(poseStack.last(), consumer, alpha * (0.92F - i * 0.08F));
                    poseStack.popPose();
                }
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }
}
