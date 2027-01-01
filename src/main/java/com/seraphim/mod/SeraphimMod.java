package com.seraphim.mod;

import com.seraphim.mod.network.BloodSlashStatePayload;
import com.seraphim.mod.network.BullEyeShakePayload;
import com.seraphim.mod.network.FeatherSkillRequestPayload;
import com.seraphim.mod.network.FeatherSkillStatePayload;
import com.seraphim.mod.network.FeatherWingAnimationPayload;
import com.seraphim.mod.network.GreatswordSneakAttackPayload;
import com.seraphim.mod.network.PlayerWingsStatePayload;
import com.seraphim.mod.network.RecallCoreDaggerPayload;
import com.seraphim.mod.network.SolarBlindPayload;
import com.seraphim.mod.network.TempleRitualPayload;
import com.seraphim.mod.registry.ModAttachments;
import com.seraphim.mod.registry.ModBlockEntities;
import com.seraphim.mod.registry.ModBlocks;
import com.seraphim.mod.registry.ModCreativeTabs;
import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModMenus;
import com.seraphim.mod.registry.ModSounds;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import com.seraphim.mod.entity.CoreDaggerEntity;
import com.seraphim.mod.entity.PlayerCoreDaggerEntity;
import com.seraphim.mod.entity.SeraphimEntity;
import com.seraphim.mod.entity.SeraphimPhase3Entity;
import com.seraphim.mod.entity.SolarSpiritEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(SeraphimMod.MOD_ID)
public final class SeraphimMod {
    public static final String MOD_ID = "seraphim";

    public SeraphimMod(IEventBus modEventBus) {
        ModEntities.ENTITY_TYPES.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        ModMenus.MENU_TYPES.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModItems.ARMOR_MATERIALS.register(modEventBus);
        ModCreativeTabs.CREATIVE_MODE_TABS.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        modEventBus.addListener(this::registerEntityAttributes);
        modEventBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(SolarBlindPayload.TYPE, SolarBlindPayload.STREAM_CODEC, SolarBlindPayload::handle);
        event.registrar("1").playToClient(BullEyeShakePayload.TYPE, BullEyeShakePayload.STREAM_CODEC, BullEyeShakePayload::handle);
        event.registrar("1").playToServer(FeatherSkillRequestPayload.TYPE,
                FeatherSkillRequestPayload.STREAM_CODEC, FeatherSkillRequestPayload::handle);
        event.registrar("1").playToServer(RecallCoreDaggerPayload.TYPE,
                RecallCoreDaggerPayload.STREAM_CODEC, RecallCoreDaggerPayload::handle);
        event.registrar("1").playToServer(GreatswordSneakAttackPayload.TYPE,
                GreatswordSneakAttackPayload.STREAM_CODEC, GreatswordSneakAttackPayload::handle);
        event.registrar("1").playToClient(FeatherSkillStatePayload.TYPE,
                FeatherSkillStatePayload.STREAM_CODEC, FeatherSkillStatePayload::handle);
        event.registrar("1").playToClient(FeatherWingAnimationPayload.TYPE,
                FeatherWingAnimationPayload.STREAM_CODEC, FeatherWingAnimationPayload::handle);
        event.registrar("1").playToClient(PlayerWingsStatePayload.TYPE,
                PlayerWingsStatePayload.STREAM_CODEC, PlayerWingsStatePayload::handle);
        event.registrar("1").playToClient(BloodSlashStatePayload.TYPE,
                BloodSlashStatePayload.STREAM_CODEC, BloodSlashStatePayload::handle);
        event.registrar("1").playToClient(TempleRitualPayload.TYPE,
                TempleRitualPayload.STREAM_CODEC, TempleRitualPayload::handle);
    }

    private void registerEntityAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SERAPHIM_PHASE1.get(), SeraphimEntity.createPhase1Attributes().build());
        event.put(ModEntities.SERAPHIM_PHASE2.get(), SeraphimEntity.createPhase2Attributes().build());
        event.put(ModEntities.SERAPHIM_PHASE3.get(), SeraphimPhase3Entity.createAttributes().build());
        event.put(ModEntities.CORE_DAGGER.get(), CoreDaggerEntity.createAttributes().build());
        event.put(ModEntities.PLAYER_CORE_DAGGER.get(), PlayerCoreDaggerEntity.createAttributes().build());
        event.put(ModEntities.SOLAR_SPIRIT.get(), SolarSpiritEntity.createAttributes().build());
        event.put(ModEntities.CELESTIAL_PALADIN.get(), CelestialPaladinEntity.createAttributes().build());
    }
}
