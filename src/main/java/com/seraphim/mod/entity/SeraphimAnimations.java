package com.seraphim.mod.entity;

import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.RawAnimation;

public final class SeraphimAnimations {
    public static final String CONTROLLER = "main";

    public static final String ATTACK_TRIGGER = "attack";
    public static final String HURT_TRIGGER = "hurt";
    public static final String DEATH_TRIGGER = "death";
    public static final String SOLAR_CHARGE_TRIGGER = "solar_charge";
    public static final String SOLAR_RELEASE_TRIGGER = "solar_release";
    public static final String BLOOD_SLASH_CHARGE_TRIGGER = "blood_slash_charge";
    public static final String BLOOD_SLASH_RELEASE_TRIGGER = "blood_slash_release";
    public static final String DIVINE_SHOCKWAVE_CHARGE_TRIGGER = "divine_shockwave_charge";
    public static final String DIVINE_SHOCKWAVE_RELEASE_TRIGGER = "divine_shockwave_release";
    public static final String THREE_HEAD_CHARGE_TRIGGER = "three_head_charge";
    public static final String THREE_HEAD_RELEASE_TRIGGER = "three_head_release";
    public static final String PHASE2_INTRO_TRIGGER = "phase2_intro";
    public static final String ENHANCED_SOLAR_CHARGE_TRIGGER = "enhanced_solar_charge";
    public static final String ENHANCED_SOLAR_RELEASE_TRIGGER = "enhanced_solar_release";
    public static final String ENHANCED_DIVINE_SHOCKWAVE_CHARGE_TRIGGER = "enhanced_divine_shockwave_charge";
    public static final String ENHANCED_DIVINE_SHOCKWAVE_RELEASE_TRIGGER = "enhanced_divine_shockwave_release";
    public static final String ENHANCED_THREE_HEAD_CHARGE_TRIGGER = "enhanced_three_head_charge";
    public static final String ENHANCED_THREE_HEAD_RELEASE_TRIGGER = "enhanced_three_head_release";
    public static final String PHASE3_BREAKDOWN_TRIGGER = "phase3_breakdown";
    public static final String PHASE3_AWAKENING_TRIGGER = "awakening";
    public static final String PHASE3_DEATH_TRIGGER = "phase3_death";
    public static final String PHASE3_DARK_FEATHERS_TRIGGER = "dark_gold_feathers";

    public static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    public static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    public static final RawAnimation ENHANCED_IDLE = RawAnimation.begin().thenLoop("enhanced_idle");
    public static final RawAnimation ENHANCED_WALK = RawAnimation.begin().thenLoop("enhanced_walk");
    public static final RawAnimation ATTACK = RawAnimation.begin().then("attack", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation HURT = RawAnimation.begin().then("hurt", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation DEATH = RawAnimation.begin().then("death", Animation.LoopType.HOLD_ON_LAST_FRAME);
    public static final RawAnimation SOLAR_CHARGE = RawAnimation.begin().then("solar_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation SOLAR_RELEASE = RawAnimation.begin().then("solar_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_SOLAR_CHARGE = RawAnimation.begin().then("enhanced_solar_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_SOLAR_RELEASE = RawAnimation.begin().then("enhanced_solar_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation BLOOD_SLASH_CHARGE = RawAnimation.begin().then("blood_slash_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation BLOOD_SLASH_RELEASE = RawAnimation.begin().then("blood_slash_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation DIVINE_SHOCKWAVE_CHARGE = RawAnimation.begin().then("divine_shockwave_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation DIVINE_SHOCKWAVE_RELEASE = RawAnimation.begin().then("divine_shockwave_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_DIVINE_SHOCKWAVE_CHARGE = RawAnimation.begin().then("enhanced_divine_shockwave_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_DIVINE_SHOCKWAVE_RELEASE = RawAnimation.begin().then("enhanced_divine_shockwave_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation THREE_HEAD_CHARGE = RawAnimation.begin().then("three_head_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation THREE_HEAD_RELEASE = RawAnimation.begin().then("three_head_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_THREE_HEAD_CHARGE = RawAnimation.begin().then("enhanced_three_head_charge", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation ENHANCED_THREE_HEAD_RELEASE = RawAnimation.begin().then("enhanced_three_head_release", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation PHASE2_INTRO = RawAnimation.begin().then("phase2_intro", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation PHASE3_BREAKDOWN = RawAnimation.begin()
            .then("phase3_breakdown", Animation.LoopType.HOLD_ON_LAST_FRAME);
    public static final RawAnimation PHASE3_AWAKENING = RawAnimation.begin()
            .then("awakening", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation PHASE3_IDLE = RawAnimation.begin().thenLoop("idle");
    public static final RawAnimation PHASE3_WINGS_MOVE = RawAnimation.begin().thenLoop("phase3_wings_move");
    public static final RawAnimation PHASE3_DEATH = RawAnimation.begin()
            .then("phase3_death", Animation.LoopType.HOLD_ON_LAST_FRAME);
    public static final RawAnimation PHASE3_DARK_FEATHERS = RawAnimation.begin()
            .then("phase3_dark_feathers", Animation.LoopType.PLAY_ONCE);
    public static final String CELESTIAL_AWAKENING_TRIGGER = "celestial_awakening";
    public static final RawAnimation CELESTIAL_PALADIN_IDLE = RawAnimation.begin().thenLoop("idle");
    public static final RawAnimation CELESTIAL_PALADIN_WALK = RawAnimation.begin().thenLoop("walk");
    public static final RawAnimation CELESTIAL_PALADIN_AWAKENING = RawAnimation.begin()
            .then("celestial_awakening", Animation.LoopType.PLAY_ONCE);
    public static final String CELESTIAL_ATTACK_TRIGGER = "attack";
    public static final String CELESTIAL_WHIRLWIND_TRIGGER = "whirlwind";
    public static final String CELESTIAL_THRUST_TRIGGER = "thrust";
    public static final String CELESTIAL_HEAVY_TRIGGER = "heavy";
    public static final RawAnimation CELESTIAL_PALADIN_ATTACK = RawAnimation.begin()
            .then("attack", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation CELESTIAL_PALADIN_WHIRLWIND = RawAnimation.begin()
            .then("whirlwind", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation CELESTIAL_PALADIN_THRUST = RawAnimation.begin()
            .then("thrust", Animation.LoopType.PLAY_ONCE);
    public static final RawAnimation CELESTIAL_PALADIN_HEAVY = RawAnimation.begin()
            .then("heavy", Animation.LoopType.PLAY_ONCE);

    private SeraphimAnimations() {}
}
