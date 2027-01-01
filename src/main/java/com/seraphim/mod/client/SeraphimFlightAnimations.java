package com.seraphim.mod.client;

import com.seraphim.mod.entity.SeraphimFlyer;
import net.minecraft.world.entity.Entity;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Optional;

// 飞行状态的程序化振翅叠加：仅在第一/二/三阶段实际存在的六根主翼骨骼上追加旋转偏移，
// 不修改 geo/贴图/原动画文件，且原动画控制器每帧重置骨骼后只做增量叠加，不破坏待机/攻击/技能姿态
final class SeraphimFlightAnimations {
    private static final float FLAP_SPEED = 0.62F;
    private static final String[] WING_BONES = {
            "wing_upper_left", "wing_middle_left", "wing_lower_left",
            "wing_upper_right", "wing_middle_right", "wing_lower_right"
    };
    private static final float[] Z_AMPLITUDE = {0.34F, 0.30F, 0.26F};
    private static final float[] Y_AMPLITUDE = {0.10F, 0.08F, 0.06F};
    private static final float[] PHASE_LAG = {0.0F, 0.55F, 1.05F};

    private SeraphimFlightAnimations() {}

    static void applyFlightFlap(GeoModel<?> model, Entity animatable, float partialTick, float amplitudeScale) {
        if (!(animatable instanceof SeraphimFlyer flyer) || !flyer.isFlightActive()) {
            return;
        }
        double time = animatable.tickCount + partialTick;
        float phase = (float) (time * FLAP_SPEED);
        for (int i = 0; i < WING_BONES.length; ++i) {
            String name = WING_BONES[i];
            Optional<GeoBone> optional = model.getBone(name);
            if (optional.isEmpty()) {
                continue;
            }
            GeoBone bone = optional.get();
            int layer = i % 3;
            float side = i < 3 ? 1.0F : -1.0F;
            float wave = (float) Math.sin(phase - PHASE_LAG[layer]);
            float sweep = (float) Math.cos(phase - PHASE_LAG[layer] * 0.8D) * 0.35F;
            float deltaZ = side * amplitudeScale * Z_AMPLITUDE[layer] * wave;
            float deltaY = side * amplitudeScale * Y_AMPLITUDE[layer] * (wave * 0.75F + sweep);
            bone.setRotZ(bone.getRotZ() + deltaZ);
            bone.setRotY(bone.getRotY() + deltaY);
        }
    }
}
