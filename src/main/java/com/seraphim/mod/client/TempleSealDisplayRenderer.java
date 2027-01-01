package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.TempleSealDisplayEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// 圣印展示实体渲染：静态 3D 物品模型，保持与物品栏/手持/掉落外观一致
public class TempleSealDisplayRenderer extends EntityRenderer<TempleSealDisplayEntity> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/entity/solar_spirit.png");

    private final ItemRenderer itemRenderer;

    public TempleSealDisplayRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public ResourceLocation getTextureLocation(TempleSealDisplayEntity entity) {
        return TEXTURE;
    }

    @Override
    public void render(TempleSealDisplayEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        ItemStack stack = entity.getDisplayStack();
        if (stack.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        // 类似旋转展示框：以竖直轴匀速旋转并略微上浮展示
        poseStack.translate(0.0D, 0.3D, 0.0D);
        float angle = (entity.tickCount + partialTick) * 4.0F;
        poseStack.mulPose(Axis.YP.rotationDegrees(angle));
        poseStack.scale(0.9F, 0.9F, 0.9F);
        this.itemRenderer.renderStatic(stack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, buffer, entity.level(), entity.getId());
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }
}
