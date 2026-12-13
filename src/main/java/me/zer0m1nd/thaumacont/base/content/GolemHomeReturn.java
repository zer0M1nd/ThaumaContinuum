package me.zer0m1nd.thaumacont.base.content;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import me.zer0m1nd.thaumacont.base.api.golems.GolemPathHazards;

/**
 * Shared home-return target resolution, reachability checking, and safe teleport fallback
 * for both multi-stop task routes and GolemReturnHomeGoal.
 */
public final class GolemHomeReturn {
    public static final int GROUNDED_UNREACHABLE_TICKS = 10;
    public static final int AIRBORNE_UNREACHABLE_TICKS = 20;

    private GolemHomeReturn() {}

    public static boolean shouldTeleport(boolean groundedOrInWater, int unreachableTicks) {
        return unreachableTicks >= (groundedOrInWater ? GROUNDED_UNREACHABLE_TICKS : AIRBORNE_UNREACHABLE_TICKS);
    }

    public static boolean shouldTeleport(Mob mob, int unreachableTicks) {
        return shouldTeleport(mob.onGround() || mob.isInWater(), unreachableTicks);
    }

    /** A binding records the clicked block and the cell on its clicked face.
     * Any supported neighbouring stance with a clear interaction ray can finish the return. */
    public static Set<BlockPos> targets(GolemWorkHost host) {
        var level = host.mob().level();
        var home = host.home();
        var bound = host.homeInventory();
        if (!level.hasChunkAt(home) || !level.hasChunkAt(bound)) return Set.of();
        var target = level.isEmptyBlock(bound) ? home : bound;
        var result = new LinkedHashSet<BlockPos>();
        int radius = (int) Math.ceil(2 + me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.golemInteractionBonus.get());
        for (var cell : BlockPos.betweenClosed(target.offset(-radius, -radius, -radius),
                target.offset(radius, radius + 1, radius))) {
            if (level.isOutsideBuildHeight(cell) || !level.hasChunkAt(cell)) continue;
            double y = standingHeight(level, cell);
            if (!Double.isFinite(y)) continue;
            var feet = new Vec3(cell.getX() + 0.5, y, cell.getZ() + 0.5);
            var mob = host.mob();
            if (canInteractFrom(host, feet, target)
                    && level.noCollision(mob, mob.getBoundingBox().move(feet.subtract(mob.position()))))
                result.add(cell.immutable());
        }
        return result;
    }

    private static double standingHeight(Level level, BlockPos cell) {
        var state = level.getBlockState(cell);
        var below = cell.below();
        var support = level.getBlockState(below);
        if (GolemPathHazards.contains(state) || GolemPathHazards.contains(support)) return Double.NaN;
        var shape = state.getCollisionShape(level, cell);
        if (!shape.isEmpty()) {
            double top = shape.max(Direction.Axis.Y);
            return top < 1 ? cell.getY() + top : Double.NaN;
        }
        var floor = support.getCollisionShape(level, below);
        return floor.isEmpty() ? Double.NaN : below.getY() + floor.max(Direction.Axis.Y);
    }

    private static boolean canInteractFrom(GolemWorkHost host, Vec3 feet, BlockPos target) {
        var mob = host.mob();
        double bonus = me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.golemInteractionBonus.get();
        double targetReach = 2 + bonus;
        if (target.distToCenterSqr(feet) > targetReach * targetReach) return false;
        var eye = feet.add(0, mob.getEyeHeight(), 0);
        var hit = mob.level().clip(new ClipContext(eye, target.getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

    static boolean interactionStance(GolemWorkHost host, BlockPos cell) {
        var level = host.mob().level();
        var bound = host.homeInventory();
        if (!level.hasChunkAt(cell) || !level.hasChunkAt(bound)) return false;
        double y = standingHeight(level, cell);
        return Double.isFinite(y) && canInteractFrom(host, new Vec3(cell.getX() + .5, y, cell.getZ() + .5),
                level.isEmptyBlock(bound) ? host.home() : bound);
    }

    public static Path planToHome(GolemWorkHost host, BlockPos from) {
        if (!(host.mob().getNavigation() instanceof GolemDoorNavigation navigation)) return null;
        if (from.equals(host.mob().blockPosition()) && directlyAtHome(host))
            return new Path(List.of(), from.immutable(), true);
        return planToHome(host, navigation, from, targets(host));
    }

    static void followPath(GolemWorkHost host, Path path) {
        if (host.mob().getNavigation() instanceof GolemDoorNavigation navigation)
            navigation.moveToHome(path, host.navigationSpeed());
    }

    /** Walk distant returns in bounded legs without increasing the search radius of work goals. */
    static Path planWalkHome(GolemWorkHost host) {
        var mob = host.mob();
        if (!(mob.getNavigation() instanceof GolemDoorNavigation navigation)) return null;
        var from = mob.blockPosition();
        var home = host.home();
        if (directlyAtHome(host)) return new Path(List.of(), from, true);
        double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
        var destinations = from.distSqr(home) > range * range ? Set.of(home) : targets(host);
        if (destinations.isEmpty()) return null;
        var path = navigation.planFrom(from, destinations, 0);
        if (path == null || path.canReach()) return path;
        // A* can exhaust its node budget before the distance limit, too. Walk the
        // reachable prefix only when its endpoint brings us closer to the selected stance.
        if (path.getNodeCount() <= 1) return null;
        var waypoint = path.getEndNode().asBlockPos();
        if (waypoint.distSqr(path.getTarget()) >= from.distSqr(path.getTarget())) return null;
        var nodes = new ArrayList<Node>(path.getNodeCount());
        for (int i = 0; i < path.getNodeCount(); i++) nodes.add(path.getNode(i));
        return new Path(nodes, waypoint, true);
    }

    public static Path planToHome(GolemWorkHost host, GolemDoorNavigation navigation, BlockPos from, Set<BlockPos> homeTargets) {
        if (homeTargets.isEmpty()) return null;
        if (homeTargets.contains(from) && (!from.equals(host.mob().blockPosition()) || directlyAtHome(host)))
            return new Path(List.of(), from.immutable(), true);
        var path = navigation.planFrom(from, homeTargets, 0);
        return path != null && path.canReach() ? path : null;
    }

    public static boolean directlyAtHome(GolemWorkHost host) {
        var mob = host.mob();
        var level = mob.level();
        var bound = host.homeInventory();
        if (!level.hasChunkAt(bound) || !level.hasChunkAt(host.home())) return false;
        var target = level.isEmptyBlock(bound) ? host.home() : bound;
        if (!GolemWorkRange.reaches(host, target)) return false;
        return Math.abs(mob.getY() - standingHeight(level, mob.blockPosition())) < 0.125
                && canInteractFrom(host, mob.position(), target);
    }

    public static boolean withinHomeRange(GolemWorkHost host) {
        var level = host.mob().level();
        var bound = host.homeInventory();
        return level.hasChunkAt(bound) && GolemWorkRange.reaches(host, level.isEmptyBlock(bound) ? host.home() : bound);
    }

    public static boolean isAtHome(GolemWorkHost host) { return directlyAtHome(host); }

    public static boolean arrivedAtReturnDestination(GolemWorkHost host) { return directlyAtHome(host); }

    /** Deterministic preference order for safe home teleport positions: home first, then below, then nearest offsets. */
    static List<BlockPos> teleportCandidates(BlockPos home) {
        var ordered = new ArrayList<BlockPos>(27);
        ordered.add(home.immutable());
        ordered.add(home.below().immutable());
        var rest = new ArrayList<BlockPos>(25);
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x == 0 && z == 0 && (y == 0 || y == -1)) continue;
                    rest.add(home.offset(x, y, z));
                }
            }
        }
        rest.sort(Comparator.comparingInt((BlockPos p) -> Math.abs(p.getY() - home.getY()))
                .thenComparingDouble(p -> p.distSqr(home))
                .thenComparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getZ)
                .thenComparingInt(BlockPos::getY));
        ordered.addAll(rest);
        return ordered;
    }

    /** Teleports the golem safely back to its starting point (home) if the chunk is loaded. */
    public static boolean teleportHome(GolemWorkHost host) {
        var mob = host.mob();
        var level = mob.level();
        var home = host.home();
        if (level.isClientSide || !level.hasChunkAt(home)) return false;
        for (var pos : teleportCandidates(home)) {
            if (tryPlace(host, level, pos, true)) return true;
        }
        return tryPlace(host, level, home, false);
    }

    private static boolean tryPlace(GolemWorkHost host, Level level, BlockPos pos, boolean requireSupport) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)) return false;
        var state = level.getBlockState(pos);
        var belowState = level.getBlockState(pos.below());
        if (GolemPathHazards.contains(state) || GolemPathHazards.contains(belowState)) return false;
        if (!level.getFluidState(pos).isEmpty()) return false;
        VoxelShape shape = state.getCollisionShape(level, pos);
        double landingY;
        if (!shape.isEmpty()) {
            double top = shape.max(Direction.Axis.Y);
            if (top >= 1.0) return false;
            landingY = pos.getY() + top;
        } else {
            VoxelShape belowShape = belowState.getCollisionShape(level, pos.below());
            if (requireSupport && belowShape.isEmpty()) return false;
            landingY = belowShape.isEmpty() ? pos.getY() : pos.getY() - 1.0 + belowShape.max(Direction.Axis.Y);
        }
        var mob = host.mob();
        double targetX = pos.getX() + 0.5;
        double targetZ = pos.getZ() + 0.5;
        if (!level.noCollision(mob, mob.getBoundingBox().move(targetX - mob.getX(), landingY - mob.getY(), targetZ - mob.getZ()))) {
            return false;
        }
        mob.moveTo(targetX, landingY, targetZ, mob.getYRot(), mob.getXRot());
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
        mob.getNavigation().stop();
        if (host instanceof GolemEntity golem) golem.taskRoute(List.of());
        return true;
    }
}
