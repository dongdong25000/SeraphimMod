package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.NbtUtils;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 天体圣骑士巨剑玩家技能（服务端权威）：三技能独立冷却 + 前摇逐刻推进 + 伤害结算；
// 前摇、冷却、基础伤害沿用未狂暴圣骑士数值，技能伤害 = 圣骑士基础伤害 + 玩家攻击伤害属性中的加成部分（属性总值 - 初始 1）
public final class CelestialGreatswordSkills {
    private static final int SKILL_SLOTS = CelestialPaladinEntity.SKILL_HEAVY + 1;
    private static final double QUAKE_HEIGHT = 0.5D;
    private static final int QUAKE_DURATION_TICKS = 10;

    private static final class GroundQuake {
        final Display.BlockDisplay display;
        final Vec3 base;
        int delay;
        int age;

        GroundQuake(Display.BlockDisplay display, Vec3 base, int delay) {
            this.display = display;
            this.base = base;
            this.delay = delay;
        }
    }

    private static final class PlayerState {
        final int[] cooldowns = new int[SKILL_SLOTS];
        int windupSkill;
        int windupTicks;
        int windupDuration;
        Vec3 thrustDirection = Vec3.ZERO;
        InteractionHand castHand = InteractionHand.MAIN_HAND;
        final List<GroundQuake> quakeBlocks = new ArrayList<>();
    }

    private static final Map<UUID, PlayerState> STATES = new HashMap<>();

    private CelestialGreatswordSkills() {}

    public static boolean tryCast(ServerPlayer player, int skill, InteractionHand preferredHand) {
        if (player.isSpectator() || !player.isAlive()) {
            return false;
        }
        ItemStack stack = heldGreatsword(player, preferredHand);
        if (stack.isEmpty()) {
            return false;
        }
        PlayerState state = STATES.computeIfAbsent(player.getUUID(), id -> new PlayerState());
        if (state.windupSkill != 0) {
            return false;
        }
        if (state.cooldowns[skill] > 0) {
            sendCooldownMessage(player, skill, state.cooldowns[skill]);
            return false;
        }
        state.windupSkill = skill;
        state.windupTicks = 0;
        state.windupDuration = switch (skill) {
            case CelestialPaladinEntity.SKILL_WHIRLWIND -> CelestialPaladinEntity.WHIRLWIND_WINDUP;
            case CelestialPaladinEntity.SKILL_THRUST -> CelestialPaladinEntity.THRUST_WINDUP;
            default -> CelestialPaladinEntity.HEAVY_WINDUP;
        };
        state.castHand = stack == player.getMainHandItem() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Vec3 horizontal = horizontalLook(player);
        state.thrustDirection = horizontal;
        // 施放即消耗 1 点耐久；创造模式由原版 hurtAndBreak 自动跳过损耗
        stack.hurtAndBreak(1, player, state.castHand == InteractionHand.MAIN_HAND
                ? net.minecraft.world.entity.EquipmentSlot.MAINHAND
                : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        float pitch = skill == CelestialPaladinEntity.SKILL_HEAVY ? 0.78F : 0.95F;
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.CELESTIAL_PALADIN_ATTACK.value(), SoundSource.PLAYERS, 0.9F, pitch);
        return true;
    }

    public static void onPlayerTick(ServerPlayer player) {
        PlayerState state = STATES.get(player.getUUID());
        if (state == null) {
            return;
        }
        for (int i = 1; i < SKILL_SLOTS; i++) {
            if (state.cooldowns[i] > 0) {
                state.cooldowns[i]--;
            }
        }
        tickQuakeBlocks(state);
        if (state.windupSkill == 0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        state.windupTicks++;
        // 前摇粒子提示与圣骑士一致
        if (state.windupTicks % 2 == 0) {
            int color = state.windupSkill == CelestialPaladinEntity.SKILL_HEAVY ? 0xFFD24A
                    : (state.windupSkill == CelestialPaladinEntity.SKILL_WHIRLWIND ? 0xFFFFFF : 0xFFE9A0);
            level.sendParticles(new DustParticleOptions(
                            new Vector3f(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F,
                                    (color & 0xFF) / 255.0F), 1.1F),
                    player.getX(), player.getY() + 1.8D, player.getZ(), 3, 0.4D, 0.5D, 0.4D, 0.02D);
        }
        if (state.windupTicks < state.windupDuration) {
            return;
        }
        int skill = state.windupSkill;
        Vec3 direction = skill == CelestialPaladinEntity.SKILL_THRUST ? state.thrustDirection : horizontalLook(player);
        InteractionHand hand = state.castHand;
        state.windupSkill = 0;
        state.windupTicks = 0;
        execute(player, state, skill, direction, hand);
    }

    // 玩家死亡/登出/切维度/服务器停止时打断前摇并清理掀地波，冷却保留（登出时清空整个玩家状态）
    public static void cancel(UUID playerId, boolean clearState) {
        PlayerState state = STATES.get(playerId);
        if (state == null) {
            return;
        }
        state.windupSkill = 0;
        state.windupTicks = 0;
        clearQuakeBlocks(state);
        if (clearState) {
            STATES.remove(playerId);
        }
    }

    public static void clearAll() {
        for (PlayerState state : STATES.values()) {
            clearQuakeBlocks(state);
        }
        STATES.clear();
    }

    private static void execute(ServerPlayer player, PlayerState state, int skill, Vec3 direction,
                                InteractionHand hand) {
        ServerLevel level = player.serverLevel();
        float damage = skillDamage(player, baseDamage(skill));
        player.swing(hand, true);
        if (skill == CelestialPaladinEntity.SKILL_WHIRLWIND) {
            state.cooldowns[skill] = CelestialPaladinEntity.WHIRLWIND_COOLDOWN;
            AABB box = player.getBoundingBox().inflate(CelestialPaladinEntity.WHIRLWIND_RADIUS, 2.0D,
                    CelestialPaladinEntity.WHIRLWIND_RADIUS);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(player, e))) {
                double dist = target.distanceTo(player);
                if (dist > CelestialPaladinEntity.WHIRLWIND_RADIUS) {
                    continue;
                }
                Vec3 away = target.position().subtract(player.position());
                Vec3 flat = away.lengthSqr() > 1.0E-4D ? away.normalize() : horizontalLook(player);
                hitTarget(level, player, target, damage, flat.x * 1.1D, flat.z * 1.1D);
            }
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getY() + 1.2D, player.getZ(),
                    12, 1.6D, 0.4D, 1.6D, 0.02D);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.CELESTIAL_PALADIN_ATTACK.value(), SoundSource.PLAYERS, 1.3F, 1.02F);
        } else if (skill == CelestialPaladinEntity.SKILL_THRUST) {
            state.cooldowns[skill] = CelestialPaladinEntity.THRUST_COOLDOWN;
            Vec3 start = player.position();
            Vec3 horizontal = new Vec3(direction.x, 0.0D, direction.z);
            if (horizontal.lengthSqr() > 1.0E-4D) {
                horizontal = horizontal.normalize();
            } else {
                horizontal = horizontalLook(player);
            }
            // 逐 0.5 格探测碰撞并突进，遇实体方块提前停止，避免穿墙
            Vec3 end = start;
            for (double d = 0.5D; d <= CelestialPaladinEntity.THRUST_RANGE; d += 0.5D) {
                Vec3 candidate = start.add(horizontal.scale(d));
                AABB moved = player.getBoundingBox().move(candidate.x - start.x, 0.0D, candidate.z - start.z);
                if (!level.noCollision(player, moved)) {
                    break;
                }
                end = candidate;
            }
            if (end.distanceToSqr(start) > 1.0E-6D) {
                player.teleportTo(end.x, start.y, end.z);
            }
            AABB box = new AABB(Math.min(start.x, end.x), start.y, Math.min(start.z, end.z),
                    Math.max(start.x, end.x), start.y + 2.6D, Math.max(start.z, end.z)).inflate(1.6D);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(player, e))) {
                Vec3 rel = target.position().subtract(start);
                double along = rel.x * horizontal.x + rel.z * horizontal.z;
                double perp = Math.abs(rel.x * horizontal.z - rel.z * horizontal.x);
                if (along >= -0.5D && along <= CelestialPaladinEntity.THRUST_RANGE + 1.0D && perp <= 1.6D) {
                    hitTarget(level, player, target, damage, horizontal.x * 0.9D, horizontal.z * 0.9D);
                }
            }
            double traveled = Math.sqrt(start.distanceToSqr(end));
            for (double d = 0.0D; d <= traveled; d += 0.6D) {
                Vec3 p = start.add(horizontal.scale(d));
                level.sendParticles(ParticleTypes.END_ROD, p.x, start.y + 1.2D, p.z, 2, 0.1D, 0.2D, 0.1D, 0.01D);
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.CELESTIAL_PALADIN_ATTACK.value(), SoundSource.PLAYERS, 1.35F, 1.12F);
        } else {
            state.cooldowns[skill] = CelestialPaladinEntity.HEAVY_COOLDOWN;
            Vec3 forward = horizontalLook(player);
            if (direction.lengthSqr() > 1.0E-4D) {
                Vec3 dirHorizontal = new Vec3(direction.x, 0.0D, direction.z);
                if (dirHorizontal.lengthSqr() > 1.0E-4D) {
                    forward = dirHorizontal.normalize();
                }
            }
            AABB box = player.getBoundingBox().inflate(CelestialPaladinEntity.HEAVY_RADIUS, 2.0D,
                    CelestialPaladinEntity.HEAVY_RADIUS);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> isValidTarget(player, e))) {
                Vec3 to = target.position().subtract(player.position());
                double dist = Math.sqrt(to.x * to.x + to.z * to.z);
                if (dist > CelestialPaladinEntity.HEAVY_RADIUS) {
                    continue;
                }
                Vec3 flat = dist > 1.0E-3D ? new Vec3(to.x / dist, 0.0D, to.z / dist) : forward;
                if (flat.dot(forward) >= 0.3D) {
                    hitTarget(level, player, target, damage, flat.x * 1.6D, flat.z * 1.6D);
                }
            }
            for (double d = 1.0D; d <= CelestialPaladinEntity.HEAVY_RADIUS; d += 0.8D) {
                Vec3 p = player.position().add(forward.scale(d));
                level.sendParticles(ParticleTypes.CRIT, p.x, player.getY() + 0.4D, p.z, 5, 0.6D, 0.3D, 0.6D, 0.02D);
            }
            spawnQuakeWave(level, player, forward, state);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.CELESTIAL_PALADIN_ATTACK.value(), SoundSource.PLAYERS, 1.55F, 0.72F);
        }
    }

    private static float baseDamage(int skill) {
        return switch (skill) {
            case CelestialPaladinEntity.SKILL_WHIRLWIND -> CelestialPaladinEntity.WHIRLWIND_DAMAGE;
            case CelestialPaladinEntity.SKILL_THRUST -> CelestialPaladinEntity.THRUST_DAMAGE;
            default -> CelestialPaladinEntity.HEAVY_DAMAGE;
        };
    }

    // 技能伤害随攻击加成提高：保留圣骑士基础伤害，再叠加玩家攻击伤害属性中超出初始 1 点的加成部分
    private static float skillDamage(ServerPlayer player, float baseDamage) {
        float bonus = Math.max(0.0F, (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1.0F);
        return baseDamage + bonus;
    }

    private static void hitTarget(ServerLevel level, ServerPlayer player, LivingEntity target, float damage,
                                  double knockX, double knockZ) {
        boolean hurt = target.hurt(player.damageSources().playerAttack(player), damage);
        if (hurt) {
            target.knockback(1.0D, knockX, knockZ);
            target.hurtMarked = true;
        }
    }

    // 沿用玩家版技能目标判定：存活、非无敌、非旁观，允许命中其他玩家（遵循 PvP/队伍规则），排除己方召唤物
    private static boolean isValidTarget(ServerPlayer caster, LivingEntity candidate) {
        if (candidate == null || candidate == caster || candidate.isRemoved() || !candidate.isAlive()
                || candidate.isSpectator()) {
            return false;
        }
        if (candidate instanceof Player other) {
            if (other.isCreative() || other.isSpectator() || !caster.canHarmPlayer(other)) {
                return false;
            }
        }
        return !(candidate instanceof SolarSpiritEntity) && !(candidate instanceof PlayerCoreDaggerEntity);
    }

    private static ItemStack heldGreatsword(ServerPlayer player, InteractionHand preferredHand) {
        ItemStack preferred = player.getItemInHand(preferredHand);
        if (preferred.is(ModItems.CELESTIAL_PALADIN_GREATSWORD.get())) {
            return preferred;
        }
        InteractionHand other = preferredHand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack otherStack = player.getItemInHand(other);
        return otherStack.is(ModItems.CELESTIAL_PALADIN_GREATSWORD.get()) ? otherStack : ItemStack.EMPTY;
    }

    private static Vec3 horizontalLook(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0D, look.z);
        return flat.lengthSqr() > 1.0E-6D ? flat.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
    }

    private static void sendCooldownMessage(ServerPlayer player, int skill, int remainingTicks) {
        String skillKey = switch (skill) {
            case CelestialPaladinEntity.SKILL_WHIRLWIND -> "skill.seraphim.celestial_paladin_greatsword.whirlwind";
            case CelestialPaladinEntity.SKILL_THRUST -> "skill.seraphim.celestial_paladin_greatsword.thrust";
            default -> "skill.seraphim.celestial_paladin_greatsword.heavy";
        };
        player.displayClientMessage(Component.translatable(
                "message.seraphim.celestial_paladin_greatsword.cooldown",
                Component.translatable(skillKey).withStyle(ChatFormatting.GOLD),
                String.format("%.1f", remainingTicks / 20.0F)).withStyle(ChatFormatting.YELLOW), true);
    }

    // 神圣重斩掀起波：沿用圣骑士实现，只生成临时 BlockDisplay 展示地面方块抬升，不修改任何方块
    private static void spawnQuakeWave(ServerLevel level, ServerPlayer player, Vec3 forward, PlayerState state) {
        int baseY = (int) Math.floor(player.getY()) - 1;
        int radius = (int) Math.ceil(CelestialPaladinEntity.HEAVY_RADIUS);
        Vec3 origin = player.position();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int bx = (int) Math.floor(origin.x) + dx;
                int bz = (int) Math.floor(origin.z) + dz;
                double ox = bx + 0.5D - origin.x;
                double oz = bz + 0.5D - origin.z;
                double dist = Math.sqrt(ox * ox + oz * oz);
                if (dist < 0.8D || dist > CelestialPaladinEntity.HEAVY_RADIUS) continue;
                if ((ox * forward.x + oz * forward.z) / dist < 0.3D) continue;
                BlockPos groundPos = null;
                for (int dy = 0; dy >= -4; dy--) {
                    BlockPos pos = new BlockPos(bx, baseY + dy, bz);
                    BlockState blockState = level.getBlockState(pos);
                    if (!blockState.isAir() && blockState.getFluidState().isEmpty()
                            && blockState.isFaceSturdy(level, pos, Direction.UP)
                            && level.getBlockState(pos.above()).isAir()) {
                        groundPos = pos;
                        break;
                    }
                }
                if (groundPos == null) continue;
                Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
                CompoundTag tag = new CompoundTag();
                tag.put("block_state", NbtUtils.writeBlockState(level.getBlockState(groundPos)));
                // BlockDisplay 光照取实体所在格，实心方块内为全黑，需采样上方空气格亮度
                CompoundTag brightness = new CompoundTag();
                brightness.putInt("block", level.getBrightness(LightLayer.BLOCK, groundPos.above()));
                brightness.putInt("sky", level.getBrightness(LightLayer.SKY, groundPos.above()));
                tag.put("brightness", brightness);
                display.load(tag);
                display.setPos(groundPos.getX(), groundPos.getY(), groundPos.getZ());
                display.setNoGravity(true);
                display.noPhysics = true;
                level.addFreshEntity(display);
                int delay = (int) Math.round(Math.max(0.0D, dist - 0.8D) * 1.5D);
                state.quakeBlocks.add(new GroundQuake(display, Vec3.atLowerCornerOf(groundPos), delay));
            }
        }
    }

    private static void tickQuakeBlocks(PlayerState state) {
        if (state.quakeBlocks.isEmpty()) {
            return;
        }
        Iterator<GroundQuake> it = state.quakeBlocks.iterator();
        while (it.hasNext()) {
            GroundQuake q = it.next();
            if (q.delay > 0) {
                q.delay--;
                continue;
            }
            if (q.age >= QUAKE_DURATION_TICKS) {
                q.display.discard();
                it.remove();
                continue;
            }
            q.age++;
            double lift = QUAKE_HEIGHT * Math.sin(Math.PI * q.age / QUAKE_DURATION_TICKS);
            q.display.setPos(q.base.x, q.base.y + lift, q.base.z);
        }
    }

    private static void clearQuakeBlocks(PlayerState state) {
        for (GroundQuake q : state.quakeBlocks) {
            q.display.discard();
        }
        state.quakeBlocks.clear();
    }
}
