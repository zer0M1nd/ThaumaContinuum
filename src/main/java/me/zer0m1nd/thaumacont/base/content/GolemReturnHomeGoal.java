package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;

/** Return to the actual work point via pathfinding, teleporting home if no return path exists. */
public class GolemReturnHomeGoal extends GolemMoveToGoal {
    private int unreachableTicks;
    private long nextPathCheckTick;
    public GolemReturnHomeGoal(GolemWorkHost host) { super(host); }

    @Override protected BlockPos destination() { return host.home(); }

    @Override protected boolean arrived() {
        return GolemHomeReturn.arrivedAtReturnDestination(host);
    }

    @Override public void start() {
        unreachableTicks = 0;
        nextPathCheckTick = 0;
        super.start();
    }

    @Override protected void moveMobToBlock() {
        var path = GolemHomeReturn.planWalkHome(host);
        if (path != null) {
            unreachableTicks = 0;
            GolemHomeReturn.followPath(host, path);
        } else {
            mob.getNavigation().stop();
            nextPathCheckTick = mob.level().getGameTime() + 5;
        }
    }

    @Override public void tick() {
        // Vanilla MoveToBlockGoal would periodically replace this multi-target path
        // with a route to the exact anchor. Keep the timeout and drive our own replans.
        tryTicks++;
        mob.getNavigation().setSpeedModifier(host.navigationSpeed());
        if (arrived()) {
            unreachableTicks = 0;
            return;
        }
        var nav = mob.getNavigation();
        var live = nav.getPath();
        boolean needsPath = nav.isDone() || live == null || !live.canReach();
        if (!needsPath) {
            unreachableTicks = 0;
            return;
        }
        long now = mob.level().getGameTime();
        unreachableTicks++;
        boolean fallback = GolemHomeReturn.shouldTeleport(mob, unreachableTicks);
        if (now >= nextPathCheckTick || fallback) {
            nextPathCheckTick = now + 5;
            var path = GolemHomeReturn.planWalkHome(host);
            if (path != null) {
                unreachableTicks = 0;
                GolemHomeReturn.followPath(host, path);
                return;
            }
            nav.stop();
        }
        if (fallback && GolemHomeReturn.teleportHome(host)) {
            unreachableTicks = 0;
        }
    }

    @Override public void stop() {
        unreachableTicks = 0;
        nextPathCheckTick = 0;
        super.stop();
    }
}
