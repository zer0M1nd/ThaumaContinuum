package me.zer0m1nd.thaumacont.base.content;

import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.pathfinder.Path;

/** A bounded, departure-time round-trip itinerary from departure through work stops back to home. */
public final class GolemTaskRoute {
    public record Leg(BlockPos destination, Path path, ItemEntity item, boolean returning) {
        public Leg(BlockPos destination, Path path) { this(destination, path, null, false); }
        public Leg(BlockPos destination, Path path, ItemEntity item) { this(destination, path, item, false); }
        static Leg returning(BlockPos home, Path path) { return new Leg(home, path, null, true); }
    }
    private record Stop(BlockPos pos, ItemEntity item) {}
    private final GolemWorkHost host;
    private final ArrayDeque<Leg> legs = new ArrayDeque<>();
    private int unreachableReturnTicks;
    private long nextReturnRepath;

    public GolemTaskRoute(GolemWorkHost host) { this.host = host; }

    public boolean plan(Collection<BlockPos> candidates) {
        return plan(candidates, 1);
    }

    public boolean plan(Collection<BlockPos> candidates, int accuracy) {
        return plan(candidates, accuracy, pos -> Set.of(pos));
    }

    public boolean plan(Collection<BlockPos> candidates, int accuracy, Function<BlockPos, Set<BlockPos>> approaches) {
        return planStops(candidates.stream().distinct().map(pos -> new Stop(pos, null)).toList(),
                accuracy, stop -> approaches.apply(stop.pos()));
    }

    boolean planItems(List<ItemEntity> candidates) {
        return planStops(candidates.stream().limit(128).map(item -> new Stop(item.blockPosition(), item)).toList(),
                0, stop -> GolemDoorNavigation.entityTargets(stop.item()));
    }

    private boolean planStops(List<Stop> stops, int accuracy, Function<Stop, Set<BlockPos>> approaches) {
        legs.clear();
        unreachableReturnTicks = 0;
        nextReturnRepath = 0;
        if (stops.isEmpty() || !(host.mob().getNavigation() instanceof GolemDoorNavigation navigation)) return false;
        var homeTargets = GolemHomeReturn.targets(host);
        if (homeTargets.isEmpty()) return false;
        var remaining = new ArrayList<>(stops);
        var start = host.mob().blockPosition();
        Path lastReturnPath = null;
        int nodes = 0, attempts = 0;
        navigation.beginBatchPlan(host.home());
        try {
            // Inaccessible or non-returnable candidates count against attempts so a sealed pit
            // cannot trigger unbounded A* work in a single server tick.
            while (!remaining.isEmpty() && legs.size() < 16 && nodes < 1024 && attempts++ < 64) {
                final var origin = start;
                var next = legs.isEmpty() && remaining.get(0).item() != null ? remaining.get(0)
                        : remaining.stream().min(Comparator.comparingDouble(stop -> origin.distSqr(stop.pos()))).orElseThrow();
                remaining.remove(next);
                if (!host.mob().level().hasChunkAt(next.pos())) continue;
                var item = next.item();
                Path path;
                BlockPos endPos;
                if (legs.isEmpty() && item != null && GolemGatherGoal.withinPickupReach(host, item)) {
                    path = new Path(List.of(), start, true);
                    endPos = start;
                } else {
                    path = navigation.planFrom(start, approaches.apply(next), accuracy);
                    if (path == null || !path.canReach() || path.getNodeCount() == 0) continue;
                    endPos = path.getEndNode().asBlockPos();
                }
                Path returnPath = GolemHomeReturn.planToHome(host, navigation, endPos, homeTargets);
                if (returnPath == null) {
                    attempts++;
                    continue;
                }
                if (legs.isEmpty() && item != null)
                    remaining.removeIf(stop -> !ItemStack.isSameItemSameTags(item.getItem(), stop.item().getItem()));
                legs.add(new Leg(next.pos().immutable(), path, item, false));
                start = endPos;
                lastReturnPath = returnPath;
                nodes += path.getNodeCount();
            }
        } finally {
            navigation.endBatchPlan();
        }
        if (legs.isEmpty()) return false;
        if (lastReturnPath != null) {
            legs.add(Leg.returning(host.home().immutable(), lastReturnPath));
        }
        return true;
    }

    public boolean empty() { return legs.isEmpty(); }
    public boolean returning() { return !legs.isEmpty() && legs.peek().returning(); }
    public BlockPos target() { return legs.isEmpty() || legs.peek().returning() ? null : legs.peek().destination(); }
    Leg current() { return legs.peek(); }
    public boolean canReturnHome(BlockPos from) { return GolemHomeReturn.planToHome(host, from) != null; }

    public void start() {
        unreachableReturnTicks = 0;
        nextReturnRepath = 0;
        if (legs.isEmpty()) {
            host.mob().getNavigation().stop();
            publish();
            return;
        }
        var leg = legs.peek();
        if (leg.returning()) {
            startReturnLeg(leg);
            return;
        }
        if (leg.path().getNodeCount() > 0)
            host.mob().getNavigation().moveTo(leg.path(), host.navigationSpeed());
        else host.mob().getNavigation().stop();
        publish();
    }

    private void startReturnLeg(Leg leg) {
        if (GolemHomeReturn.arrivedAtReturnDestination(host)) {
            clear();
            host.mob().getNavigation().stop();
            return;
        }
        var mob = host.mob();
        var nav = mob.getNavigation();
        var path = leg.path();
        if (path != null && path.canReach() && path.getNodeCount() > 0
                && path.getNode(0).asBlockPos().closerToCenterThan(mob.position(), 2)
                && isPathStillOpen(mob.level(), path)) {
            GolemHomeReturn.followPath(host, path);
            publish();
            return;
        }
        var replanned = GolemHomeReturn.planWalkHome(host);
        if (replanned != null) {
            legs.poll();
            legs.addFirst(Leg.returning(host.home().immutable(), replanned));
            GolemHomeReturn.followPath(host, replanned);
        } else {
            nav.stop();
        }
        publish();
    }

    private static boolean isPathStillOpen(net.minecraft.world.level.Level level, Path path) {
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            var pos = path.getNode(i).asBlockPos();
            if (!level.hasChunkAt(pos)) return false;
            var state = level.getBlockState(pos);
            if (me.zer0m1nd.thaumacont.base.api.golems.GolemPathHazards.contains(state)
                    || me.zer0m1nd.thaumacont.base.api.golems.GolemPathHazards.contains(level.getBlockState(pos.below()))) {
                return false;
            }
            if (GolemDoorNavigation.usable(state)) continue;
            var shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty() && shape.max(net.minecraft.core.Direction.Axis.Y) >= 1.0) return false;
        }
        return true;
    }

    /** Abandons remaining work stops and immediately executes the return leg to home. */
    public void beginReturn() {
        while (!legs.isEmpty() && !legs.peek().returning()) legs.remove();
        if (legs.isEmpty()) {
            if (GolemHomeReturn.arrivedAtReturnDestination(host)) {
                clear();
                host.mob().getNavigation().stop();
                return;
            }
            var replanned = GolemHomeReturn.planWalkHome(host);
            legs.add(Leg.returning(host.home().immutable(),
                    replanned != null ? replanned : new Path(List.of(), host.home(), false)));
        }
        start();
    }

    /** Advances the active return-to-home leg, teleporting home if pathfinding fails. */
    public void tickReturn() {
        if (!returning()) return;
        if (GolemHomeReturn.arrivedAtReturnDestination(host)) {
            clear();
            host.mob().getNavigation().stop();
            return;
        }
        var mob = host.mob();
        var nav = mob.getNavigation();
        nav.setSpeedModifier(host.navigationSpeed());
        var live = nav.getPath();
        boolean needsRepath = nav.isDone() || live == null || !live.canReach();
        if (!needsRepath) {
            unreachableReturnTicks = 0;
            return;
        }
        long now = mob.level().getGameTime();
        unreachableReturnTicks++;
        boolean fallback = GolemHomeReturn.shouldTeleport(mob, unreachableReturnTicks);
        if (now >= nextReturnRepath || fallback) {
            nextReturnRepath = now + 5;
            var replanned = GolemHomeReturn.planWalkHome(host);
            if (replanned != null) {
                unreachableReturnTicks = 0;
                legs.poll();
                legs.addFirst(Leg.returning(host.home().immutable(), replanned));
                GolemHomeReturn.followPath(host, replanned);
                publish();
                return;
            }
            nav.stop();
        }
        if (fallback && GolemHomeReturn.teleportHome(host)) {
            clear();
        }
    }

    public void advance() { if (!legs.isEmpty()) legs.remove(); start(); }

    void advanceItems(java.util.function.Predicate<ItemEntity> valid) {
        if (!legs.isEmpty()) legs.remove();
        while (!legs.isEmpty() && !legs.peek().returning() && !valid.test(legs.peek().item())) legs.remove();
        start();
    }

    public void clear() {
        legs.clear();
        unreachableReturnTicks = 0;
        nextReturnRepath = 0;
        publish();
    }

    private void publish() {
        if (host instanceof GolemEntity golem) golem.taskRoute(legs.stream().map(Leg::path).toList());
    }
}
