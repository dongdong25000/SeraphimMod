package com.seraphim.mod.client;

import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.SeraphimEntity;
import net.minecraft.resources.ResourceLocation;

public class SeraphimModel extends GeoModel<SeraphimEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "geo/entity/seraphim_phase1.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "textures/entity/seraphim_phase1.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "animations/entity/seraphim_phase1.animation.json");

    @Override
    public ResourceLocation getModelResource(SeraphimEntity animatable) { return MODEL; }

    @Override
    public ResourceLocation getTextureResource(SeraphimEntity animatable) { return TEXTURE; }

    @Override
    public ResourceLocation getAnimationResource(SeraphimEntity animatable) { return ANIMATION; }

    @Override
    public void setCustomAnimations(SeraphimEntity animatable, long instanceId, AnimationState<SeraphimEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);
        SeraphimFlightAnimations.applyFlightFlap(this, animatable, animationState.getPartialTick(), 1.0F);
    }
}
