package me.zer0m1nd.thaumacont.base.api.wands.placement;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;

public class PlacementShapes {
    public static List<BlockPos> towardSelf(BlockPos origin,Direction face,Vec3 player,int limit) {
        var axis=face.getAxis();
        double distance=Math.abs(axis.choose(player.x,player.y,player.z)-axis.choose(origin.getX(),origin.getY(),origin.getZ())-.5);
        int count=Math.max(0,(int)Math.min(limit,distance)-1);
        List<BlockPos> result=new ArrayList<>(count);
        for(int i=1;i<=count;i++)result.add(origin.relative(face,i));
        return result;
    }
    public static List<BlockPos> single(BlockPos origin,Direction face){return List.of(origin.relative(face));}
    public static List<BlockPos> extend(Level level,BlockPos origin,Direction face,ExtendFilter filter,ExtendLock lock,
                                        int limit,Predicate<BlockPos> placeable) {
        List<BlockPos> result=new ArrayList<>();
        if(!level.hasChunkAt(origin))return result;
        var base=level.getBlockState(origin);
        Set<BlockPos> visited=new HashSet<>(); var pending=new ArrayDeque<BlockPos>();
        visited.add(origin);pending.add(origin);
        while(!pending.isEmpty() && result.size()<limit) {
            var p=pending.remove();var target=p.relative(face);
            if(!level.hasChunkAt(p)||!level.hasChunkAt(target)||!placeable.test(target))continue;
            var state=level.getBlockState(p);
            boolean match=switch(filter){case SAME_STATE -> state==base; case SAME_BLOCK -> state.is(base.getBlock());
                case ANY_SOLID -> state.isFaceSturdy(level,p,face);};
            if(!match)continue;
            result.add(target);
            for(var direction:Direction.values()){
                if(direction.getAxis()==face.getAxis())continue;
                if(face.getAxis()!=Direction.Axis.Y && (lock==ExtendLock.HORIZONTAL && direction.getAxis()==Direction.Axis.Y
                        || lock==ExtendLock.VERTICAL && direction.getAxis()!=Direction.Axis.Y))continue;
                var next=p.relative(direction);if(visited.add(next))pending.add(next);
            }
        }
        return result;
    }
    public static List<BlockPos> select(ItemStack wand,String key,Level level,BlockHitResult hit,Vec3 player,
            int enlarge,double strength,Predicate<BlockPos> placeable) {
        var p=hit.getBlockPos();var face=hit.getDirection();
        int rank=Math.max(0,Math.min(5,enlarge));
        return switch(PlacementSettings.mode(wand,key)){
            case SINGLE -> single(p,face);
            case TOWARD_SELF -> towardSelf(p,face,player,(int)((16+8*rank)*strength));
            case EXTEND -> extend(level,p,face,PlacementSettings.filter(wand,key),PlacementSettings.lock(wand,key),
                    (int)((9+9*rank)*strength),placeable);
        };
    }
}
