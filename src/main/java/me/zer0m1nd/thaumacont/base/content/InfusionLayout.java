package me.zer0m1nd.thaumacont.base.content;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/** TC4's ordered scan and truncated float symmetry score, without loading additional chunks. */
public record InfusionLayout(List<BlockPos> pedestals,int symmetry) {
    public static final TagKey<Block> STABILIZERS=TagKey.create(Registries.BLOCK,ResourceLocation.parse("thaumacontinuum:infusion_stabilizers"));
    public static final TagKey<net.minecraft.world.item.Item> STABILIZER_ITEMS=TagKey.create(Registries.ITEM,STABILIZERS.location());
    public InfusionLayout { pedestals=List.copyOf(pedestals); }

    private record SectionSlice(int cx,int sy,int cz) {}

    public static InfusionLayout scan(Level level,BlockPos matrix) {
        int minCx=(matrix.getX()-12)>>4, maxCx=(matrix.getX()+12)>>4;
        int minCz=(matrix.getZ()-12)>>4, maxCz=(matrix.getZ()+12)>>4;
        int spanX=maxCx-minCx+1, spanZ=maxCz-minCz+1;
        LevelChunk[] chunks=new LevelChunk[spanX*spanZ];
        for(int cx=minCx;cx<=maxCx;cx++)for(int cz=minCz;cz<=maxCz;cz++){
            if(level.hasChunk(cx,cz))chunks[(cx-minCx)*spanZ+(cz-minCz)]=level.getChunk(cx,cz);
        }
        var pedestals=new ArrayList<BlockPos>();
        var stabilizers=new ArrayList<BlockPos>();
        var stabilizerSet=new HashSet<Long>();
        int minBuild=level.getMinBuildHeight(), maxBuild=level.getMaxBuildHeight();
        for (int x=-12;x<=12;x++) for (int z=-12;z<=12;z++) {
            if (x==0 && z==0) continue;
            int wx=matrix.getX()+x, wz=matrix.getZ()+z;
            var chunk=chunks[((wx>>4)-minCx)*spanZ+((wz>>4)-minCz)];
            if (chunk==null) continue;
            boolean foundPedestal=false;
            boolean inPedestalRange=Math.abs(x)<=8 && Math.abs(z)<=8;
            for (int depth=-5;depth<=10;depth++) {
                int wy=matrix.getY()-depth;
                if (wy<minBuild || wy>=maxBuild) continue;
                var state=chunk.getBlockState(new BlockPos(wx,wy,wz));
                if (state.isAir()) continue;
                var pos=new BlockPos(wx,wy,wz);
                if (!foundPedestal && depth>0 && inPedestalRange && state.hasBlockEntity()
                        && chunk.getBlockEntity(pos) instanceof ArcanePedestalBlockEntity) {
                    pedestals.add(pos); foundPedestal=true; continue;
                }
                if (stabilizesState(level,chunk,pos,state)) {
                    stabilizers.add(pos);
                    stabilizerSet.add(pos.asLong());
                }
            }
        }
        int score=0;
        for (var pos:pedestals) {
            var c1=chunks[((pos.getX()>>4)-minCx)*spanZ+((pos.getZ()>>4)-minCz)];
            var pedestal=c1!=null && c1.getBlockEntity(pos) instanceof ArcanePedestalBlockEntity p ? p : null;
            boolean occupied=pedestal!=null && !pedestal.isEmpty();
            if (pedestal!=null) score+=occupied ? 3 : 2;
            var mirror=mirror(matrix,pos);
            if (mirror.getY()>=minBuild && mirror.getY()<maxBuild) {
                int mcx=mirror.getX()>>4, mcz=mirror.getZ()>>4;
                var c2=(mcx>=minCx&&mcx<=maxCx&&mcz>=minCz&&mcz<=maxCz)?chunks[(mcx-minCx)*spanZ+(mcz-minCz)]:null;
                if (c2!=null && c2.getBlockEntity(mirror) instanceof ArcanePedestalBlockEntity other) {
                    score-=2; if (occupied && !other.isEmpty()) score--;
                }
            }
        }
        float decorative=0;
        for (var pos:stabilizers) {
            decorative+=.1f;
            var mirror=mirror(matrix,pos);
            if (stabilizerSet.contains(mirror.asLong())) decorative-=.2f;
            else if (mirror.getY()>=minBuild && mirror.getY()<maxBuild) {
                int mcx=mirror.getX()>>4, mcz=mirror.getZ()>>4;
                var c2=(mcx>=minCx&&mcx<=maxCx&&mcz>=minCz&&mcz<=maxCz)?chunks[(mcx-minCx)*spanZ+(mcz-minCz)]:null;
                if (c2!=null) {
                    var mState=c2.getBlockState(mirror);
                    if (!mState.isAir() && stabilizesState(level,c2,mirror,mState)) decorative-=.2f;
                }
            }
        }
        return new InfusionLayout(me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.orderedInfusion.get()?InfusionOrder.clockwise(matrix,pedestals):pedestals,(int)(score+decorative));
    }

    /** Snapshot section palettes + BE metadata on the server thread (~0.02 ms), compute 9,984-block layout off-thread. */
    public static void scanAsync(ServerLevel level,BlockPos matrix,Consumer<InfusionLayout> callback) {
        int minCx=(matrix.getX()-12)>>4, maxCx=(matrix.getX()+12)>>4;
        int minCz=(matrix.getZ()-12)>>4, maxCz=(matrix.getZ()+12)>>4;
        int minBuild=level.getMinBuildHeight(), maxBuild=level.getMaxBuildHeight();
        int minY=Math.max(minBuild,matrix.getY()-10), maxY=Math.min(maxBuild-1,matrix.getY()+5);
        int minSy=minY>>4, maxSy=maxY>>4;
        var loadedChunks=new HashSet<Long>();
        var sections=new HashMap<SectionSlice,PalettedContainer<BlockState>>();
        var pedestalOccupied=new HashMap<Long,Boolean>();
        var apiStabilisers=new HashSet<Long>();
        for(int cx=minCx;cx<=maxCx;cx++)for(int cz=minCz;cz<=maxCz;cz++){
            var chunk=level.getChunkSource().getChunkNow(cx,cz);
            if(chunk==null)continue;
            loadedChunks.add(net.minecraft.world.level.ChunkPos.asLong(cx,cz));
            boolean hasApiBlock=false;
            for(int sy=minSy;sy<=maxSy;sy++){
                int idx=chunk.getSectionIndexFromSectionY(sy);
                if(idx<0||idx>=chunk.getSectionsCount())continue;
                var sec=chunk.getSection(idx);
                if(sec.hasOnlyAir())continue;
                var copy=sec.getStates().copy();
                sections.put(new SectionSlice(cx,sy,cz),copy);
                if(copy.maybeHas(s->s.getBlock() instanceof me.zer0m1nd.thaumacont.base.api.crafting.IInfusionStabiliser))hasApiBlock=true;
            }
            for(var beEntry:chunk.getBlockEntities().entrySet()){
                var p=beEntry.getKey();
                if(Math.abs(p.getX()-matrix.getX())>12||Math.abs(p.getZ()-matrix.getZ())>12||p.getY()<minY||p.getY()>maxY)continue;
                var be=beEntry.getValue();
                if(be instanceof ArcanePedestalBlockEntity ped)pedestalOccupied.put(p.asLong(),!ped.isEmpty());
                else if(be instanceof me.zer0m1nd.thaumacont.base.api.crafting.IInfusionStabiliser stab && stab.canStabiliseInfusion(level,p))apiStabilisers.add(p.asLong());
            }
            if(hasApiBlock){
                int bx0=Math.max(cx<<4,matrix.getX()-12), bx1=Math.min((cx<<4)+15,matrix.getX()+12);
                int bz0=Math.max(cz<<4,matrix.getZ()-12), bz1=Math.min((cz<<4)+15,matrix.getZ()+12);
                for(int x=bx0;x<=bx1;x++)for(int z=bz0;z<=bz1;z++)for(int y=minY;y<=maxY;y++){
                    var p=new BlockPos(x,y,z);
                    if(chunk.getBlockState(p).getBlock() instanceof me.zer0m1nd.thaumacont.base.api.crafting.IInfusionStabiliser stab && stab.canStabiliseInfusion(level,p))
                        apiStabilisers.add(p.asLong());
                }
            }
        }
        boolean ordered=me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.orderedInfusion.get();
        CompletableFuture.supplyAsync(()->{
            var pedestals=new ArrayList<BlockPos>();
            var stabilizers=new ArrayList<BlockPos>();
            var stabilizerSet=new HashSet<Long>();
            for(int x=-12;x<=12;x++)for(int z=-12;z<=12;z++){
                if(x==0&&z==0)continue;
                int wx=matrix.getX()+x, wz=matrix.getZ()+z;
                if(!loadedChunks.contains(net.minecraft.world.level.ChunkPos.asLong(wx>>4,wz>>4)))continue;
                boolean foundPedestal=false;
                boolean inPedestalRange=Math.abs(x)<=8&&Math.abs(z)<=8;
                for(int depth=-5;depth<=10;depth++){
                    int wy=matrix.getY()-depth;
                    if(wy<minBuild||wy>=maxBuild)continue;
                    var sec=sections.get(new SectionSlice(wx>>4,wy>>4,wz>>4));
                    var state=sec==null?Blocks.AIR.defaultBlockState():sec.get(wx&15,wy&15,wz&15);
                    if(state.isAir())continue;
                    long packed=BlockPos.asLong(wx,wy,wz);
                    if(!foundPedestal&&depth>0&&inPedestalRange&&pedestalOccupied.containsKey(packed)){
                        pedestals.add(new BlockPos(wx,wy,wz));foundPedestal=true;continue;
                    }
                    if(stabilizesPure(state,packed,apiStabilisers)){
                        stabilizers.add(new BlockPos(wx,wy,wz));
                        stabilizerSet.add(packed);
                    }
                }
            }
            int score=0;
            for(var pos:pedestals){
                Boolean occ=pedestalOccupied.get(pos.asLong());
                boolean occupied=Boolean.TRUE.equals(occ);
                if(occ!=null)score+=occupied?3:2;
                var mirror=mirror(matrix,pos);
                Boolean mirrorOcc=pedestalOccupied.get(mirror.asLong());
                if(mirrorOcc!=null){
                    score-=2;
                    if(occupied&&mirrorOcc)score--;
                }
            }
            float decorative=0;
            for(var pos:stabilizers){
                decorative+=.1f;
                var mirror=mirror(matrix,pos);
                long mPacked=mirror.asLong();
                if(stabilizerSet.contains(mPacked))decorative-=.2f;
                else if(mirror.getY()>=minBuild&&mirror.getY()<maxBuild&&loadedChunks.contains(net.minecraft.world.level.ChunkPos.asLong(mirror.getX()>>4,mirror.getZ()>>4))){
                    var sec=sections.get(new SectionSlice(mirror.getX()>>4,mirror.getY()>>4,mirror.getZ()>>4));
                    var mState=sec==null?Blocks.AIR.defaultBlockState():sec.get(mirror.getX()&15,mirror.getY()&15,mirror.getZ()&15);
                    if(!mState.isAir()&&stabilizesPure(mState,mPacked,apiStabilisers))decorative-=.2f;
                }
            }
            return new InfusionLayout(ordered?InfusionOrder.clockwise(matrix,pedestals):pedestals,(int)(score+decorative));
        },Util.backgroundExecutor()).whenComplete((result,error)->{
            if(error==null&&result!=null)level.getServer().execute(()->callback.accept(result));
        });
    }

    private static boolean stabilizesPure(BlockState state,long packedPos,Set<Long> apiStabilisers) {
        if (state.is(STABILIZERS)) return true;
        if (apiStabilisers.contains(packedPos)) return true;
        var item=state.getBlock().asItem();
        return item!=net.minecraft.world.item.Items.AIR && item.builtInRegistryHolder().is(STABILIZER_ITEMS);
    }

    private static boolean stabilizesState(Level level,LevelChunk chunk,BlockPos pos,BlockState state) {
        if (state.is(STABILIZERS)) return true;
        var item=state.getBlock().asItem();
        if (item!=net.minecraft.world.item.Items.AIR && item.builtInRegistryHolder().is(STABILIZER_ITEMS)) return true;
        if (state.getBlock() instanceof me.zer0m1nd.thaumacont.base.api.crafting.IInfusionStabiliser block) return block.canStabiliseInfusion(level,pos);
        if (state.hasBlockEntity() && chunk.getBlockEntity(pos) instanceof me.zer0m1nd.thaumacont.base.api.crafting.IInfusionStabiliser entity) return entity.canStabiliseInfusion(level,pos);
        return false;
    }

    private static BlockPos mirror(BlockPos matrix,BlockPos pos) { return new BlockPos(matrix.getX()*2-pos.getX(),pos.getY(),matrix.getZ()*2-pos.getZ()); }
}
