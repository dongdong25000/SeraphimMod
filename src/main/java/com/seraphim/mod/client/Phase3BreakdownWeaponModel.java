package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.Phase3BreakdownWeaponEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

// 脱落武器独立实体模型：直接复用二阶段原始 geo、贴图与动画资源，不复制、不改动原模型与贴图
public class Phase3BreakdownWeaponModel extends GeoModel<Phase3BreakdownWeaponEntity> {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "geo/entity/seraphim_phase2.geo.json");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "textures/entity/seraphim_phase2.png");
    private static final ResourceLocation ANIMATION = ResourceLocation.fromNamespaceAndPath(
            SeraphimMod.MOD_ID, "animations/entity/seraphim_phase2.animation.json");

    @Override
    public ResourceLocation getModelResource(Phase3BreakdownWeaponEntity animatable) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(Phase3BreakdownWeaponEntity animatable) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(Phase3BreakdownWeaponEntity animatable) {
        return ANIMATION;
    }
}
