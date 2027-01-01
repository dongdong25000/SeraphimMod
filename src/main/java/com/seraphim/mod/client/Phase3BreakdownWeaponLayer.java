package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.Phase3BreakdownWeaponEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.List;
import java.util.Set;

// 仅显示对应武器骨骼：GeckoLib 中隐藏父骨骼只隐藏其自身方块，不隐藏子骨骼，因此隐藏其余全部骨骼即可完整保留原模型中的武器部分
public class Phase3BreakdownWeaponLayer extends GeoRenderLayer<Phase3BreakdownWeaponEntity> {
    private static final Set<String> DAGGER_BONES = Set.of(
            "blood_dagger_blade", "blood_dagger_crossguard", "blood_dagger_grip"
    );
    private static final Set<String> STAFF_BONES = Set.of("sun_scepter_shaft");

    public Phase3BreakdownWeaponLayer(GeoRenderer<Phase3BreakdownWeaponEntity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, Phase3BreakdownWeaponEntity animatable, BakedGeoModel bakedModel,
                          RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                          float partialTick, int packedLight, int packedOverlay) {
        Set<String> visible = animatable.getKind() == Phase3BreakdownWeaponEntity.KIND_DAGGER
                ? DAGGER_BONES : STAFF_BONES;
        hideExcept(bakedModel.topLevelBones(), visible);
    }

    private void hideExcept(List<GeoBone> bones, Set<String> visible) {
        for (GeoBone bone : bones) {
            boolean show = visible.contains(bone.getName());
            bone.setScaleX(1.0F);
            bone.setScaleY(1.0F);
            bone.setScaleZ(1.0F);
            // setHidden(true) 会连带隐藏子骨骼；武器骨骼的祖先骨骼需要保持子骨骼遍历可达
            bone.setHidden(!show);
            bone.setChildrenHidden(false);
            hideExcept(bone.getChildBones(), visible);
        }
    }
}
