package me.zer0m1nd.thaumacont.base.content;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Select one cargo type per trip and follow each surviving item at its live position. */
public class GolemGatherGoal extends Goal {
    private final GolemWorkHost host;
    private final GolemTaskRoute route;
    private ItemStack selected = ItemStack.EMPTY;
    private BlockPos trackedCell;
    private long nextRepath;
    private int ticks;

    public GolemGatherGoal(GolemWorkHost host) {
        this.host = host;
        route = new GolemTaskRoute(host);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    private boolean eligible(ItemEntity item) {
        var stack = item.getItem();
        return item.isAlive() && !item.hasPickUpDelay() && !stack.isEmpty()
                && (host.filters().isEmpty() || host.filters().amountNeeded(stack, host.configuration().upgrades(5) > 0) > 0)
                && (selected.isEmpty() || ItemStack.isSameItemSameTags(selected, stack));
    }

    private boolean inWorkArea(ItemEntity item) {
        double range = host.configuration().range();
        return item.level() == host.mob().level() && item.position().distanceToSqr(Vec3.atCenterOf(host.home())) <= range * range;
    }

    static boolean withinPickupReach(GolemWorkHost host, ItemEntity item) {
        return host.mob().distanceToSqr(item) <= 1 && host.mob().getSensing().hasLineOfSight(item);
    }

    @Override public boolean canUse() {
        if (!host.workEnabled() || host.carrySpace() <= 0 || host.mob().tickCount % Math.max(1, host.workDelay()) != 0) return false;
        selected = host.carried();
        var home = host.home();
        var center = Vec3.atCenterOf(home);
        double range = host.configuration().range();
        var area = new AABB(home).inflate(range);
        var candidates = host.mob().level().getEntitiesOfClass(ItemEntity.class, area,
                item -> eligible(item) && item.position().distanceToSqr(center) <= range * range);
        candidates.sort(Comparator.comparingDouble(host.mob()::distanceToSqr));
        if (candidates.isEmpty() || !route.planItems(candidates)) return false;
        selected = route.current().item().getItem().copyWithCount(1);
        return true;
    }

    @Override public boolean canContinueToUse() {
        if (!host.workEnabled() || ticks <= 0 || route.empty()) return false;
        if (route.returning()) return true;
        var carried = host.carried();
        return host.carrySpace() > 0 && (carried.isEmpty() || ItemStack.isSameItemSameTags(selected, carried));
    }

    @Override public void start() {
        ticks = 1200;
        route.start();
        trackLeg();
    }

    @Override public void stop() {
        route.clear();
        host.mob().getNavigation().stop();
        selected = ItemStack.EMPTY;
    }

    private void advance() {
        route.advanceItems(item -> eligible(item) && inWorkArea(item));
        if (route.returning()) ticks = Math.max(ticks, 1200);
        trackLeg();
    }

    private void trackLeg() {
        var leg = route.current();
        if (leg == null || leg.returning()) {
            trackedCell = null;
            return;
        }
        trackedCell = leg.destination();
        nextRepath = 0;
        // An earlier drop may have moved after departure. Start the next leg from our actual position.
        if (leg.path().getNodeCount() > 0 && !leg.path().getNode(0).asBlockPos().closerToCenterThan(host.mob().position(), 2)) {
            trackedCell = null;
            host.mob().getNavigation().stop();
        }
    }

    @Override public void tick() {
        ticks--;
        if (route.returning()) {
            route.tickReturn();
            return;
        }
        var leg = route.current();
        if (leg == null) return;
        var item = leg.item();
        if (!eligible(item) || !inWorkArea(item)) {
            advance();
            return;
        }
        var mob = host.mob();
        mob.getLookControl().setLookAt(item, 30, 30);
        if (withinPickupReach(host, item)) {
            collectNearby();
            if (host.carrySpace() <= 0) {
                route.beginReturn();
                if (route.returning()) ticks = Math.max(ticks, 1200);
                trackLeg();
            } else {
                advance();
            }
            return;
        }
        var nav = mob.getNavigation();
        var cell = item.blockPosition();
        if (cell.equals(trackedCell) && nav.isDone() && mob.getBlockX() == cell.getX() && mob.getBlockZ() == cell.getZ()
                && mob.distanceToSqr(item) <= 2.25 && mob.getSensing().hasLineOfSight(item)) {
            // A walk node ends near the cell center. The item may be at its far corner.
            mob.getMoveControl().setWantedPosition(item.getX(), item.getY(), item.getZ(), host.navigationSpeed());
            return;
        }
        long now = mob.level().getGameTime();
        if (now < nextRepath || cell.equals(trackedCell) && !nav.isDone()) return;
        nextRepath = now + Math.max(1, host.workDelay());
        trackedCell = cell;
        nav.stop();
        var livePath = nav.createPath(item, 0);
        if (livePath == null || !livePath.canReach() || livePath.getNodeCount() == 0
                || !route.canReturnHome(livePath.getEndNode().asBlockPos())
                || !nav.moveTo(livePath, host.navigationSpeed())) advance();
    }

    private void collectNearby() {
        var mob = host.mob();
        for (var item : mob.level().getEntitiesOfClass(ItemEntity.class, mob.getBoundingBox().inflate(1), this::eligible)) {
            if (!inWorkArea(item) || !withinPickupReach(host, item)) continue;
            var carried = host.carried();
            int amount = Math.min(item.getItem().getCount(),
                    Math.min(host.carrySpace(), item.getItem().getMaxStackSize() - carried.getCount()));
            if (amount <= 0) break;
            var picked = item.getItem().copyWithCount(amount);
            var remaining = item.getItem().copy();
            remaining.shrink(amount);
            mob.take(item, amount);
            if (remaining.isEmpty()) item.discard();
            else item.setItem(remaining);
            if (carried.isEmpty()) carried = picked;
            else carried.grow(amount);
            host.carried(carried);
            host.transport().progress();
            ticks = 1200;
            mob.level().playSound(null, mob.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, .2f, 1);
        }
    }
}
