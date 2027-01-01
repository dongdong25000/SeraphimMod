package com.seraphim.mod.registry;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.entity.TriHeadBeamEntity;
import com.seraphim.mod.item.BloodDaggerBadgeItem;
import com.seraphim.mod.item.BloodDaggerItem;
import com.seraphim.mod.item.BullFaceHeadItem;
import com.seraphim.mod.item.CelestialPaladinGreatswordItem;
import com.seraphim.mod.item.EagleFaceHeadItem;
import com.seraphim.mod.item.LionFaceHeadItem;
import com.seraphim.mod.item.SeraphimArmorItem;
import com.seraphim.mod.item.SolarScepterItem;
import com.seraphim.mod.item.SolarSpiritSummonStaffItem;
import com.seraphim.mod.item.TempleSealItem;
import com.seraphim.mod.item.TriHeadBeamItem;
import com.seraphim.mod.temple.TempleSealType;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Map;

// 混沌虹晶与炽天使四件套：护甲值在对应下界合金装备基础上每件 +1，韧性与击退抗性同步提高；
// 每件通过 SeraphimArmorItem 额外提供 5 点最大生命值，四件套的飞行由 SeraphimArmorFlightHandler 授予
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SeraphimMod.MOD_ID);
    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, SeraphimMod.MOD_ID);

    // 下界合金：3/8/6/3，韧性 3.0，击退抗性 0.1
    // 炽天使：4/9/7/4，韧性 4.0，击退抗性 0.15
    public static final Holder<ArmorMaterial> SERAPHIM_ARMOR_MATERIAL =
            ARMOR_MATERIALS.register("seraphim", () -> new ArmorMaterial(
                    Map.of(
                            ArmorItem.Type.HELMET, 4,
                            ArmorItem.Type.CHESTPLATE, 9,
                            ArmorItem.Type.LEGGINGS, 7,
                            ArmorItem.Type.BOOTS, 4),
                    15,
                    SoundEvents.ARMOR_EQUIP_NETHERITE,
                    // 沿用下界合金的修理材料；混沌虹晶只用于合成，不作为修理材料
                    () -> Ingredient.of(Items.NETHERITE_INGOT),
                    List.of(new ArmorMaterial.Layer(
                            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "seraphim"))),
                    4.0F,
                    0.15F));

    public static final DeferredItem<Item> CHAOS_CRYSTAL =
            ITEMS.registerSimpleItem("chaos_crystal", new Item.Properties());

    public static final DeferredItem<SeraphimArmorItem> SERAPHIM_HELMET =
            registerArmor("seraphim_helmet", ArmorItem.Type.HELMET, 40);
    public static final DeferredItem<SeraphimArmorItem> SERAPHIM_CHESTPLATE =
            registerArmor("seraphim_chestplate", ArmorItem.Type.CHESTPLATE, 40);
    public static final DeferredItem<SeraphimArmorItem> SERAPHIM_LEGGINGS =
            registerArmor("seraphim_leggings", ArmorItem.Type.LEGGINGS, 40);
    public static final DeferredItem<SeraphimArmorItem> SERAPHIM_BOOTS =
            registerArmor("seraphim_boots", ArmorItem.Type.BOOTS, 40);

    // 鲜血匕首：攻击伤害 12（基础 1 + 7 + 下界合金 4），攻击速度 1.8（基础 4 - 2.2）
    public static final DeferredItem<BloodDaggerItem> BLOOD_DAGGER =
            ITEMS.registerItem("blood_dagger",
                    properties -> new BloodDaggerItem(Tiers.NETHERITE, properties),
                    new Item.Properties().attributes(
                            SwordItem.createAttributes(Tiers.NETHERITE, 7, -2.2F)));

    // 天体圣骑士巨剑：圣骑士掉落武器，攻击伤害 14（基础 1 + 13）、攻击速度 1.4（基础 4 - 2.6）、耐久 2400
    public static final DeferredItem<CelestialPaladinGreatswordItem> CELESTIAL_PALADIN_GREATSWORD =
            ITEMS.registerItem("celestial_paladin_greatsword",
                    properties -> new CelestialPaladinGreatswordItem(
                            CelestialPaladinGreatswordItem.GREATSWORD_TIER, properties),
                    new Item.Properties().stacksTo(1).attributes(SwordItem.createAttributes(
                            CelestialPaladinGreatswordItem.GREATSWORD_TIER,
                            CelestialPaladinGreatswordItem.ATTACK_DAMAGE_BONUS,
                            CelestialPaladinGreatswordItem.ATTACK_SPEED_MODIFIER)));

    // 太阳权杖：右键释放第二阶段能量弹；无近战属性、无耐久，冷却由物品冷却系统管理
    public static final DeferredItem<SolarScepterItem> SOLAR_SCEPTER =
            ITEMS.registerItem("solar_scepter", SolarScepterItem::new,
                    new Item.Properties().stacksTo(1));

    // 鲜血匕首徽章：背包被动自动匕首雨，不手持也生效；手持右键切换开关
    public static final DeferredItem<BloodDaggerBadgeItem> BLOOD_DAGGER_BADGE =
            ITEMS.registerItem("blood_dagger_badge", BloodDaggerBadgeItem::new,
                    new Item.Properties().stacksTo(1));

    // 太阳精灵召唤杖：右键召唤玩家太阳精灵，200 tick 冷却
    public static final DeferredItem<SolarSpiritSummonStaffItem> SOLAR_SPIRIT_SUMMON_STAFF =
            ITEMS.registerItem("solar_spirit_summon_staff", SolarSpiritSummonStaffItem::new,
                    new Item.Properties().stacksTo(1));

    // 三首头颅道具：复用 BOSS 第二阶段三首协同审判光束，弓箭式蓄力 20 tick 后自动发射；仅颜色类型不同，共用同一物品类与光束逻辑
    public static final DeferredItem<TriHeadBeamItem> SAD_HEAD =
            ITEMS.registerItem("sad_head",
                    properties -> new TriHeadBeamItem(TriHeadBeamEntity.TYPE_GOLD, properties),
                    new Item.Properties().stacksTo(1));
    public static final DeferredItem<TriHeadBeamItem> COLD_FACE_HEAD =
            ITEMS.registerItem("cold_face_head",
                    properties -> new TriHeadBeamItem(TriHeadBeamEntity.TYPE_WHITE, properties),
                    new Item.Properties().stacksTo(1));
    public static final DeferredItem<TriHeadBeamItem> ANGRY_HEAD =
            ITEMS.registerItem("angry_head",
                    properties -> new TriHeadBeamItem(TriHeadBeamEntity.TYPE_CRIMSON, properties),
                    new Item.Properties().stacksTo(1));

    // 鹰面头颅：开心头颅 + 8 个混沌虹晶有序合成；右键释放第三阶段万目天视，潜行右键切换索敌模式
    public static final DeferredItem<EagleFaceHeadItem> EAGLE_FACE_HEAD =
            ITEMS.registerItem("eagle_face_head", EagleFaceHeadItem::new,
                    new Item.Properties().stacksTo(1));

    // 狮面首头颅：愤怒头颅 + 8 个混沌虹晶有序合成；蓄力 24 刻释放玩家版「狮首·神威战吼」
    public static final DeferredItem<LionFaceHeadItem> LION_FACE_HEAD =
            ITEMS.registerItem("lion_face_head", LionFaceHeadItem::new,
                    new Item.Properties().stacksTo(1));

    // 牛面头颅：五种头颅 + 4 个混沌虹晶无序合成；蓄力 45 刻自动释放玩家版「牛首·混沌虹蚀」
    public static final DeferredItem<BullFaceHeadItem> BULL_FACE_HEAD =
            ITEMS.registerItem("bull_face_head", BullFaceHeadItem::new,
                    new Item.Properties().stacksTo(1));

    // 神殿三圣印：由对应挑战产出，带神殿 ID 与周期标记，用于中央祭坛底座召唤
    public static final DeferredItem<TempleSealItem> EYE_SEAL =
            ITEMS.registerItem("eye_seal",
                    properties -> new TempleSealItem(TempleSealType.OBSERVATION, properties),
                    new Item.Properties().stacksTo(16));
    public static final DeferredItem<TempleSealItem> JUDGMENT_SEAL =
            ITEMS.registerItem("judgment_seal",
                    properties -> new TempleSealItem(TempleSealType.JUDGMENT, properties),
                    new Item.Properties().stacksTo(16));
    public static final DeferredItem<TempleSealItem> REDEMPTION_SEAL =
            ITEMS.registerItem("redemption_seal",
                    properties -> new TempleSealItem(TempleSealType.REDEMPTION, properties),
                    new Item.Properties().stacksTo(16));

    // 神殿专用功能方块物品
    public static final DeferredItem<BlockItem> SECRET_MECHANISM =
            ITEMS.register("secret_mechanism",
                    () -> new BlockItem(ModBlocks.SECRET_MECHANISM.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WING_PURIFICATION_CONSOLE =
            ITEMS.register("wing_purification_console",
                    () -> new BlockItem(ModBlocks.WING_PURIFICATION_CONSOLE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> TEARDROP_PURIFICATION_CONSOLE =
            ITEMS.register("teardrop_purification_console",
                    () -> new BlockItem(ModBlocks.TEARDROP_PURIFICATION_CONSOLE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> RADIANCE_PURIFICATION_CONSOLE =
            ITEMS.register("radiance_purification_console",
                    () -> new BlockItem(ModBlocks.RADIANCE_PURIFICATION_CONSOLE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> SEAL_PEDESTAL =
            ITEMS.register("seal_pedestal",
                    () -> new BlockItem(ModBlocks.SEAL_PEDESTAL.get(), new Item.Properties()));

    // 炽天使生成蛋：生成第一阶段实体，后续阶段由 BOSS 自身阶段转换继续
    public static final DeferredItem<DeferredSpawnEggItem> SERAPHIM_SPAWN_EGG =
            ITEMS.register("seraphim_spawn_egg",
                    () -> new DeferredSpawnEggItem(ModEntities.SERAPHIM_PHASE1,
                            0x141014, 0xE8C56A, new Item.Properties()));

    public static final DeferredItem<DeferredSpawnEggItem> CELESTIAL_PALADIN_SPAWN_EGG =
            ITEMS.register("celestial_paladin_spawn_egg",
                    () -> new DeferredSpawnEggItem(ModEntities.CELESTIAL_PALADIN,
                            0xE8E4D8, 0xC9912B, new Item.Properties()));

    private ModItems() {}

    public static Item sealItem(TempleSealType type) {
        return switch (type) {
            case OBSERVATION -> EYE_SEAL.get();
            case JUDGMENT -> JUDGMENT_SEAL.get();
            case REDEMPTION -> REDEMPTION_SEAL.get();
        };
    }

    private static DeferredItem<SeraphimArmorItem> registerArmor(String name, ArmorItem.Type type, int durabilityMultiplier) {
        return ITEMS.registerItem(name,
                properties -> new SeraphimArmorItem(SERAPHIM_ARMOR_MATERIAL, type, properties),
                new Item.Properties().durability(type.getDurability(durabilityMultiplier)));
    }

    // 四件套判定：必须同时穿戴本模组的头盔、胸甲、护腿和靴子
    public static boolean isWearingFullSet(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(SERAPHIM_HELMET.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(SERAPHIM_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(SERAPHIM_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(SERAPHIM_BOOTS.get());
    }
}
