package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public class SeraphimPhase3Model extends GeoModel<SeraphimPhase3Entity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "geo/entity/seraphim_phase3.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "textures/entity/seraphim_phase3.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "animations/entity/seraphim_phase3.animation.json");

    @Override
    public ResourceLocation getModelResource(SeraphimPhase3Entity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(SeraphimPhase3Entity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(SeraphimPhase3Entity animatable) {
        return ANIMATION;
    }

    @Override
    public void setCustomAnimations(SeraphimPhase3Entity animatable, long instanceId, AnimationState<SeraphimPhase3Entity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        // 第三阶段仅驱动实际存在的六根主翼骨骼，不引用任何手臂骨骼
        SeraphimFlightAnimations.applyFlightFlap(this, animatable, animationState.getPartialTick(), 1.35F);
    }
}
