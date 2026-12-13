package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.world.entity.ai.goal.GoalSelector;

/** Mob normally skips goal selection on alternate ticks, regardless of the task's interval. */
final class GolemGoalSelector extends GoalSelector {
    private final GolemWorkHost host;
    private boolean selectingOnLightTick;

    GolemGoalSelector(GolemWorkHost host) {
        super(() -> host.mob().level().getProfiler());
        this.host = host;
    }

    static boolean refreshDue(GolemWorkHost host) {
        return host.mob().tickCount % Math.max(1, host.workDelay()) == 0;
    }

    @Override public void tickRunningGoals(boolean tickAll) {
        if (!tickAll && refreshDue(host)) {
            selectingOnLightTick = true;
            try {
                // tick() arbitrates goals, then calls tickRunningGoals(true) exactly once.
                super.tick();
            } finally {
                selectingOnLightTick = false;
            }
        } else {
            super.tickRunningGoals(tickAll && !selectingOnLightTick);
        }
    }
}
