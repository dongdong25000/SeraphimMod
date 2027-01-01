package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

// 捕获第三阶段牛头骨骼 bull_head 的模型空间矩阵，供「牛眼·混沌虹蚀」胸口牛眼几何精确锚定模型动画
public class BullEyeAnchorLayer extends GeoRenderLayer<SeraphimPhase3Entity> {
    public static final String BULL_HEAD_BONE = "bull_head";

    private final Matrix4f bullHeadMatrix = new Matrix4f();
    private boolean captured;

    public BullEyeAnchorLayer(GeoRenderer<SeraphimPhase3Entity> renderer) {
        super(renderer);
    }

    public void beginFrame() {
        this.captured = false;
    }

    public boolean hasBullHeadMatrix() {
        return this.captured;
    }

    public Matrix4f getBullHeadMatrix() {
        return this.bullHeadMatrix;
    }

    @Override
    public void renderForBone(PoseStack poseStack, SeraphimPhase3Entity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (animatable.getBullEyeSkillState() != 0 && BULL_HEAD_BONE.equals(bone.getName())) {
            this.bullHeadMatrix.set(poseStack.last().pose());
            this.captured = true;
        }
    }
}
