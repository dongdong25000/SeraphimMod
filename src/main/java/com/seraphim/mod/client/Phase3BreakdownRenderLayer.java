package com.seraphim.mod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.List;

// 二阶段→三阶段崩解客户端表现：按服务端同步的崩解刻数逐骨骼缩放隐藏，实现从远端向近端的连续消散；武器骨骼在对应手部开始消散时隐藏并交给独立武器实体渲染
public class Phase3BreakdownRenderLayer extends GeoRenderLayer<SeraphimEntity> {
    private record BoneFade(String boneName, int startTick, int endTick) {}

    private static final List<BoneFade> LIMB_FADES = List.of(
            // 右臂（持匕首手）：手 → 前臂 → 上臂
            new BoneFade("hand_right", SeraphimStats.BREAKDOWN_HAND_RIGHT_START, SeraphimStats.BREAKDOWN_HAND_RIGHT_END),
            new BoneFade("arm_fore_right", SeraphimStats.BREAKDOWN_FORE_RIGHT_START, SeraphimStats.BREAKDOWN_FORE_RIGHT_END),
            new BoneFade("arm_upper_right", SeraphimStats.BREAKDOWN_UPPER_RIGHT_START, SeraphimStats.BREAKDOWN_UPPER_RIGHT_END),
            // 左臂（持太阳权杖手）：手 → 前臂 → 上臂
            new BoneFade("hand_left", SeraphimStats.BREAKDOWN_HAND_LEFT_START, SeraphimStats.BREAKDOWN_HAND_LEFT_END),
            new BoneFade("arm_fore_left", SeraphimStats.BREAKDOWN_FORE_LEFT_START, SeraphimStats.BREAKDOWN_FORE_LEFT_END),
            new BoneFade("arm_upper_left", SeraphimStats.BREAKDOWN_UPPER_LEFT_START, SeraphimStats.BREAKDOWN_UPPER_LEFT_END),
            // 双腿：脚 → 小腿 → 大腿，左右略有先后
            new BoneFade("boot_left", SeraphimStats.BREAKDOWN_BOOT_LEFT_START, SeraphimStats.BREAKDOWN_BOOT_LEFT_END),
            new BoneFade("boot_right", SeraphimStats.BREAKDOWN_BOOT_RIGHT_START, SeraphimStats.BREAKDOWN_BOOT_RIGHT_END),
            new BoneFade("shin_left", SeraphimStats.BREAKDOWN_SHIN_LEFT_START, SeraphimStats.BREAKDOWN_SHIN_LEFT_END),
            new BoneFade("shin_right", SeraphimStats.BREAKDOWN_SHIN_RIGHT_START, SeraphimStats.BREAKDOWN_SHIN_RIGHT_END),
            new BoneFade("thigh_left", SeraphimStats.BREAKDOWN_THIGH_LEFT_START, SeraphimStats.BREAKDOWN_THIGH_LEFT_END),
            new BoneFade("thigh_right", SeraphimStats.BREAKDOWN_THIGH_RIGHT_START, SeraphimStats.BREAKDOWN_THIGH_RIGHT_END)
    );

    private static final List<BoneFade> BODY_FADES = List.of(
            new BoneFade("wing_lower_left", SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END),
            new BoneFade("wing_lower_right", SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END),
            new BoneFade("wing_middle_left", SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END),
            new BoneFade("wing_middle_right", SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END),
            new BoneFade("wing_upper_left", SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END),
            new BoneFade("wing_upper_right", SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END),
            new BoneFade("wing_root_clasp_lower_left", SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END),
            new BoneFade("wing_root_clasp_lower_right", SeraphimStats.BREAKDOWN_BODY_WING_LOWER_START, SeraphimStats.BREAKDOWN_BODY_WING_LOWER_END),
            new BoneFade("wing_root_clasp_middle_left", SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END),
            new BoneFade("wing_root_clasp_middle_right", SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_START, SeraphimStats.BREAKDOWN_BODY_WING_MIDDLE_END),
            new BoneFade("wing_root_clasp_upper_left", SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END),
            new BoneFade("wing_root_clasp_upper_right", SeraphimStats.BREAKDOWN_BODY_WING_UPPER_START, SeraphimStats.BREAKDOWN_BODY_WING_UPPER_END),
            new BoneFade("halo", SeraphimStats.BREAKDOWN_BODY_HALO_START, SeraphimStats.BREAKDOWN_BODY_HALO_END),
            new BoneFade("neck", SeraphimStats.BREAKDOWN_BODY_NECK_START, SeraphimStats.BREAKDOWN_BODY_NECK_END),
            new BoneFade("head_left", SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_START, SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_END),
            new BoneFade("head_right", SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_START, SeraphimStats.BREAKDOWN_BODY_HEAD_SIDE_END),
            new BoneFade("head_center", SeraphimStats.BREAKDOWN_BODY_HEAD_CENTER_START, SeraphimStats.BREAKDOWN_BODY_HEAD_CENTER_END),
            new BoneFade("torso", SeraphimStats.BREAKDOWN_BODY_TORSO_START, SeraphimStats.BREAKDOWN_BODY_TORSO_END),
            new BoneFade("pelvis", SeraphimStats.BREAKDOWN_BODY_PELVIS_START, SeraphimStats.BREAKDOWN_BODY_PELVIS_END)
    );

    private static final String[] DAGGER_BONES = {
            "blood_dagger_blade", "blood_dagger_crossguard", "blood_dagger_grip"
    };
    private static final String[] STAFF_BONES = {
            "sun_scepter_shaft"
    };

    public Phase3BreakdownRenderLayer(GeoRenderer<SeraphimEntity> renderer) {
        super(renderer);
    }

    @Override
    public void preRender(PoseStack poseStack, SeraphimEntity animatable, BakedGeoModel bakedModel,
                          RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                          float partialTick, int packedLight, int packedOverlay) {
        // GeckoLib 的 BakedGeoModel 为同一模型资源全局共享，每帧先恢复全部骨骼状态，避免崩解修改（缩放/隐藏）残留到其他实体或下一帧
        resetBones(bakedModel.topLevelBones());
        if (!animatable.isPhase3BreakdownActive()) {
            return;
        }
        float ticks = Math.min(animatable.getPhase3BreakdownTicks() + partialTick,
                SeraphimStats.PHASE3_BREAKDOWN_TOTAL_TICKS);
        float limbLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_LIMBS_START;
        float bodyLocal = ticks - SeraphimStats.PHASE3_BREAKDOWN_BODY_START;
        boolean spawning = animatable.getPhase3BreakdownStage() == SeraphimEntity.Phase3BreakdownStage.PHASE3_SPAWNING
                || ticks >= SeraphimStats.PHASE3_BREAKDOWN_SPAWN_START;

        for (BoneFade fade : LIMB_FADES) {
            applyFade(bakedModel, fade, limbLocal, spawning);
        }
        for (BoneFade fade : BODY_FADES) {
            if (bodyLocal < 0.0F) {
                setBoneState(bakedModel, fade.boneName(), 1.0F, spawning);
            } else {
                applyFade(bakedModel, fade, bodyLocal, spawning);
            }
        }
        boolean hideDagger = spawning || limbLocal >= SeraphimStats.BREAKDOWN_HAND_RIGHT_START;
        boolean hideStaff = spawning || limbLocal >= SeraphimStats.BREAKDOWN_HAND_LEFT_START;
        for (String name : DAGGER_BONES) {
            bakedModel.getBone(name).ifPresent(bone -> setBoneState(bone, 1.0F, hideDagger));
        }
        for (String name : STAFF_BONES) {
            bakedModel.getBone(name).ifPresent(bone -> setBoneState(bone, 1.0F, hideStaff));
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

    private void applyFade(BakedGeoModel model, BoneFade fade, float localTicks, boolean forceHidden) {
        float scale = 1.0F;
        if (localTicks > 0.0F) {
            float t = (localTicks - fade.startTick()) / (float) Math.max(1, fade.endTick() - fade.startTick());
            t = Math.max(0.0F, Math.min(1.0F, t));
            float eased = t * t * (3.0F - 2.0F * t);
            scale = 1.0F - eased;
        }
        float finalScale = scale;
        boolean hidden = forceHidden || scale <= 0.02F;
        model.getBone(fade.boneName()).ifPresent(bone ->
                setBoneState(bone, finalScale, hidden));
    }

    private void setBoneState(BakedGeoModel model, String name, float scale, boolean hidden) {
        model.getBone(name).ifPresent(bone -> setBoneState(bone, scale, hidden));
    }

    private void setBoneState(GeoBone bone, float scale, boolean hidden) {
        float s = hidden ? 0.001F : Math.max(0.001F, scale);
        bone.setScaleX(s);
        bone.setScaleY(s);
        bone.setScaleZ(s);
        // setHidden(true) 会同时隐藏子骨骼，这里显式恢复子骨骼遍历，让每个骨骼的消散进度独立生效
        bone.setHidden(hidden);
        bone.setChildrenHidden(false);
    }
}
