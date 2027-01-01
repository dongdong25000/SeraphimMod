package com.seraphim.mod.item;

import com.seraphim.mod.entity.CelestialGreatswordSkills;
import com.seraphim.mod.entity.CelestialPaladinEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

// 天体圣骑士巨剑：圣骑士掉落武器，攻击伤害 14（基础 1 + 13）、攻击速度 1.4（基础 4 - 2.6）、耐久 2400；
// 右键旋风斩、潜行右键突刺斩、潜行左键神圣重斩，冷却与基础伤害沿用未狂暴圣骑士数值，技能伤害随攻击伤害属性提高
public class CelestialPaladinGreatswordItem extends SwordItem {
    public static final int DURABILITY = 2400;
    public static final float ATTACK_DAMAGE_BONUS = 13.0F;
    public static final float ATTACK_SPEED_MODIFIER = -2.6F;

    public static final Tier GREATSWORD_TIER = new Tier() {
        @Override
        public int getUses() {
            return DURABILITY;
        }

        @Override
        public float getSpeed() {
            return 9.0F;
        }

        @Override
        public float getAttackDamageBonus() {
            return 0.0F;
        }

        @Override
        public net.minecraft.tags.TagKey<Block> getIncorrectBlocksForDrops() {
            return BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        }

        @Override
        public int getEnchantmentValue() {
            return 15;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(Items.NETHERITE_INGOT);
        }
    };

    public CelestialPaladinGreatswordItem(Tier tier, Properties properties) {
        super(tier, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.success(stack);
        }
        int skill = player.isShiftKeyDown()
                ? CelestialPaladinEntity.SKILL_THRUST
                : CelestialPaladinEntity.SKILL_WHIRLWIND;
        boolean cast = CelestialGreatswordSkills.tryCast(serverPlayer, skill, hand);
        return cast ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltipComponents,
                                TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("tooltip.seraphim.celestial_paladin_greatsword.whirlwind")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.celestial_paladin_greatsword.thrust")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.celestial_paladin_greatsword.heavy")
                .withStyle(ChatFormatting.GOLD));
        tooltipComponents.add(Component.translatable("tooltip.seraphim.celestial_paladin_greatsword.scale")
                .withStyle(ChatFormatting.GRAY));
    }
}
