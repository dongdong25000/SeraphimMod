package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

public class SeraphimRenderer extends GeoEntityRenderer<SeraphimEntity> {
    private static final float HALF_SQRT_3 = (float) (Math.sqrt(3.0D) / 2.0D);

    public SeraphimRenderer(EntityRendererProvider.Context context) {
        super(context, new SeraphimModel());
        this.shadowRadius = 2.0F;
        this.addRenderLayer(new PhaseBreakGlowLayer(this));
    }

    @Override
    public void render(SeraphimEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (entity.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION) {
            renderDeathRays(entity, partialTick, poseStack, bufferSource);
        }
    }

    // 仿末影龙死亡：躯体中心向四周迸发的随机旋转三角光锥（自定义几何，非粒子、非模型贴图）
    private static void renderDeathRays(SeraphimEntity entity, float partialTick, PoseStack poseStack,
                                        MultiBufferSource bufferSource) {
        float progress = phaseProgress(entity, partialTick);
        if (progress <= 0.0F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.0F, entity.getBbHeight() * 0.48F, 0.0F);
        renderRays(poseStack, progress, bufferSource.getBuffer(RenderType.dragonRays()));
        renderRays(poseStack, progress, bufferSource.getBuffer(RenderType.dragonRaysDepth()));
        poseStack.popPose();
    }

    private static void renderRays(PoseStack poseStack, float progress, VertexConsumer consumer) {
        poseStack.pushPose();
        float late = progress > 0.8F ? (progress - 0.8F) / 0.2F : 0.0F;
        late = Math.min(1.0F, late);
        int apexColor = FastColor.ARGB32.colorFromFloat(1.0F, 1.0F - late, 1.0F, 1.0F);
        int rimColor = FastColor.ARGB32.color(0, 255, 0, 255);
        RandomSource random = RandomSource.create(432L);
        Vector3f origin = new Vector3f();
        Vector3f v1 = new Vector3f();
        Vector3f v2 = new Vector3f();
        Vector3f v3 = new Vector3f();
        Quaternionf rotation = new Quaternionf();
        int rayCount = Mth.floor((progress + progress * progress) * 0.5F * 60.0F);
        for (int i = 0; i < rayCount; ++i) {
            rotation.rotationXYZ(random.nextFloat() * ((float) Math.PI * 2F),
                    random.nextFloat() * ((float) Math.PI * 2F),
                    random.nextFloat() * ((float) Math.PI * 2F));
            rotation.rotateXYZ(random.nextFloat() * ((float) Math.PI * 2F),
                    random.nextFloat() * ((float) Math.PI * 2F),
                    random.nextFloat() * ((float) Math.PI * 2F) + progress * ((float) Math.PI * 0.5F));
            poseStack.mulPose(rotation);
            float length = random.nextFloat() * 20.0F + 5.0F + late * 10.0F;
            float width = random.nextFloat() * 2.0F + 1.0F + late * 2.0F;
            v1.set(-HALF_SQRT_3 * width, length, -0.5F * width);
            v2.set(HALF_SQRT_3 * width, length, -0.5F * width);
            v3.set(0.0F, length, width);
            PoseStack.Pose pose = poseStack.last();
            consumer.addVertex(pose, origin).setColor(apexColor);
            consumer.addVertex(pose, v1).setColor(rimColor);
            consumer.addVertex(pose, v2).setColor(rimColor);
            consumer.addVertex(pose, origin).setColor(apexColor);
            consumer.addVertex(pose, v2).setColor(rimColor);
            consumer.addVertex(pose, v3).setColor(rimColor);
            consumer.addVertex(pose, origin).setColor(apexColor);
            consumer.addVertex(pose, v3).setColor(rimColor);
            consumer.addVertex(pose, v1).setColor(rimColor);
            consumer.addVertex(pose, origin).setColor(apexColor);
            consumer.addVertex(pose, v1).setColor(rimColor);
            consumer.addVertex(pose, v2).setColor(rimColor);
        }
        poseStack.popPose();
    }

    // 转换期间禁用受击/死亡红闪叠加层（原版死亡侧倒由 deathTime 驱动，转换期间保持 0）
    @Override
    public int getPackedOverlay(SeraphimEntity animatable, float u, float partialTick) {
        if (animatable.getPhaseState() == SeraphimEntity.PhaseState.PHASE1_TRANSITION) {
            return OverlayTexture.NO_OVERLAY;
        }
        return super.getPackedOverlay(animatable, u, partialTick);
    }

    static float phaseProgress(SeraphimEntity entity, float partialTick) {
        return Mth.clamp((entity.getPhaseProgress() + partialTick) / (float) SeraphimStats.PHASE1_END_ANIM_TICKS,
                0.0F, 1.0F);
    }

    // 第一阶段阶段转换期间：躯体材质在炽白金红间高频明灭，末段冲向炽白（仿末影龙死亡观感）
    @Override
    public Color getRenderColor(SeraphimEntity animatable, float partialTick, int packedLight) {
        Color base = super.getRenderColor(animatable, partialTick, packedLight);
        if (animatable.getPhaseState() != SeraphimEntity.PhaseState.PHASE1_TRANSITION) {
            return base;
        }
        float p = phaseProgress(animatable, partialTick);
        float pulse = 0.5F + 0.5F * Mth.sin(p * Mth.PI * 12.0F);
        float heat = Mth.clamp(p / 0.75F, 0.0F, 1.0F);
        float r = base.getRedFloat();
        float g = Mth.lerp(heat, base.getGreenFloat(), Mth.lerp(pulse, 0.45F, 0.92F));
        float b = Mth.lerp(heat, base.getBlueFloat(), Mth.lerp(pulse, 0.30F, 0.62F));
        float white = Mth.clamp((p - 0.80F) / 0.20F, 0.0F, 1.0F);
        g = Mth.lerp(white, g, 1.0F);
        b = Mth.lerp(white, b, 0.95F);
        return Color.ofRGBA(Mth.clamp(r, 0.0F, 1.0F), Mth.clamp(g, 0.0F, 1.0F),
                Mth.clamp(b, 0.0F, 1.0F), base.getAlphaFloat());
    }
}
