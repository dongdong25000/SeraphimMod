package com.seraphim.mod.entity;

import com.seraphim.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

// 玩家鹰面头颅施法实体：仅存在于服务端驱动技能与同步视觉数据，客户端用 PlayerEagleEyeCastRenderer
// 复用 EagleEyeGeometry 渲染与 BOSS 第三阶段相同的万目天视；施法期间每 tick 跟随玩家眼睛位置与水平朝向
public class PlayerEagleEyeCastEntity extends Entity implements EagleEyeVisualSource {
    // 索敌模式：严格一一对应敌对 / 中立+敌对 / 全部生物
    public static final int MODE_HOSTILE = 0;
    public static final int MODE_NEUTRAL_HOSTILE = 1;
    public static final int MODE_ALL = 2;
    public static final int MODE_COUNT = 3;

    private static final EntityDataAccessor<Integer> DATA_SKILL_TICKS =
            SynchedEntityData.defineId(PlayerEagleEyeCastEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_GAZE =
            SynchedEntityData.defineId(PlayerEagleEyeCastEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_RAYS =
            SynchedEntityData.defineId(PlayerEagleEyeCastEntity.class, EntityDataSerializers.STRING);

    @Nullable
    private UUID casterUuid;
    private int targetMode;
    @Nullable
    private ServerPlayer caster;
    private final EagleEyeSkillController controller;
    private boolean started;

    public PlayerEagleEyeCastEntity(EntityType<? extends PlayerEagleEyeCastEntity> entityType, Level level) {
        super(entityType, level);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.controller = new EagleEyeSkillController(new PlayerCaster(), false);
    }

    public static PlayerEagleEyeCastEntity spawn(ServerLevel level, ServerPlayer caster, int targetMode) {
        PlayerEagleEyeCastEntity entity = new PlayerEagleEyeCastEntity(ModEntities.PLAYER_EAGLE_EYE_CAST.get(), level);
        entity.caster = caster;
        entity.casterUuid = caster.getUUID();
        entity.targetMode = targetMode;
        entity.syncAnchor(caster);
        level.addFreshEntity(entity);
        return entity;
    }

    public static boolean hasActiveCast(ServerLevel level, ServerPlayer player) {
        AABB area = player.getBoundingBox().inflate(32.0D);
        return !level.getEntitiesOfClass(PlayerEagleEyeCastEntity.class, area,
                cast -> cast.isOwnedBy(player.getUUID())).isEmpty();
    }

    public boolean isOwnedBy(UUID uuid) {
        return uuid != null && uuid.equals(this.casterUuid);
    }

    private void syncAnchor(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        this.setPos(eye.x, eye.y, eye.z);
        this.setYRot(player.getYRot());
    }

    @Nullable
    private ServerPlayer resolveCaster(ServerLevel level) {
        if (this.casterUuid == null) {
            return null;
        }
        if (this.caster != null && this.caster.getUUID().equals(this.casterUuid)
                && this.caster.level() == level && !this.caster.isRemoved()) {
            return this.caster;
        }
        return level.getEntity(this.casterUuid) instanceof ServerPlayer player ? player : null;
    }

    // 视线与眼轮半径较大，放宽渲染距离避免远距离/高速移动时整片眼轮被剔除
    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128.0D * 128.0D;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SKILL_TICKS, 0);
        builder.define(DATA_GAZE, "");
        builder.define(DATA_RAYS, "");
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (this.controller.isActive()) {
            this.controller.abort();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ServerPlayer player = this.resolveCaster(serverLevel);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            if (this.controller.isActive()) {
                this.controller.abort();
            }
            this.discard();
            return;
        }
        this.caster = player;
        this.syncAnchor(player);
        if (!this.started) {
            this.started = true;
            this.controller.startCast(serverLevel);
            return;
        }
        this.controller.tick(serverLevel);
        if (!this.controller.isActive()) {
            this.discard();
        }
    }

    @Override
    public int getEagleEyeSkillTicks() {
        return this.entityData.get(DATA_SKILL_TICKS);
    }

    public void setEagleEyeSkillTicks(int ticks) {
        this.entityData.set(DATA_SKILL_TICKS, ticks);
    }

    @Override
    public String getEagleEyeGaze() {
        return this.entityData.get(DATA_GAZE);
    }

    public void setEagleEyeGaze(String encoded) {
        this.entityData.set(DATA_GAZE, encoded == null ? "" : encoded);
    }

    @Override
    public String getEagleEyeRays() {
        return this.entityData.get(DATA_RAYS);
    }

    public void setEagleEyeRays(String encoded) {
        this.entityData.set(DATA_RAYS, encoded == null ? "" : encoded);
    }

    // 敌对判定：原版与模组标准的 Enemy 接口优先，并兼容仅注册为 MONSTER 类别的模组敌对生物
    private static boolean isHostileMob(LivingEntity entity) {
        if (entity instanceof Enemy) {
            return true;
        }
        return entity instanceof Mob && entity.getType().getCategory() == MobCategory.MONSTER;
    }

    // 玩家施法者适配：技能核心逻辑仍由 EagleEyeSkillController 承担，此处只提供锚点与索敌模式过滤
    private final class PlayerCaster implements EagleEyeCaster {
        @Override
        public Entity entity() {
            return caster != null ? caster : PlayerEagleEyeCastEntity.this;
        }

        @Override
        public boolean isValidCaster() {
            return caster != null && caster.isAlive() && !caster.isSpectator() && !caster.isRemoved()
                    && PlayerEagleEyeCastEntity.this.isAlive()
                    && caster.level() == PlayerEagleEyeCastEntity.this.level();
        }

        @Override
        public Vec3 eyeCenterWorld(int eye) {
            return EagleEyeLayout.playerEyeCenterWorld(this.entity(), eye);
        }

        @Override
        public float yawDegrees() {
            return this.entity().getYRot();
        }

        @Override
        public boolean isValidTarget(LivingEntity candidate) {
            if (candidate == null || candidate == caster) {
                return false;
            }
            if (candidate.isRemoved() || !candidate.isAlive() || candidate.isSpectator()) {
                return false;
            }
            if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
                return false;
            }
            // 不把同模组友方召唤物/核心匕首纳入玩家技能目标，避免误伤自己的辅助单位
            if (candidate instanceof SolarSpiritEntity || candidate instanceof CoreDaggerEntity
                    || candidate instanceof PlayerCoreDaggerEntity) {
                return false;
            }
            return switch (targetMode) {
                case MODE_HOSTILE -> isHostileMob(candidate);
                case MODE_NEUTRAL_HOSTILE -> isHostileMob(candidate) || candidate instanceof NeutralMob;
                default -> true;
            };
        }

        @Override
        public void setSkillTicks(int ticks) {
            PlayerEagleEyeCastEntity.this.setEagleEyeSkillTicks(ticks);
        }

        @Override
        public void setGaze(String encoded) {
            PlayerEagleEyeCastEntity.this.setEagleEyeGaze(encoded);
        }

        @Override
        public void setRays(String encoded) {
            PlayerEagleEyeCastEntity.this.setEagleEyeRays(encoded);
        }
    }
}
