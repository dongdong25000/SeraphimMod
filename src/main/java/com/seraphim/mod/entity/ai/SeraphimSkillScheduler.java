package com.seraphim.mod.entity.ai;

import com.seraphim.mod.entity.SeraphimStats;

import javax.annotation.Nullable;

// 特殊技能共享调度：每个技能独立冷却，同一时刻只允许一个技能通过 Goal 标志执行
public final class SeraphimSkillScheduler {
    public enum Skill {
        SOLAR_JUDGMENT(SeraphimStats.SOLAR_SKILL_MIN_RANGE, SeraphimStats.SOLAR_SKILL_MAX_RANGE),
        BLOOD_SLASH(SeraphimStats.BLOOD_SLASH_MIN_RANGE, SeraphimStats.BLOOD_SLASH_MAX_RANGE),
        DIVINE_SHOCKWAVE(0.0D, SeraphimStats.DIVINE_SHOCKWAVE_TRIGGER_RANGE),
        TRI_HEAD_JUDGMENT(SeraphimStats.TRI_HEAD_MIN_RANGE, SeraphimStats.TRI_HEAD_MAX_RANGE);

        private final double minRange;
        private final double maxRange;

        Skill(double minRange, double maxRange) {
            this.minRange = minRange;
            this.maxRange = maxRange;
        }

        public boolean isInRange(double distanceSqr) {
            return distanceSqr >= this.minRange * this.minRange && distanceSqr <= this.maxRange * this.maxRange;
        }
    }

    private final long[] readyTicks = new long[Skill.values().length];
    private Skill lastUsedSkill;
    @Nullable
    private Skill disabledSkill;

    public void setDisabledSkill(@Nullable Skill skill) {
        this.disabledSkill = skill;
    }

    public boolean isReady(Skill skill, long gameTime) {
        return skill != this.disabledSkill && gameTime >= this.readyTicks[skill.ordinal()];
    }

    public void markUsed(Skill skill, long gameTime, int cooldownTicks) {
        this.readyTicks[skill.ordinal()] = gameTime + cooldownTicks;
        this.lastUsedSkill = skill;
    }

    // 在“已就绪且射程覆盖当前距离”的技能中，从上次使用技能的下一个开始循环挑选，保证各技能公平轮换
    public boolean isPreferredTurn(Skill skill, long gameTime, double distanceSqr) {
        Skill[] skills = Skill.values();
        int count = skills.length;
        int lastIndex = this.lastUsedSkill == null ? count - 1 : this.lastUsedSkill.ordinal();
        for (int step = 1; step <= count; step++) {
            Skill candidate = skills[(lastIndex + step) % count];
            if (candidate == this.disabledSkill) {
                continue;
            }
            if (this.isReady(candidate, gameTime) && candidate.isInRange(distanceSqr)) {
                return candidate == skill;
            }
        }
        return true;
    }
}
