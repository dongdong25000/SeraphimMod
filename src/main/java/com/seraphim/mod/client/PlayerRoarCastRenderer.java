package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.PlayerRoarCastEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// 玩家「狮面首头颅」渲染：复用与 BOSS 第三阶段完全相同的 RoarLionGeometry，
// 实体每刻同步到玩家脚底位置与视角，EntityRenderDispatcher 已平移到实体插值位置，这里只传同步状态参数
public class PlayerRoarCastRenderer extends EntityRenderer<PlayerRoarCastEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/solar_spirit.png");

    public PlayerRoarCastRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(PlayerRoarCastEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(PlayerRoarCastEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        var state = entity.getRoarState();
        if (state == com.seraphim.mod.entity.SeraphimPhase3RoarSkillController.RoarState.IDLE) {
            return;
        }
        float yaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.rotLerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.pushPose();
        RoarLionGeometry.render(entity.getId(), state, yaw, pitch, entity.getRoarStateTicks(),
                entity.tickCount + partialTick, entity.getPosition(partialTick), partialTick,
                (float) PlayerRoarCastEntity.LION_CENTER_Y, (float) PlayerRoarCastEntity.LION_CENTER_Z,
                poseStack, bufferSource);
        poseStack.popPose();
    }
}
