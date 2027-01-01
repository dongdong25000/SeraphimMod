package com.seraphim.mod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.item.BloodDaggerBadgeItem;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModMenus;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = SeraphimMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SeraphimClientEvents {
    private static final ResourceLocation SOLAR_BLIND_LAYER =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "solar_blind");
    private static final ResourceLocation FEATHER_SKILL_LAYER =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "feather_skill_hud");
    private static final ResourceLocation ROAR_GLOW_LAYER =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "roar_glow");
    private static final ResourceLocation TEMPLE_RITUAL_LAYER =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "temple_ritual");

    public static final KeyMapping FEATHER_SKILL = new KeyMapping(
            "key.seraphim.feather_skill",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.seraphim");

    private SeraphimClientEvents() {}

    // 徽章关闭状态的自定义物品模型属性：关闭时返回 1，配合模型 override 切换到灰暗贴图
    private static final ResourceLocation BADGE_RAIN_OFF_PROPERTY =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "rain_off");

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(
                ModItems.BLOOD_DAGGER_BADGE.get(),
                BADGE_RAIN_OFF_PROPERTY,
                (stack, level, entity, seed) -> BloodDaggerBadgeItem.isRainEnabled(stack) ? 0.0F : 1.0F));
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.SECRET_MECHANISM.get(), SecretMechanismScreen::new);
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(FEATHER_SKILL);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(SeraphimBossHud.LAYER_ID, SeraphimBossHud::render);
        event.registerAboveAll(SOLAR_BLIND_LAYER, SolarBlindOverlay::render);
        event.registerAboveAll(FEATHER_SKILL_LAYER, PlayerFeatherSkillHud::render);
        event.registerAboveAll(ROAR_GLOW_LAYER, PlayerRoarScreenOverlay::render);
        event.registerAboveAll(TEMPLE_RITUAL_LAYER, TempleRitualHud::render);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SERAPHIM_PHASE1.get(), SeraphimRenderer::new);
        event.registerEntityRenderer(ModEntities.SERAPHIM_PHASE2.get(), SeraphimPhase2Renderer::new);
        event.registerEntityRenderer(ModEntities.SERAPHIM_PHASE3.get(), SeraphimPhase3Renderer::new);
        event.registerEntityRenderer(ModEntities.SOLAR_ORB.get(), context -> new ThrownItemRenderer<>(context, 1.5F, true));
        event.registerEntityRenderer(ModEntities.BLOOD_SLASH.get(), BloodSlashRenderer::new);
        event.registerEntityRenderer(ModEntities.DIVINE_SHOCKWAVE.get(), DivineShockwaveRenderer::new);
        event.registerEntityRenderer(ModEntities.TRI_HEAD_BEAM.get(), TriHeadBeamRenderer::new);
        event.registerEntityRenderer(ModEntities.HEAD_FEEDBACK.get(), HeadFeedbackRenderer::new);
        event.registerEntityRenderer(ModEntities.THROWN_BLOOD_DAGGER.get(), ThrownBloodDaggerRenderer::new);
        event.registerEntityRenderer(ModEntities.DAGGER_PROJECTION.get(), DaggerProjectionRenderer::new);
        event.registerEntityRenderer(ModEntities.CORE_DAGGER.get(), CoreDaggerRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_CORE_DAGGER.get(), PlayerCoreDaggerRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_THROWN_BLOOD_DAGGER.get(), PlayerThrownBloodDaggerRenderer::new);
        event.registerEntityRenderer(ModEntities.PHASE3_BREAKDOWN_WEAPON.get(), Phase3BreakdownWeaponRenderer::new);
        event.registerEntityRenderer(ModEntities.SOLAR_SPIRIT.get(), SolarSpiritRenderer::new);
        event.registerEntityRenderer(ModEntities.DARK_GOLD_FEATHER.get(), DarkGoldFeatherRenderer::new);
        event.registerEntityRenderer(ModEntities.DARK_GOLD_DAGGER.get(), DarkGoldDaggerRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_DARK_GOLD_FEATHER.get(), PlayerDarkGoldFeatherRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_EAGLE_EYE_CAST.get(), PlayerEagleEyeCastRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_ROAR_CAST.get(), PlayerRoarCastRenderer::new);
        event.registerEntityRenderer(ModEntities.PLAYER_BULL_EYE_CAST.get(), PlayerBullEyeCastRenderer::new);
        event.registerEntityRenderer(ModEntities.TEMPLE_SEAL_DISPLAY.get(), TempleSealDisplayRenderer::new);
        event.registerEntityRenderer(ModEntities.CELESTIAL_PALADIN.get(), CelestialPaladinRenderer::new);
    }

    @SubscribeEvent
    public static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new PlayerSeraphimWingLayer(renderer));
            }
        }
    }
}
