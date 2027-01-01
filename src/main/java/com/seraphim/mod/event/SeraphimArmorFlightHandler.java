package com.seraphim.mod.event;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 四件套飞行：通过 NeoForge 的 creative_flight 属性授予，不改 Abilities.mayfly，也不切换游戏模式
@EventBusSubscriber(modid = SeraphimMod.MOD_ID)
public final class SeraphimArmorFlightHandler {
    private static final ResourceLocation FLIGHT_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "seraphim_full_set_flight");
    private static final AttributeModifier FLIGHT_MODIFIER = new AttributeModifier(
            FLIGHT_MODIFIER_ID, 1.0D, AttributeModifier.Operation.ADD_VALUE);

    private SeraphimArmorFlightHandler() {}

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) {
            return;
        }
        boolean wearingFullSet = ModItems.isWearingFullSet(player);
        boolean grantedBySet = flight.hasModifier(FLIGHT_MODIFIER_ID);
        if (wearingFullSet) {
            // 已有创造模式或其他来源飞行时不重复添加
            if (!grantedBySet && !player.mayFly()) {
                flight.addTransientModifier(FLIGHT_MODIFIER);
            }
        } else if (grantedBySet) {
            // 脱下任意一件立即收回；创造模式或其他飞行来源仍保留
            flight.removeModifier(FLIGHT_MODIFIER_ID);
            if (!player.mayFly() && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
        SeraphimFlightWingsSync.update(player);
    }
}
