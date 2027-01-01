package com.seraphim.mod.client;

import com.seraphim.mod.entity.PlayerRoarCastEntity;
import com.seraphim.mod.entity.SeraphimPhase3RoarSkillController.RoarState;
import com.seraphim.mod.entity.SeraphimStats;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 客户端玩家翅膀动画状态：服务端通知附近客户端后，由玩家渲染层按实体 tick 播放展开/扇动/淡出
public final class PlayerWingAnimationClient {
    private static final Map<Integer, WingAnimation> ANIMATIONS = new HashMap<>();
    private static final Set<Integer> PERSISTENT = new HashSet<>();
    // 狮面首头颅技能激活期间复用同一套玩家六翼渲染层，不新增第二套翅膀视觉；END 阶段按进度淡出
    private static final Map<Integer, Float> ROAR_ALPHA = new HashMap<>();
    private static final Map<Integer, Float> ROAR_AGE = new HashMap<>();
    private static final long MAX_ENTRY_AGE_TICKS = 400L;

    private PlayerWingAnimationClient() {}

    public static void start(int entityId, int durationTicks) {
        if (durationTicks <= 0) {
            return;
        }
        long now = Minecraft.getInstance().level != null
                ? Minecraft.getInstance().level.getGameTime() : 0L;
        ANIMATIONS.put(entityId, new WingAnimation(durationTicks, now));
    }

    // 四件套飞行状态：持续显示翅膀，直到服务端发送 false
    public static void setPersistent(int entityId, boolean active) {
        if (active) {
            PERSISTENT.add(entityId);
        } else {
            PERSISTENT.remove(entityId);
        }
    }

    public static float getAlpha(Entity entity, float partialTick) {
        Float roarAlpha = ROAR_ALPHA.get(entity.getId());
        if (roarAlpha != null) {
            return roarAlpha;
        }
        if (PERSISTENT.contains(entity.getId())) {
            return 1.0F;
        }
        float age = getAge(entity, partialTick);
        if (age < 0.0F) {
            return 0.0F;
        }
        WingAnimation animation = ANIMATIONS.get(entity.getId());
        if (animation == null) {
            return 0.0F;
        }
        float fadeIn = Mth.clamp(age / 4.0F, 0.0F, 1.0F);
        float fadeOut = 1.0F - Mth.clamp(
                (age - (animation.duration - 4.0F)) / 4.0F, 0.0F, 1.0F);
        return fadeIn * fadeOut;
    }

    public static float getAge(Entity entity, float partialTick) {
        Float roarAge = ROAR_AGE.get(entity.getId());
        if (roarAge != null) {
            return roarAge + partialTick;
        }
        if (PERSISTENT.contains(entity.getId())) {
            return entity.tickCount + partialTick;
        }
        WingAnimation animation = ANIMATIONS.get(entity.getId());
        if (animation == null) {
            return -1.0F;
        }
        if (animation.startTick < 0) {
            animation.startTick = entity.tickCount;
        }
        float age = entity.tickCount + partialTick - animation.startTick;
        if (age < 0.0F) {
            return -1.0F;
        }
        if (age >= animation.duration) {
            ANIMATIONS.remove(entity.getId());
            return -1.0F;
        }
        return age;
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ANIMATIONS.clear();
            PERSISTENT.clear();
            ROAR_ALPHA.clear();
            ROAR_AGE.clear();
            return;
        }
        rebuildRoarWings(mc);
        if (!PERSISTENT.isEmpty()) {
            PERSISTENT.removeIf(id -> !(mc.level.getEntity(id) instanceof Player));
        }
        if (ANIMATIONS.isEmpty()) {
            return;
        }
        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, WingAnimation>> iterator = ANIMATIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            WingAnimation animation = iterator.next().getValue();
            if (now - animation.receivedAt > MAX_ENTRY_AGE_TICKS) {
                iterator.remove();
            }
        }
    }

    // 每客户端 tick 重建狮面首头颅技能玩家集合：蓄力/激活/冲锋期间持续显示，结束阶段按进度淡出
    private static void rebuildRoarWings(Minecraft mc) {
        ROAR_ALPHA.clear();
        ROAR_AGE.clear();
        for (Entity rendered : mc.level.entitiesForRendering()) {
            if (!(rendered instanceof PlayerRoarCastEntity cast)) {
                continue;
            }
            RoarState state = cast.getRoarState();
            if (state == RoarState.IDLE) {
                continue;
            }
            UUID uuid = cast.getCasterUuid();
            for (Player player : mc.level.players()) {
                if (uuid == null || !uuid.equals(player.getUUID())) {
                    continue;
                }
                int id = player.getId();
                if (state == RoarState.END) {
                    float progress = Mth.clamp(cast.getRoarStateTicks()
                            / (float) SeraphimStats.ROAR_END_TICKS, 0.0F, 1.0F);
                    ROAR_ALPHA.put(id, 1.0F - progress);
                    ROAR_AGE.put(id, (float) player.tickCount);
                } else {
                    ROAR_ALPHA.put(id, 1.0F);
                    // 蓄力阶段用技能刻数驱动前 4 tick 的展开动画，激活后按玩家 tick 持续扇动
                    ROAR_AGE.put(id, state == RoarState.ROAR
                            ? (float) cast.getRoarStateTicks() : (float) player.tickCount);
                }
                break;
            }
        }
    }

    private static final class WingAnimation {
        private final int duration;
        private final long receivedAt;
        private int startTick = -1;

        private WingAnimation(int duration, long receivedAt) {
            this.duration = duration;
            this.receivedAt = receivedAt;
        }
    }
}
