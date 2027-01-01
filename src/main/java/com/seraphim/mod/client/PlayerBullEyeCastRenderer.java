package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerBullEyeCastEntity;
import com.seraphim.mod.entity.SeraphimPhase3BullEyeSkillController.BullEyeState;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// 玩家「牛面头颅」渲染：复用 BOSS 第三阶段完全相同的 BullEyeGeometry，
// 实体位置每刻同步到玩家胸口锚点，朝向为技能平滑后的 yaw/pitch
public class PlayerBullEyeCastRenderer extends EntityRenderer<PlayerBullEyeCastEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/solar_spirit.png");

    public PlayerBullEyeCastRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerBullEyeCastEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlayerBullEyeCastEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        if (entity.getBullEyeState() == BullEyeState.IDLE) {
            return;
        }
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.rotLerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.pushPose();
        BullEyeGeometry.renderPlayer(entity, yaw, pitch, partialTick, poseStack, bufferSource);
        poseStack.popPose();
    }
}
