package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.List;

// 第三阶段死亡演出客户端骨骼消散：六翼按下层→中层→上层由翼尖向翼根缩放消散，随后光环缩小消失；每帧先重置共享模型骨骼状态
public class Phase3DeathRenderLayer extends GeoRenderLayer<SeraphimPhase3Entity> {
    private record BoneFade(String boneName, int startTick, int endTick) {}

    private static final List<BoneFade> DEATH_FADES = List.of(
            new BoneFade("wing_lower_left", SeraphimStats.PHASE3_DEATH_WING_LOWER_START, SeraphimStats.PHASE3_DEATH_WING_LOWER_END),
            new BoneFade("wing_lower_right", SeraphimStats.PHASE3_DEATH_WING_LOWER_START, SeraphimStats.PHASE3_DEATH_WING_LOWER_END),
            new BoneFade("wing_middle_left", SeraphimStats.PHASE3_DEATH_WING_MIDDLE_START, SeraphimStats.PHASE3_DEATH_WING_MIDDLE_END),
            new BoneFade("wing_middle_right", SeraphimStats.PHASE3_DEATH_WING_MIDDLE_START, SeraphimStats.PHASE3_DEATH_WING_MIDDLE_END),
            new BoneFade("wing_upper_left", SeraphimStats.PHASE3_DEATH_WING_UPPER_START, SeraphimStats.PHASE3_DEATH_WING_UPPER_END),
            new BoneFade("wing_upper_right", SeraphimStats.PHASE3_DEATH_WING_UPPER_START, SeraphimStats.PHASE3_DEATH_WING_UPPER_END),
            new BoneFade("wing_root_clasp_lower_left", SeraphimStats.PHASE3_DEATH_CLASP_LOWER_START, SeraphimStats.PHASE3_DEATH_CLASP_LOWER_END),
            new BoneFade("wing_root_clasp_lower_right", SeraphimStats.PHASE3_DEATH_CLASP_LOWER_START, SeraphimStats.PHASE3_DEATH_CLASP_LOWER_END),
            new BoneFade("wing_root_clasp_middle_left", SeraphimStats.PHASE3_DEATH_CLASP_MIDDLE_START, SeraphimStats.PHASE3_DEATH_CLASP_MIDDLE_END),
            new BoneFade("wing_root_clasp_middle_right", SeraphimStats.PHASE3_DEATH_CLASP_MIDDLE_START, SeraphimStats.PHASE3_DEATH_CLASP_MIDDLE_END),
            new BoneFade("wing_root_clasp_upper_left", SeraphimStats.PHASE3_DEATH_CLASP_UPPER_START, SeraphimStats.PHASE3_DEATH_CLASP_UPPER_END),
            new BoneFade("wing_root_clasp_upper_right", SeraphimStats.PHASE3_DEATH_CLASP_UPPER_START, SeraphimStats.PHASE3_DEATH_CLASP_UPPER_END),
            new BoneFade("halo", SeraphimStats.PHASE3_DEATH_HALO_FADE_START, SeraphimStats.PHASE3_DEATH_HALO_FADE_END)
    );

    public Phase3DeathRenderLayer(GeoRenderer<SeraphimPhase3Entity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, SeraphimPhase3Entity animatable, BakedGeoModel bakedModel,
                          RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                          float partialTick, int packedLight, int packedOverlay) {
        resetBones(bakedModel.topLevelBones());
        if (!animatable.isPhase3DeathActive()) {
            return;
        }
        float ticks = Math.min(animatable.getPhase3DeathTicks() + partialTick,
                SeraphimStats.PHASE3_DEATH_TOTAL_TICKS);
        for (BoneFade fade : DEATH_FADES) {
            applyFade(bakedModel, fade, ticks);
        }
    }

    private void resetBones(List<GeoBone> bones) {
        for (GeoBone bone : bones) {
            bone.setScaleX(1.0F);
            bone.setScaleY(1.0F);
            bone.setScaleZ(1.0F);
            bone.setHidden(false);
            bone.setChildrenHidden(false);
            resetBones(bone.getChildBones());
        }
    }

    private void applyFade(BakedGeoModel model, BoneFade fade, float ticks) {
        float scale = 1.0F;
        if (ticks >= fade.endTick()) {
            scale = 0.0F;
        } else if (ticks > fade.startTick()) {
            float t = (ticks - fade.startTick()) / (float) Math.max(1, fade.endTick() - fade.startTick());
            t = Math.max(0.0F, Math.min(1.0F, t));
            float eased = t * t * (3.0F - 2.0F * t);
            scale = 1.0F - eased;
        }
        float finalScale = scale;
        boolean hidden = scale <= 0.02F;
        model.getBone(fade.boneName()).ifPresent(bone -> setBoneState(bone, finalScale, hidden));
    }

    private void setBoneState(GeoBone bone, float scale, boolean hidden) {
        float s = hidden ? 0.001F : Math.max(0.001F, scale);
        bone.setScaleX(s);
        bone.setScaleY(s);
        bone.setScaleZ(s);
        bone.setHidden(hidden);
        // setHidden(true) 会连带隐藏子骨骼，这里显式恢复子骨骼遍历
        bone.setChildrenHidden(false);
    }
}
