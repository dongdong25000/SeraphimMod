package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class CelestialPaladinModel extends GeoModel<CelestialPaladinEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "geo/entity/celestial_paladin.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "textures/entity/celestial_paladin.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "animations/entity/celestial_paladin.animation.json");

    @Override
    public ResourceLocation getModelResource(CelestialPaladinEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(CelestialPaladinEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(CelestialPaladinEntity animatable) {
        return ANIMATION;
    }
}
