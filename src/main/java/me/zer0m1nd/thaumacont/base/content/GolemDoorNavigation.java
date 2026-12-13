package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.pathfinder.*;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.Set;

/** Route planning uses the same hand-openable door contract as vanilla door AI. */
public class GolemDoorNavigation extends GroundPathNavigation {
    private BlockPos plannedStart;
    private PathFinder routeFinder;
    private Path homeApproach;
    private boolean finishesAtBinding;
    private PathNavigationRegion batchRegion;
    void beginBatchPlan() { beginBatchPlan(null); }
    void beginBatchPlan(BlockPos extra) {
        float range=(float)mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        int radius=(int)Math.ceil(range)+12;
        var origin=mob.blockPosition();
        int minX=extra==null?origin.getX():Math.min(origin.getX(),extra.getX());
        int minY=extra==null?origin.getY():Math.min(origin.getY(),extra.getY());
        int minZ=extra==null?origin.getZ():Math.min(origin.getZ(),extra.getZ());
        int maxX=extra==null?origin.getX():Math.max(origin.getX(),extra.getX());
        int maxY=extra==null?origin.getY():Math.max(origin.getY(),extra.getY());
        int maxZ=extra==null?origin.getZ():Math.max(origin.getZ(),extra.getZ());
        batchRegion=new PathNavigationRegion(level,new BlockPos(minX-radius,minY-radius,minZ-radius),new BlockPos(maxX+radius,maxY+radius,maxZ+radius));
    }
    void endBatchPlan() { batchRegion=null; }
    /** A grounded entity can share a cell with a slab, farmland or another collision shape. */
    static Set<BlockPos> entityTargets(Entity target) {
        var feet = target.blockPosition();
        if (target.onGround() && target.getY() > feet.getY()
                && !target.level().getBlockState(feet).getCollisionShape(target.level(), feet, CollisionContext.of(target)).isEmpty()) {
            return Set.of(feet, feet.above());
        }
        return Set.of(feet);
    }
    @Override public Path createPath(Entity target, int accuracy) {
        var cells = entityTargets(target);
        return cells.size() == 1 ? super.createPath(target, accuracy) : createPath(cells, accuracy);
    }
    @Override public boolean moveTo(Entity target, double speed) {
        // A small golem can finish a one-node-short path outside actual melee or pickup reach.
        // Goals keep their own attack/follow distance. Native navigation can still follow a partial path.
        var path = createPath(target, 0);
        return path != null && moveTo(path, speed);
    }
    /** Plan a later leg without moving the entity or replacing its current navigation. */
    public Path planFrom(BlockPos start,BlockPos destination,int accuracy) {
        return planFrom(start,java.util.Set.of(destination),accuracy);
    }
    public Path planFrom(BlockPos start,java.util.Set<BlockPos> destinations,int accuracy) {
        float range=(float)mob.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        int radius=(int)Math.ceil(range)+8;
        var region=batchRegion!=null?batchRegion:new PathNavigationRegion(level,start.offset(-radius,-radius,-radius),start.offset(radius,radius,radius));
        var previousStart=plannedStart;
        try {
            plannedStart=start;
            return routeFinder.findPath(region,mob,destinations,range,accuracy,1.0f);
        } finally { plannedStart=previousStart; }
    }
    public static final net.minecraft.tags.TagKey<Block> AVOID=BlockTags.create(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:golem_path_hazards"));
    public static final net.minecraft.tags.TagKey<Block> PREFERRED=BlockTags.create(net.minecraft.resources.ResourceLocation.parse("thaumacontinuum:golem_preferred_paths"));
    public GolemDoorNavigation(Mob mob,Level level) {super(mob,level);setCanOpenDoors(true);setCanPassDoors(true);setCanFloat(true);}
    @Override public boolean moveTo(Path next, double speed) {
        homeApproach = null;
        return super.moveTo(next, speed);
    }
    void moveToHome(Path next, double speed) {
        if (moveTo(next, speed)) {
            homeApproach = path;
            finishesAtBinding = path.getEndNode() != null && mob instanceof GolemWorkHost host
                    && GolemHomeReturn.interactionStance(host, path.getEndNode().asBlockPos());
        }
    }
    boolean followingHome() { return homeApproach != null && homeApproach == path && !isDone(); }
    @Override public void recomputePath() {
        if(path==null)return;
        if(level.getGameTime()-timeLastRecompute<=20){hasDelayedRecomputation=true;return;}
        boolean returning = path == homeApproach;
        var destination=path.getTarget();
        int accuracy=!path.canReach() || path.getEndNode()==null?0:(int)Math.ceil(path.getEndNode().asBlockPos().distManhattan(destination));
        path=null;
        var replacement=createPath(destination,accuracy);
        if (replacement != null) {
            if (returning) moveToHome(replacement, speedModifier);
            else moveTo(replacement, speedModifier);
        }
        timeLastRecompute=level.getGameTime();hasDelayedRecomputation=false;
    }
    public static boolean usable(net.minecraft.world.level.block.state.BlockState state) {
        return DoorBlock.isWoodenDoor(state)
                ||state.is(BlockTags.FENCE_GATES)&&state.getBlock() instanceof FenceGateBlock;
    }
    @Override protected PathFinder createPathFinder(int nodes) {
        nodeEvaluator=new WalkNodeEvaluator(){
            // Nodes are cached across expansions. Restore the previous incoming edge's surcharge
            // before vanilla evaluates another approach to the very same cell.
            private final java.util.Map<Node, Float> stepCosts = new java.util.IdentityHashMap<>();
            @Override public void done() {
                stepCosts.clear();
                super.done();
            }
            @Override public Node getStart() {
                if (plannedStart==null || plannedStart.equals(mob.blockPosition())) return super.getStart();
                return getStartNode(plannedStart);
            }
            @Override public int getNeighbors(Node[] neighbors,Node current) {
                stepCosts.forEach((node, original) -> node.costMalus = original);
                stepCosts.clear();
                int count=super.getNeighbors(neighbors,current),kept=0;
                boolean aligned=mob instanceof GolemEntity golem && golem.configuration().axisAligned();
                for (int i=0;i<count;i++) {
                    var node=neighbors[i];
                    if (aligned && node.x!=current.x && node.z!=current.z) continue;
                    if (!level.getBlockState(new BlockPos(node.x,node.y-1,node.z)).is(PREFERRED))
                        node.costMalus=Math.max(node.costMalus,2);
                    int rise = node.y - current.y;
                    if (rise != 0) {
                        stepCosts.put(node, node.costMalus);
                        node.costMalus += rise > 0 ? 4.0f * rise : 3.0f * -rise;
                    }
                    neighbors[kept++]=node;
                }
                return kept;
            }
            @Override public BlockPathTypes getBlockPathType(BlockGetter level,int x,int y,int z) {
                var pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                // The support block matters for low machines, in particular moving belts.
                if(me.zer0m1nd.thaumacont.base.api.golems.GolemPathHazards.contains(state)||me.zer0m1nd.thaumacont.base.api.golems.GolemPathHazards.contains(level.getBlockState(pos.below())))return BlockPathTypes.BLOCKED;
                if(usable(state))return state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)
                        ?BlockPathTypes.DOOR_OPEN:BlockPathTypes.DOOR_WOOD_CLOSED;
                return super.getBlockPathType(level,x,y,z);
            }
        };
        routeFinder=new PathFinder(nodeEvaluator,nodes);
        return routeFinder;
    }
    @Override protected void followThePath() {
        // Vanilla may finish a path half a block short of its last node. A stance on the
        // edge of interaction range needs its actual center before the return can finish.
        if (finishesAtBinding && followingHome()
                && path.getNextNodeIndex() == path.getNodeCount() - 1) {
            var feet = path.getNextEntityPos(mob);
            if (Math.abs(mob.getX() - feet.x) > .02 || Math.abs(mob.getZ() - feet.z) > .02) {
                doStuckDetection(getTempMobPos());
                return;
            }
        }
        if (!(mob instanceof GolemEntity golem) || !golem.configuration().axisAligned()) { super.followThePath(); return; }
        var position=getTempMobPos();
        if (path!=null && !path.isDone()) {
            var next=path.getNextEntityPos(mob);
            if (Math.abs(mob.getX()-next.x)<.12 && Math.abs(mob.getZ()-next.z)<.12 && Math.abs(mob.getY()-next.y)<1) path.advance();
        }
        doStuckDetection(position);
    }
}
