package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public class SeraphimPhase2Model extends GeoModel<SeraphimEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "geo/entity/seraphim_phase2.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "textures/entity/seraphim_phase2.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "animations/entity/seraphim_phase2.animation.json");
    // 形态崩解材质渐变：6 张与二阶段 UV 完全对齐的像素过渡贴图，按崩解进度分段替换（核心→躯干/头→四肢→翼/光环）
    private static final ResourceLocation[] TRANSITION_TEXTURES = {
            transitionTexture(1), transitionTexture(2), transitionTexture(3),
            transitionTexture(4), transitionTexture(5), transitionTexture(6)
    };

    private static ResourceLocation transitionTexture(int stage) {
        return ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID,
                "textures/entity/seraphim_phase2_to_phase3_" + stage + ".png");
    }

    @Override
    public ResourceLocation getModelResource(SeraphimEntity animatable) { return MODEL; }

    @Override
    public ResourceLocation getTextureResource(SeraphimEntity animatable) {
        if (animatable.isPhase3BreakdownActive()) {
            int ticks = animatable.getPhase3BreakdownTicks();
            if (ticks > 0) {
                float progress = Mth.clamp(ticks / (float) SeraphimStats.PHASE3_BREAKDOWN_MATERIAL_TICKS, 0.0F, 1.0F);
                int index = Mth.clamp(Mth.ceil(progress * TRANSITION_TEXTURES.length), 1, TRANSITION_TEXTURES.length) - 1;
                return TRANSITION_TEXTURES[index];
            }
        }
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(SeraphimEntity animatable) { return ANIMATION; }

    @Override
    public void setCustomAnimations(SeraphimEntity animatable, long instanceId, AnimationState<SeraphimEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        SeraphimFlightAnimations.applyFlightFlap(this, animatable, animationState.getPartialTick(), 1.0F);
    }
}
