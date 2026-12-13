package me.zer0m1nd.thaumacont.base.content;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.api.visnet.VisEndpoint;

/** One graph for block entities and addon parts. World ownership is weak and no query loads chunks. */
@Mod.EventBusSubscriber(modid="thaumacontinuum")
public class VisNetwork {
    private static class Graph {
        final Map<VisEndpoint.Key,WeakReference<VisEndpoint>> nodes=new LinkedHashMap<>();
        final Map<VisEndpoint.Key,VisEndpoint.Key> parents=new LinkedHashMap<>();
        final Map<VisEndpoint.Key,VisEndpoint.Key> cachedRoots=new HashMap<>();
        boolean asyncVerifying;
        long topologyEpoch;
        VisEndpoint get(VisEndpoint.Key key){var ref=nodes.get(key);return ref==null?null:ref.get();}
        void invalidateRoots(){cachedRoots.clear();topologyEpoch++;}
    }
    private record EdgeSnapshot(VisEndpoint.Key childKey,VisEndpoint.Key parentKey,Vec3 from,Vec3 to,BlockPos fromPos,BlockPos toPos,boolean requiresMainThread) {}
    private record SectionKey(int cx,int sy,int cz) {}
    private static final Map<Level,Graph> GRAPHS=new WeakHashMap<>();
    private VisNetwork(){}

    @SubscribeEvent public static void unload(LevelEvent.Unload event){if(event.getLevel() instanceof Level level)GRAPHS.remove(level);}

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event){
        if(event.phase!=TickEvent.Phase.END || event.getServer().getTickCount()%40!=0)return;
        for(var level:event.getServer().getAllLevels()) {
            var graph=GRAPHS.get(level);if(graph==null)continue;
            pruneDead(graph);
            verifyAndConnectAsync(level,graph);
        }
    }

    private static void verifyAndConnectAsync(ServerLevel level,Graph graph){
        if(graph.asyncVerifying)return;
        var edges=new ArrayList<EdgeSnapshot>(graph.parents.size());
        var sections=new HashMap<SectionKey,PalettedContainer<BlockState>>();
        boolean[] missingChunk=new boolean[1];
        for(var entry:List.copyOf(graph.parents.entrySet())){
            var child=graph.get(entry.getKey());var parent=graph.get(entry.getValue());
            if(!edgeMetaValid(child,parent)){detachTree(graph,entry.getKey());continue;}
            var from=child.point();var to=parent.point();
            boolean throughWalls=child.transmitsThroughWalls()&&parent.transmitsThroughWalls();
            boolean dynamic=false;missingChunk[0]=false;
            int minCx=Math.min(BlockPos.containing(from).getX(),BlockPos.containing(to).getX())>>4;
            int maxCx=Math.max(BlockPos.containing(from).getX(),BlockPos.containing(to).getX())>>4;
            int minCz=Math.min(BlockPos.containing(from).getZ(),BlockPos.containing(to).getZ())>>4;
            int maxCz=Math.max(BlockPos.containing(from).getZ(),BlockPos.containing(to).getZ())>>4;
            int minSy=Math.min(BlockPos.containing(from).getY(),BlockPos.containing(to).getY())>>4;
            int maxSy=Math.max(BlockPos.containing(from).getY(),BlockPos.containing(to).getY())>>4;
            for(int cx=minCx;cx<=maxCx&&!missingChunk[0];cx++)for(int cz=minCz;cz<=maxCz&&!missingChunk[0];cz++){
                var chunk=level.getChunkSource().getChunkNow(cx,cz);
                if(chunk==null){missingChunk[0]=true;break;}
                if(throughWalls)continue;
                for(int sy=minSy;sy<=maxSy;sy++){
                    int idx=chunk.getSectionIndexFromSectionY(sy);
                    if(idx<0||idx>=chunk.getSectionsCount())continue;
                    var sec=chunk.getSection(idx);
                    if(sec.hasOnlyAir())continue;
                    var sk=new SectionKey(cx,sy,cz);
                    var copy=sections.computeIfAbsent(sk,ignored->sec.getStates().copy());
                    if(!dynamic&&copy.maybeHas(s->s.hasBlockEntity()||s.getBlock().hasDynamicShape()))dynamic=true;
                }
            }
            if(missingChunk[0]){detachTree(graph,entry.getKey());continue;}
            if(throughWalls)continue; // Chunk presence and edge metadata were still validated.
            edges.add(new EdgeSnapshot(entry.getKey(),entry.getValue(),from,to,child.key().position(),parent.key().position(),dynamic));
        }
        if(edges.isEmpty()){
            for(var ref:List.copyOf(graph.nodes.values())){var node=ref.get();if(live(node))connect(graph,node);}
            return;
        }
        graph.asyncVerifying=true;
        CompletableFuture.supplyAsync(()->{
            var broken=new ArrayList<EdgeSnapshot>();
            for(var e:edges){
                if(e.requiresMainThread())continue;
                if(!visibleSnapshot(e,sections))broken.add(e);
            }
            return broken;
        },Util.backgroundExecutor()).whenComplete((broken,error)->level.getServer().execute(()->{
            var currentGraph=GRAPHS.get(level);
            if(currentGraph!=graph)return;
            graph.asyncVerifying=false;
            if(error!=null){clean(graph);}
            else{
                for(var e:broken)if(Objects.equals(graph.parents.get(e.childKey()),e.parentKey()))detachTree(graph,e.childKey());
                for(var e:edges)if(e.requiresMainThread()&&Objects.equals(graph.parents.get(e.childKey()),e.parentKey())){
                    var child=graph.get(e.childKey());var parent=graph.get(e.parentKey());
                    if(!edgeValid(child,parent))detachTree(graph,e.childKey());
                }
            }
            for(var ref:List.copyOf(graph.nodes.values())){var node=ref.get();if(live(node))connect(graph,node);}
        }));
    }

    private static boolean visibleSnapshot(EdgeSnapshot edge,Map<SectionKey,PalettedContainer<BlockState>> sections){
        return BlockGetter.traverseBlocks(edge.from(),edge.to(),sections,(map,pos)->{
            if(pos.equals(edge.fromPos())||pos.equals(edge.toPos()))return null;
            var sec=map.get(new SectionKey(pos.getX()>>4,pos.getY()>>4,pos.getZ()>>4));
            if(sec==null)return null;
            var state=sec.get(pos.getX()&15,pos.getY()&15,pos.getZ()&15);
            if(state.isAir())return null;
            var shape=state.getCollisionShape(EmptyBlockGetter.INSTANCE,pos,CollisionContext.empty());
            return !shape.isEmpty()&&shape.clip(edge.from(),edge.to(),pos)!=null?Boolean.FALSE:null;
        },ignored->Boolean.TRUE);
    }

    private enum EmptyBlockGetter implements BlockGetter {
        INSTANCE;
        @Override public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos p){return null;}
        @Override public BlockState getBlockState(BlockPos p){return Blocks.AIR.defaultBlockState();}
        @Override public net.minecraft.world.level.material.FluidState getFluidState(BlockPos p){return net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState();}
        @Override public int getHeight(){return 384;}
        @Override public int getMinBuildHeight(){return -64;}
    }

    public static boolean live(VisEndpoint node){
        return node!=null && node.level()!=null && !node.level().isClientSide && node.level().hasChunkAt(node.key().position()) && node.valid();
    }
    private static void requireThread(VisEndpoint node){
        if(node.level()==null || node.level().isClientSide || node.level().getServer()==null || !node.level().getServer().isSameThread())
            throw new IllegalStateException("Vis endpoint changes require the owning server thread");
    }
    public static void register(VisEndpoint node){
        requireThread(node);if(!live(node))return;
        if(node.range()<1 || node.range()>128 || node.attunement()< -1 || node.attunement()>5)throw new IllegalArgumentException("Invalid vis endpoint range/color");
        var graph=GRAPHS.computeIfAbsent(node.level(),unused->new Graph());
        var key=node.key();
        var previous=graph.get(key);
        if(previous!=null && previous!=node && live(previous))throw new IllegalArgumentException("Duplicate live vis endpoint "+key);
        if(previous!=node){
            detachTree(graph,key);
            graph.nodes.put(key,new WeakReference<>(node));
            connect(graph,node);
            return;
        }
        // Periodic 40-tick node heartbeat: verify only this node's own parent link instead of O(N) full-graph clean!
        var parentKey=graph.parents.get(key);
        if(parentKey!=null){
            var parent=graph.get(parentKey);
            if(!edgeValid(node,parent))detachTree(graph,key);
        }
        if(!node.source() && rootFast(graph,node)==null)connect(graph,node);
    }
    public static void unregister(VisEndpoint node){
        if(node.level()==null || node.level().isClientSide)return;
        requireThread(node);var graph=GRAPHS.get(node.level());
        if(graph==null || graph.get(node.key())!=node)return;
        detachTree(graph,node.key());graph.nodes.remove(node.key());graph.invalidateRoots();
    }
    public static void refresh(VisEndpoint node){
        requireThread(node);var graph=GRAPHS.get(node.level());
        if(graph!=null && graph.get(node.key())==node)detachTree(graph,node.key());
    }
    private static void detachTree(Graph graph,VisEndpoint.Key key){
        var pending=new ArrayDeque<VisEndpoint.Key>();var seen=new HashSet<VisEndpoint.Key>();pending.add(key);
        boolean mutated=false;
        while(!pending.isEmpty()){
            var current=pending.remove();if(!seen.add(current))continue;
            for(var edge:List.copyOf(graph.parents.entrySet()))if(edge.getValue().equals(current))pending.add(edge.getKey());
            if(graph.parents.remove(current)!=null){mutated=true;var node=graph.get(current);if(node!=null)node.parentChanged(null);}
        }
        if(mutated)graph.invalidateRoots();
    }
    private static void pruneDead(Graph graph){
        for(var key:List.copyOf(graph.nodes.keySet()))if(!live(graph.get(key))){detachTree(graph,key);graph.nodes.remove(key);graph.invalidateRoots();}
    }
    private static void clean(Graph graph){
        pruneDead(graph);
        for(var edge:List.copyOf(graph.parents.entrySet())){
            var child=graph.get(edge.getKey());var parent=graph.get(edge.getValue());
            if(!edgeValid(child,parent))detachTree(graph,edge.getKey());
        }
    }
    private static boolean edgeMetaValid(VisEndpoint child,VisEndpoint parent){
        if(!live(child)||!live(parent)||!parent.relay()||child.level()!=parent.level()
                ||!child.connectsTo(parent)||!parent.connectsTo(child))return false;
        double distance=child.point().distanceToSqr(parent.point());
        return !child.key().equals(parent.key()) && distance<=(double)child.range()*child.range()
            && (child.attunement()==-1||parent.attunement()==-1||child.attunement()==parent.attunement());
    }
    private static boolean edgeValid(VisEndpoint child,VisEndpoint parent){
        return edgeMetaValid(child,parent) && visible(child,parent);
    }
    private static VisEndpoint rootFast(Graph graph,VisEndpoint node){
        if(!live(node))return null;
        if(node.source())return node;
        var startKey=node.key();
        var cachedKey=graph.cachedRoots.get(startKey);
        if(cachedKey!=null){
            var cachedRoot=graph.get(cachedKey);
            if(live(cachedRoot)&&cachedRoot.source()){
                // Verify all ancestors are still live without raycasting blocks.
                var cur=node;int guard=0;boolean ok=true;
                while(cur!=cachedRoot&&guard++<256){
                    var pk=graph.parents.get(cur.key());
                    var p=pk==null?null:graph.get(pk);
                    if(!edgeMetaValid(cur,p)){detachTree(graph,cur.key());ok=false;break;}
                    cur=p;
                }
                if(ok&&cur==cachedRoot)return cachedRoot;
            }
            graph.cachedRoots.remove(startKey);
        }
        var seen=new HashSet<VisEndpoint.Key>();
        var cur=node;
        while(live(cur)&&seen.add(cur.key())){
            if(cur.source()){graph.cachedRoots.put(startKey,cur.key());return cur;}
            var pk=graph.parents.get(cur.key());
            var parent=pk==null?null:graph.get(pk);
            if(!edgeMetaValid(cur,parent)){if(pk!=null)detachTree(graph,cur.key());return null;}
            cur=parent;
        }
        return null;
    }
    private static void connect(Graph graph,VisEndpoint child){
        if(child.source()||rootFast(graph,child)!=null)return;
        VisEndpoint best=null;double score=Double.MAX_VALUE;
        var childPoint=child.point();
        double maxDistSqr=(double)child.range()*child.range();
        for(var ref:graph.nodes.values()){
            var candidate=ref.get();
            if(candidate==null||candidate==child||!candidate.relay())continue;
            if(child.attunement()!=-1&&candidate.attunement()!=-1&&child.attunement()!=candidate.attunement())continue;
            if(!live(candidate))continue;
            double distance=childPoint.distanceToSqr(candidate.point());
            if(distance>maxDistSqr)continue;
            double value=candidate.source()?distance-child.range()*2:distance;
            if(value>=score)continue;
            if(rootFast(graph,candidate)==null||!edgeValid(child,candidate))continue;
            score=value;best=candidate;
        }
        if(best!=null){graph.parents.put(child.key(),best.key());graph.invalidateRoots();child.parentChanged(best);}
    }
    public static VisEndpoint parent(VisEndpoint child){
        var graph=GRAPHS.get(child.level());if(graph==null)return null;
        var pk=graph.parents.get(child.key());if(pk==null)return null;
        var parent=graph.get(pk);
        if(!edgeValid(child,parent)){detachTree(graph,child.key());return null;}
        return parent;
    }
    /** The background pass maintains idle links. A caller using a link needs the current world's line of sight. */
    private static VisEndpoint checkedRoot(Graph graph, VisEndpoint leaf) {
        var source = rootFast(graph, leaf);
        if (source == null) return null;
        for (var node = leaf; node != source; ) {
            var parent = graph.get(graph.parents.get(node.key()));
            if (!edgeValid(node, parent)) {
                detachTree(graph, node.key());
                return null;
            }
            node = parent;
        }
        return source;
    }
    public static VisEndpoint root(VisEndpoint node){var graph=GRAPHS.get(node.level());return graph==null?null:checkedRoot(graph,node);}
    public static int consume(VisEndpoint leaf,Aspect aspect,int requested){
        if(!live(leaf)||requested<=0||!aspect.isPrimal())return 0;
        requireThread(leaf);var graph=GRAPHS.get(leaf.level());if(graph==null)return 0;
        var source=checkedRoot(graph,leaf);if(source==null)return 0;
        int amount=Math.max(0,Math.min(requested,source.drain(aspect,requested)));
        if(amount>0){
            int guard=0;
            for(var node=leaf;node!=null&&node!=source&&guard++<256;node=parent(node))node.consumed(aspect,amount);
        }
        return amount;
    }
    public static int drain(Level level,BlockPos consumer,Aspect aspect,int requested){
        if(level.isClientSide || !aspect.isPrimal() || requested<=0 || !level.hasChunkAt(consumer))return 0;
        var graph=GRAPHS.get(level);if(graph==null||graph.nodes.isEmpty())return 0;
        var center=Vec3.atCenterOf(consumer);
        Map<VisEndpoint.Key,VisEndpoint> closest=null;
        Map<VisEndpoint.Key,Double> scores=null;
        for(var ref:graph.nodes.values()){
            var candidate=ref.get();
            if(candidate==null||!candidate.relay())continue;
            int r=candidate.range();
            double distance=center.distanceToSqr(candidate.point());
            if(distance<=0 || distance>(double)r*r)continue;
            if(!live(candidate))continue;
            var root=rootFast(graph,candidate);if(root==null)continue;
            if(scores!=null && distance>=scores.getOrDefault(root.key(),Double.MAX_VALUE))continue;
            if(checkedRoot(graph,candidate)==null)continue;
            if(closest==null){closest=new LinkedHashMap<>(4);scores=new HashMap<>(4);}
            scores.put(root.key(),distance);closest.put(root.key(),candidate);
        }
        if(closest==null)return 0;
        int remaining=requested;
        for(var candidate:closest.values()){
            int amount=consume(candidate,aspect,remaining);remaining-=amount;
            if(amount>0)candidate.consumerDrain(consumer,aspect,amount);
            if(remaining==0)break;
        }
        return requested-remaining;
    }
    static boolean visible(VisEndpoint source,VisEndpoint target){
        if(!live(source)||!live(target)||source.level()!=target.level())return false;
        var from=source.point();var to=target.point();
        return BlockGetter.traverseBlocks(from,to,source.level(),(world,pos)->{
            if(pos.equals(source.key().position())||pos.equals(target.key().position()))return null;
            if(!world.hasChunkAt(pos))return Boolean.FALSE;
            if(source.transmitsThroughWalls()&&target.transmitsThroughWalls())return null;
            var state=world.getBlockState(pos);
            if(state.isAir())return null;
            var shape=state.getCollisionShape(world,pos,CollisionContext.empty());
            return !shape.isEmpty()&&shape.clip(from,to,pos)!=null?Boolean.FALSE:null;
        },ignored->Boolean.TRUE);
    }
}
