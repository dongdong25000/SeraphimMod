package com.seraphim.mod.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;

// 地面寻路与飞行控制共用同一套 Navigation：飞行状态期间屏蔽移动指令与路径跟随，避免与飞行控制器争夺移动权
public class SeraphimGroundNavigation extends GroundPathNavigation {
    public SeraphimGroundNavigation(Mob mob, Level level) {
        super(mob, level);
    }

    private boolean flightLocked() {
        return this.mob instanceof SeraphimFlyer flyer
                && (flyer.isFlightActive() || flyer.isMovementLockedBySkill());
    }

    @Override
    public boolean moveTo(Entity target, double speedModifier) {
        return !this.flightLocked() && super.moveTo(target, speedModifier);
    }

    @Override
    public boolean moveTo(double x, double y, double z, double speedModifier) {
        return !this.flightLocked() && super.moveTo(x, y, z, speedModifier);
    }

    @Override
    public boolean moveTo(double x, double y, double z, int accuracy, double speedModifier) {
        return !this.flightLocked() && super.moveTo(x, y, z, accuracy, speedModifier);
    }

    @Override
    public boolean moveTo(Path path, double speedModifier) {
        return !this.flightLocked() && super.moveTo(path, speedModifier);
    }

    @Override
    public void recomputePath() {
        if (!this.flightLocked()) {
            super.recomputePath();
        }
    }

    @Override
    public void tick() {
        if (this.flightLocked()) {
            this.stop();
            return;
        }
        super.tick();
    }
}
