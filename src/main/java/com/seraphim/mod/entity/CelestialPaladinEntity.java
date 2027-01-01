package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import com.seraphim.mod.registry.ModItems;
import com.seraphim.mod.registry.ModSounds;
import com.seraphim.mod.temple.TempleLayout;
import com.seraphim.mod.temple.TempleSavedData;
import com.seraphim.mod.temple.TempleState;
import com.seraphim.mod.temple.TempleSealType;
import com.seraphim.mod.item.TempleSealItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;

// 天界圣骑士：独立 Boss 实体（单阶段、240 生命、近战 10 伤害/30 刻、3 格攻击距离），
// 拥有旋风斩/突刺斩/神圣重斩三种独立冷却剑术；生命低于 120 进入狂暴（移速 +40%、技能前后摇与冷却减半、技能二连放）；
// 不破坏方块、不离开审判大厅、不自动刷新。
public class CelestialPaladinEntity extends PathfinderMob implements GeoEntity {
    public static final double MAX_HEALTH = 240.0D;
    public static final double ENRAGE_HEALTH_THRESHOLD = 120.0D;
    public static final double ENRAGE_SPEED_BONUS = 0.40D;
    public static final double ENRAGE_TIME_SCALE = 0.5D;
    public static final double ATTACK_DAMAGE = 10.0D;
    public static final double MOVEMENT_SPEED = 0.23D;
    public static final int NORMAL_ATTACK_INTERVAL = 30;
    public static final double ATTACK_REACH = 3.0D;
    public static final int WHIRLWIND_WINDUP = 15;
    public static final int WHIRLWIND_COOLDOWN = 200;
    public static final float WHIRLWIND_DAMAGE = 12.0F;
    public static final double WHIRLWIND_RADIUS = 5.0D;
    public static final int THRUST_WINDUP = 10;
    public static final int THRUST_COOLDOWN = 160;
    public static final float THRUST_DAMAGE = 14.0F;
    public static final double THRUST_RANGE = 7.0D;
    public static final int HEAVY_WINDUP = 30;
    public static final int HEAVY_COOLDOWN = 240;
    public static final float HEAVY_DAMAGE = 20.0F;
    public static final double HEAVY_RADIUS = 5.0D;
    public static final int SKILL_GAP_TICKS = 35;
    private static final double QUAKE_HEIGHT = 0.5D;
    private static final int QUAKE_DURATION_TICKS = 10;

    public static final int SKILL_NONE = 0;
    public static final int SKILL_WHIRLWIND = 1;
    public static final int SKILL_THRUST = 2;
    public static final int SKILL_HEAVY = 3;

    private static final EntityDataAccessor<Integer> DATA_SKILL =
            SynchedEntityData.defineId(CelestialPaladinEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SKILL_TICKS =
            SynchedEntityData.defineId(CelestialPaladinEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SKILL_DURATION =
            SynchedEntityData.defineId(CelestialPaladinEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(CelestialPaladinEntity.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation ENRAGE_SPEED_MODIFIER_ID =
            ResourceLocation.fromNamespaceAndPath(ModEntities.ENTITY_TYPES.getNamespace(), "paladin_enrage_speed");
    private static final AttributeModifier ENRAGE_SPEED_MODIFIER = new AttributeModifier(
            ENRAGE_SPEED_MODIFIER_ID, ENRAGE_SPEED_BONUS, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    @Nullable
    private BlockPos templeCenter;
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean awakeningPlayed;
    private boolean enrageTriggered;
    private boolean comboFollowUp;
    private int normalAttackTimer;
    private int cooldownWhirlwind;
    private int cooldownThrust;
    private int cooldownHeavy;
    private int globalSkillGap;
    private boolean rewardSettled;
    private Vec3 thrustDirection = Vec3.ZERO;
    private final List<GroundQuake> quakeBlocks = new ArrayList<>();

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

    public CelestialPaladinEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, MAX_HEALTH)
                .add(Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE)
                .add(Attributes.MOVEMENT_SPEED, MOVEMENT_SPEED)
                .add(Attributes.FOLLOW_RANGE, 48.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SKILL, SKILL_NONE);
        builder.define(DATA_SKILL_TICKS, 0);
        builder.define(DATA_SKILL_DURATION, 0);
        builder.define(DATA_ENRAGED, false);
    }

    public void bindTempleCenter(BlockPos center) {
        this.templeCenter = center.immutable();
    }

    @Nullable
    public BlockPos getTempleCenter() {
        return this.templeCenter;
    }

    public int getSkillId() {
        return this.entityData.get(DATA_SKILL);
    }

    public int getSkillTicks() {
        return this.entityData.get(DATA_SKILL_TICKS);
    }

    public int getSkillDuration() {
        return this.entityData.get(DATA_SKILL_DURATION);
    }

    public boolean isEnraged() {
        return this.entityData.get(DATA_ENRAGED);
    }

    private void tickEnrageState(ServerLevel level) {
        if (!this.enrageTriggered && this.getHealth() > 0.0F && this.getHealth() < ENRAGE_HEALTH_THRESHOLD) {
            this.enrageTriggered = true;
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    ModSounds.CELESTIAL_PALADIN_ROAR.value(), SoundSource.HOSTILE, 1.5F, 1.0F);
            level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8D, this.getZ(),
                    50, 0.9D, 1.2D, 0.9D, 0.12D);
            level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(
                            new org.joml.Vector3f(1.0F, 0.78F, 0.28F), 1.6F),
                    this.getX(), this.getY() + 1.6D, this.getZ(), 60, 1.1D, 1.3D, 1.1D, 0.08D);
        }
        boolean enraged = this.enrageTriggered && this.getHealth() > 0.0F;
        if (this.entityData.get(DATA_ENRAGED) != enraged) {
            this.entityData.set(DATA_ENRAGED, enraged);
        }
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            boolean has = speed.getModifier(ENRAGE_SPEED_MODIFIER_ID) != null;
            if (enraged && !has) {
                speed.addTransientModifier(ENRAGE_SPEED_MODIFIER);
            } else if (!enraged && has) {
                speed.removeModifier(ENRAGE_SPEED_MODIFIER_ID);
            }
        }
    }

    private int scaledDuration(int baseTicks) {
        return this.isEnraged() ? Math.max(1, (int) Math.ceil(baseTicks * ENRAGE_TIME_SCALE)) : baseTicks;
    }

    private void setSkill(int skill, int duration) {
        this.entityData.set(DATA_SKILL, skill);
        this.entityData.set(DATA_SKILL_TICKS, 0);
        this.entityData.set(DATA_SKILL_DURATION, duration);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel level)) {
            return;
        }
        if (this.fallDistance > 0.0F) {
            this.fallDistance = 0.0F;
        }
        // 首次出现在服务端时播放一次圣光苏醒动画，随后回落待机循环
        if (!this.awakeningPlayed) {
            this.awakeningPlayed = true;
            this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.CELESTIAL_AWAKENING_TRIGGER);
        }
        this.tickEnrageState(level);
        if (this.cooldownWhirlwind > 0) this.cooldownWhirlwind--;
        if (this.cooldownThrust > 0) this.cooldownThrust--;
        if (this.cooldownHeavy > 0) this.cooldownHeavy--;
        if (this.globalSkillGap > 0) this.globalSkillGap--;
        if (this.normalAttackTimer > 0) this.normalAttackTimer--;
        this.tickQuakeBlocks();

        if (this.getSkillId() != SKILL_NONE) {
            this.tickSkillWindup(level);
            return;
        }

        LivingEntity target = this.findHallTarget(level);
        if (target != null) {
            this.setTarget(target);
        } else if (this.getTarget() != null && !this.isValidHallTarget(this.getTarget(), level)) {
            this.setTarget(null);
        }
        LivingEntity current = this.getTarget();
        if (current == null) {
            this.getNavigation().stop();
            return;
        }
        this.getLookControl().setLookAt(current, 30.0F, 30.0F);
        double distSqr = this.distanceToSqr(current);
        double dist = Math.sqrt(distSqr);
        if (this.globalSkillGap <= 0) {
            int chosen = this.chooseSkill(dist);
            if (chosen != SKILL_NONE) {
                this.startSkill(level, current, chosen, false);
                return;
            }
        }
        if (dist > ATTACK_REACH - 0.35D) {
            this.getNavigation().moveTo(current, 1.0D);
        } else {
            this.getNavigation().stop();
            if (this.normalAttackTimer <= 0) {
                this.performNormalAttack(level, current);
            }
        }
        this.clampToHall();
    }

    private boolean isValidHallTarget(LivingEntity target, ServerLevel level) {
        if (!target.isAlive() || target.isSpectator() || target.isRemoved()) return false;
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        if (this.templeCenter == null) return true;
        return TempleLayout.hallBox(this.templeCenter, TempleLayout.JUDGMENT_HALL_BOUNDS).inflate(1.0D)
                .contains(target.position());
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            target = null;
        }
        super.setTarget(target);
    }

    @Nullable
    private LivingEntity findHallTarget(ServerLevel level) {
        if (this.templeCenter == null) {
            LivingEntity best = null;
            double bestDist = Double.MAX_VALUE;
            AABB search = this.getBoundingBox().inflate(24.0D);
            for (Player player : level.getEntitiesOfClass(Player.class, search, p -> isValidHallTarget(p, level))) {
                double d = player.distanceToSqr(this);
                if (d < bestDist) {
                    bestDist = d;
                    best = player;
                }
            }
            return best;
        }
        AABB box = TempleLayout.hallBox(this.templeCenter, TempleLayout.JUDGMENT_HALL_BOUNDS).inflate(1.0D);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player player : level.getEntitiesOfClass(Player.class, box, p -> isValidHallTarget(p, level))) {
            double d = player.distanceToSqr(this);
            if (d < bestDist) {
                bestDist = d;
                best = player;
            }
        }
        return best;
    }

    private int chooseSkill(double dist) {
        // 根据距离与冷却选择：近距离优先神圣重斩，贴身旋风斩，中距离突刺斩；释放后留出间隔避免连续无间隔释放
        if (dist <= 5.2D && this.cooldownHeavy <= 0) return SKILL_HEAVY;
        if (dist <= 4.6D && this.cooldownWhirlwind <= 0) return SKILL_WHIRLWIND;
        if (dist > 2.6D && dist <= 11.0D && this.cooldownThrust <= 0) return SKILL_THRUST;
        return SKILL_NONE;
    }

    private void startSkill(ServerLevel level, LivingEntity target, int skill, boolean followUp) {
        this.comboFollowUp = this.isEnraged() && !followUp;
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        Vec3 dir = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        if (dir.lengthSqr() > 1.0E-4D) {
            dir = dir.normalize();
            this.thrustDirection = dir;
            this.getLookControl().setLookAt(target, 60.0F, 60.0F);
            this.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
            this.setYHeadRot(this.getYRot());
            this.yBodyRot = this.getYRot();
        }
        int baseWindup = switch (skill) {
            case SKILL_WHIRLWIND -> WHIRLWIND_WINDUP;
            case SKILL_THRUST -> THRUST_WINDUP;
            default -> HEAVY_WINDUP;
        };
        this.setSkill(skill, this.scaledDuration(baseWindup));
        String skillTrigger = switch (skill) {
            case SKILL_WHIRLWIND -> SeraphimAnimations.CELESTIAL_WHIRLWIND_TRIGGER;
            case SKILL_THRUST -> SeraphimAnimations.CELESTIAL_THRUST_TRIGGER;
            default -> SeraphimAnimations.CELESTIAL_HEAVY_TRIGGER;
        };
        this.triggerAnim(SeraphimAnimations.CONTROLLER, skillTrigger);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                ModSounds.CELESTIAL_PALADIN_ATTACK.value(), SoundSource.HOSTILE, 0.9F,
                skill == SKILL_HEAVY ? 0.78F : 0.95F);
    }

    private void tickSkillWindup(ServerLevel level) {
        int skill = this.getSkillId();
        int ticks = this.getSkillTicks() + 1;
        this.entityData.set(DATA_SKILL_TICKS, ticks);
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            this.getLookControl().setLookAt(target, 25.0F, 25.0F);
        }
        // 前摇粒子提示
        if (ticks % 2 == 0) {
            int color = skill == SKILL_HEAVY ? 0xFFD24A : (skill == SKILL_WHIRLWIND ? 0xFFFFFF : 0xFFE9A0);
            level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(
                            new org.joml.Vector3f(((color >> 16) & 0xFF) / 255.0F, ((color >> 8) & 0xFF) / 255.0F,
                                    (color & 0xFF) / 255.0F), 1.1F),
                    this.getX(), this.getY() + 1.8D, this.getZ(), 3, 0.4D, 0.5D, 0.4D, 0.02D);
        }
        if (ticks < this.getSkillDuration()) {
            return;
        }
        this.executeSkill(level, skill);
        // 狂暴二连放：第一击结算后取消后摇，立即衔接第二击；第二击结束后才进入减半后的公共后摇
        if (this.comboFollowUp) {
            this.comboFollowUp = false;
            LivingEntity nextTarget = this.getTarget();
            if (nextTarget == null || !nextTarget.isAlive()) {
                nextTarget = this.findHallTarget(level);
            }
            if (nextTarget != null && nextTarget.isAlive() && this.isEnraged()) {
                int nextSkill = this.chooseSkill(Math.sqrt(this.distanceToSqr(nextTarget)));
                if (nextSkill == SKILL_NONE) {
                    nextSkill = skill;
                }
                this.startSkill(level, nextTarget, nextSkill, true);
                return;
            }
        }
        this.setSkill(SKILL_NONE, 0);
        this.globalSkillGap = this.scaledDuration(SKILL_GAP_TICKS);
    }

    private void executeSkill(ServerLevel level, int skill) {
        if (skill == SKILL_WHIRLWIND) {
            this.cooldownWhirlwind = this.scaledDuration(WHIRLWIND_COOLDOWN);
            AABB box = this.getBoundingBox().inflate(WHIRLWIND_RADIUS, 2.0D, WHIRLWIND_RADIUS);
            for (Player player : level.getEntitiesOfClass(Player.class, box, p -> isValidHallTarget(p, level))) {
                double d = player.distanceTo(this);
                if (d <= WHIRLWIND_RADIUS) {
                    Vec3 away = player.position().subtract(this.position());
                    Vec3 flat = away.lengthSqr() > 1.0E-4D ? away.normalize() : this.getLookAngle();
                    this.hitPlayer(player, WHIRLWIND_DAMAGE, flat.x * 1.1D, flat.z * 1.1D);
                }
            }
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX(), this.getY() + 1.2D, this.getZ(),
                    12, 1.6D, 0.4D, 1.6D, 0.02D);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.CELESTIAL_PALADIN_ATTACK.value(),
                    SoundSource.HOSTILE, 1.3F, 1.02F);
        } else if (skill == SKILL_THRUST) {
            this.cooldownThrust = this.scaledDuration(THRUST_COOLDOWN);
            Vec3 start = this.position();
            Vec3 dir = this.thrustDirection.lengthSqr() > 1.0E-4D ? this.thrustDirection : this.getLookAngle();
            Vec3 horizontal = new Vec3(dir.x, 0.0D, dir.z);
            if (horizontal.lengthSqr() > 1.0E-4D) horizontal = horizontal.normalize();
            // 逐格突进并在终点结算直线范围伤害
            Vec3 end = start;
            for (double d = 0.5D; d <= THRUST_RANGE; d += 0.5D) {
                Vec3 candidate = start.add(horizontal.scale(d));
                if (this.templeCenter != null && !TempleLayout.hallBox(this.templeCenter,
                        TempleLayout.JUDGMENT_HALL_BOUNDS).deflate(0.4D).contains(candidate)) {
                    break;
                }
                end = candidate;
            }
            this.setPos(end.x, this.getY(), end.z);
            AABB box = new AABB(Math.min(start.x, end.x), this.getY(), Math.min(start.z, end.z),
                    Math.max(start.x, end.x), this.getY() + 2.6D, Math.max(start.z, end.z)).inflate(1.6D);
            for (Player player : level.getEntitiesOfClass(Player.class, box, p -> isValidHallTarget(p, level))) {
                Vec3 rel = player.position().subtract(start);
                double along = rel.x * horizontal.x + rel.z * horizontal.z;
                double perp = Math.abs(rel.x * horizontal.z - rel.z * horizontal.x);
                if (along >= -0.5D && along <= THRUST_RANGE + 1.0D && perp <= 1.6D) {
                    this.hitPlayer(player, THRUST_DAMAGE, horizontal.x * 0.9D, horizontal.z * 0.9D);
                }
            }
            for (double d = 0.0D; d <= THRUST_RANGE; d += 0.6D) {
                Vec3 p = start.add(horizontal.scale(d));
                level.sendParticles(ParticleTypes.END_ROD, p.x, this.getY() + 1.2D, p.z, 2, 0.1D, 0.2D, 0.1D, 0.01D);
            }
            level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.CELESTIAL_PALADIN_ATTACK.value(),
                    SoundSource.HOSTILE, 1.35F, 1.12F);
        } else if (skill == SKILL_HEAVY) {
            this.cooldownHeavy = this.scaledDuration(HEAVY_COOLDOWN);
            Vec3 look = this.getLookAngle();
            Vec3 forward = new Vec3(look.x, 0.0D, look.z);
            if (forward.lengthSqr() > 1.0E-4D) forward = forward.normalize();
            AABB box = this.getBoundingBox().inflate(HEAVY_RADIUS, 2.0D, HEAVY_RADIUS);
            for (Player player : level.getEntitiesOfClass(Player.class, box, p -> isValidHallTarget(p, level))) {
                Vec3 to = player.position().subtract(this.position());
                double dist = Math.sqrt(to.x * to.x + to.z * to.z);
                if (dist > HEAVY_RADIUS) continue;
                Vec3 flat = dist > 1.0E-3D ? new Vec3(to.x / dist, 0.0D, to.z / dist) : forward;
                double dot = flat.dot(forward);
                if (dot >= 0.3D) {
                    this.hitPlayer(player, HEAVY_DAMAGE, flat.x * 1.6D, flat.z * 1.6D);
                }
            }
            for (double d = 1.0D; d <= HEAVY_RADIUS; d += 0.8D) {
                Vec3 p = this.position().add(forward.scale(d));
                level.sendParticles(ParticleTypes.CRIT, p.x, this.getY() + 0.4D, p.z, 5, 0.6D, 0.3D, 0.6D, 0.02D);
            }
            this.spawnQuakeWave(level, forward);
            level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.CELESTIAL_PALADIN_ATTACK.value(),
                    SoundSource.HOSTILE, 1.55F, 0.72F);
        }
    }

    // 神圣重斩落地：从圣骑士身前起，沿面向方向把扇形范围内的地面方块依次掀起最高 0.5 格后落回
    private void spawnQuakeWave(ServerLevel level, Vec3 forward) {
        int baseY = (int) Math.floor(this.getY()) - 1;
        int radius = (int) Math.ceil(HEAVY_RADIUS);
        Vec3 origin = this.position();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int bx = (int) Math.floor(origin.x) + dx;
                int bz = (int) Math.floor(origin.z) + dz;
                double ox = bx + 0.5D - origin.x;
                double oz = bz + 0.5D - origin.z;
                double dist = Math.sqrt(ox * ox + oz * oz);
                if (dist < 0.8D || dist > HEAVY_RADIUS) continue;
                if ((ox * forward.x + oz * forward.z) / dist < 0.3D) continue;
                BlockPos groundPos = null;
                for (int dy = 0; dy >= -4; dy--) {
                    BlockPos pos = new BlockPos(bx, baseY + dy, bz);
                    BlockState state = level.getBlockState(pos);
                    if (!state.isAir() && state.getFluidState().isEmpty()
                            && state.isFaceSturdy(level, pos, Direction.UP)
                            && level.getBlockState(pos.above()).isAir()) {
                        groundPos = pos;
                        break;
                    }
                }
                if (groundPos == null) continue;
                Display.BlockDisplay display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
                CompoundTag tag = new CompoundTag();
                tag.put("block_state", NbtUtils.writeBlockState(level.getBlockState(groundPos)));
                // BlockDisplay 光照取实体所在格，实体位于实心地块内时为全黑，需采样上方空气格光照覆盖亮度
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
                this.quakeBlocks.add(new GroundQuake(display, Vec3.atLowerCornerOf(groundPos), delay));
            }
        }
    }

    private void tickQuakeBlocks() {
        if (this.quakeBlocks.isEmpty()) return;
        Iterator<GroundQuake> it = this.quakeBlocks.iterator();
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

    private void clearQuakeBlocks() {
        for (GroundQuake q : this.quakeBlocks) {
            q.display.discard();
        }
        this.quakeBlocks.clear();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide) {
            this.clearQuakeBlocks();
        }
        super.remove(reason);
    }

    private void hitPlayer(Player player, float damage, double knockX, double knockZ) {
        boolean hurt = player.hurt(this.damageSources().mobAttack(this), damage);
        if (hurt) {
            player.knockback(1.0D, knockX, knockZ);
            player.hurtMarked = true;
        }
    }

    private void performNormalAttack(ServerLevel level, LivingEntity target) {
        this.normalAttackTimer = NORMAL_ATTACK_INTERVAL;
        this.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        this.triggerAnim(SeraphimAnimations.CONTROLLER, SeraphimAnimations.CELESTIAL_ATTACK_TRIGGER);
        if (target.hurt(this.damageSources().mobAttack(this), (float) ATTACK_DAMAGE)) {
            Vec3 away = target.position().subtract(this.position());
            if (away.lengthSqr() > 1.0E-4D) {
                away = away.normalize();
            }
            target.knockback(0.5D, away.x, away.z);
        }
        level.playSound(null, this.getX(), this.getY(), this.getZ(), ModSounds.CELESTIAL_PALADIN_ATTACK.value(),
                SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    private void clampToHall() {
        if (this.templeCenter == null) return;
        AABB hall = TempleLayout.hallBox(this.templeCenter, TempleLayout.JUDGMENT_HALL_BOUNDS).deflate(0.5D);
        double x = Math.max(hall.minX, Math.min(hall.maxX, this.getX()));
        double z = Math.max(hall.minZ, Math.min(hall.maxZ, this.getZ()));
        if (x != this.getX() || z != this.getZ()) {
            this.setPos(x, this.getY(), z);
        }
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, SeraphimAnimations.CONTROLLER, 2, this::defaultAnimationState)
                .triggerableAnim(SeraphimAnimations.CELESTIAL_AWAKENING_TRIGGER,
                        SeraphimAnimations.CELESTIAL_PALADIN_AWAKENING)
                .triggerableAnim(SeraphimAnimations.CELESTIAL_ATTACK_TRIGGER,
                        SeraphimAnimations.CELESTIAL_PALADIN_ATTACK)
                .triggerableAnim(SeraphimAnimations.CELESTIAL_WHIRLWIND_TRIGGER,
                        SeraphimAnimations.CELESTIAL_PALADIN_WHIRLWIND)
                .triggerableAnim(SeraphimAnimations.CELESTIAL_THRUST_TRIGGER,
                        SeraphimAnimations.CELESTIAL_PALADIN_THRUST)
                .triggerableAnim(SeraphimAnimations.CELESTIAL_HEAVY_TRIGGER,
                        SeraphimAnimations.CELESTIAL_PALADIN_HEAVY));
    }

    private PlayState defaultAnimationState(AnimationState<CelestialPaladinEntity> state) {
        if (state.isMoving()) {
            return state.setAndContinue(SeraphimAnimations.CELESTIAL_PALADIN_WALK);
        }
        return state.setAndContinue(SeraphimAnimations.CELESTIAL_PALADIN_IDLE);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.CELESTIAL_PALADIN_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.CELESTIAL_PALADIN_DEATH.value();
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    @Override
    public void die(DamageSource source) {
        if (!this.rewardSettled && this.level() instanceof ServerLevel level) {
            this.rewardSettled = true;
            this.settleReward(level);
        }
        super.die(source);
    }

    // 服务器一次性结算审判圣印掉落并标记该神殿审判挑战完成；同一只圣骑士只结算一次
    private void settleReward(ServerLevel level) {
        TempleSealType type = TempleSealType.JUDGMENT;
        ItemStack stack = new ItemStack(ModItems.JUDGMENT_SEAL.get());
        String templeId = "";
        int cycle = 0;
        MinecraftServer server = level.getServer();
        if (this.templeCenter != null && server != null) {
            TempleSavedData data = TempleSavedData.get(server);
            TempleState state = data.findAt(this.templeCenter, 2, 2, 2);
            if (state == null) {
                for (TempleState candidate : data.all()) {
                    if (candidate.center.equals(this.templeCenter)) {
                        state = candidate;
                        break;
                    }
                }
            }
            if (state != null) {
                templeId = state.id;
                cycle = state.cycle;
                stack = TempleSealItem.createMarked(type, templeId, cycle);
                if (!state.judgmentDefeated) {
                    state.judgmentDefeated = true;
                    state.paladinSpawned = false;
                    state.paladinUuid = null;
                    data.put(state);
                }
            }
        }
        this.spawnAtLocation(stack, 1.0F);
        // 与审判圣印一同掉落天体圣骑士巨剑，同样只结算一次
        this.spawnAtLocation(new ItemStack(ModItems.CELESTIAL_PALADIN_GREATSWORD.get()), 1.0F);
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.5D, this.getZ(),
                30, 0.8D, 1.0D, 0.8D, 0.04D);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("RewardSettled", this.rewardSettled);
        tag.putBoolean("EnrageTriggered", this.enrageTriggered);
        tag.putInt("CooldownWhirlwind", this.cooldownWhirlwind);
        tag.putInt("CooldownThrust", this.cooldownThrust);
        tag.putInt("CooldownHeavy", this.cooldownHeavy);
        if (this.templeCenter != null) {
            tag.putLong("TempleCenter", this.templeCenter.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.rewardSettled = tag.getBoolean("RewardSettled");
        this.enrageTriggered = tag.getBoolean("EnrageTriggered");
        this.cooldownWhirlwind = tag.getInt("CooldownWhirlwind");
        this.cooldownThrust = tag.getInt("CooldownThrust");
        this.cooldownHeavy = tag.getInt("CooldownHeavy");
        if (tag.contains("TempleCenter")) {
            this.templeCenter = BlockPos.of(tag.getLong("TempleCenter"));
        }
    }
}
