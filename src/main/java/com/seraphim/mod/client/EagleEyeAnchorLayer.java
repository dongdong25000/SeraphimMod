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

// 捕获第三阶段鹰头骨骼 head_right 的模型空间绝对矩阵，供「鹰首·万目天视」眼轮与射线精确锚定鹰头动画
public class EagleEyeAnchorLayer extends GeoRenderLayer<SeraphimPhase3Entity> {
    public static final String EAGLE_HEAD_BONE = "head_right";

    private final Matrix4f headMatrix = new Matrix4f();
    private boolean captured;

    public EagleEyeAnchorLayer(GeoRenderer<SeraphimPhase3Entity> renderer) {
        super(renderer);
    }

    public void beginFrame() {
        this.captured = false;
    }

    public boolean hasHeadMatrix() {
        return this.captured;
    }

    public Matrix4f getHeadMatrix() {
        return this.headMatrix;
    }

    @Override
    public void renderForBone(PoseStack poseStack, SeraphimPhase3Entity animatable, GeoBone bone, RenderType renderType,
                              MultiBufferSource bufferSource, VertexConsumer buffer, float partialTick,
                              int packedLight, int packedOverlay) {
        if (animatable.getEagleEyeSkillTicks() > 0 && EAGLE_HEAD_BONE.equals(bone.getName())) {
            this.headMatrix.set(poseStack.last().pose());
            this.captured = true;
        }
    }
}
