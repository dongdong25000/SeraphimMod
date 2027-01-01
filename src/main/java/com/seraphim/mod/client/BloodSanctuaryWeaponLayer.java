package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

// 强化状态武器切换：仅隐藏右手鲜血匕首骨骼，保留左手原有的唯一一根太阳权杖，由双手动画握住
public class BloodSanctuaryWeaponLayer extends GeoRenderLayer<SeraphimEntity> {
    private static final String[] DAGGER_BONES = {
            "blood_dagger_blade", "blood_dagger_crossguard", "blood_dagger_grip"
    };

    public BloodSanctuaryWeaponLayer(GeoRenderer<SeraphimEntity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, SeraphimEntity animatable, BakedGeoModel bakedModel,
                          RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                          float partialTick, int packedLight, int packedOverlay) {
        // 崩解演出期间由 Phase3BreakdownRenderLayer 接管武器骨骼显隐，避免强化状态层把已脱落的匕首重新显示
        if (animatable.isPhase3BreakdownActive()) {
            return;
        }
        boolean enhanced = animatable.isPhase2() && animatable.isBloodSanctuaryActive();
        for (String name : DAGGER_BONES) {
            bakedModel.getBone(name).ifPresent(bone -> bone.setHidden(enhanced));
        }
    }
}
