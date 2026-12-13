package me.zer0m1nd.thaumacont.base.content;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public class GolemFillTravelGoal extends GolemMoveToGoal {
    public GolemFillTravelGoal(GolemWorkHost host) { super(host); }
    @Override protected boolean arrived() { return GolemWorkRange.reaches(host,blockPos); }
    @Override protected BlockPos destination() {
        return source(host);
    }
    static BlockPos source(GolemWorkHost host) {
        if (!host.carried().isEmpty() || !(host.mob().level() instanceof net.minecraft.server.level.ServerLevel level))return null;
        var goods=new LinkedHashMap<BlockPos,ItemStack>();
        var bindings=GolemMarkedInventories.positions(host,false);
        var missing=host.filters().isEmpty()?List.<ItemStack>of(ItemStack.EMPTY):host.missingItems();
        if(missing==null)return null;
        for(var pos:bindings){
            if(!pos.closerToCenterThan(host.mob().position(),host.configuration().range())
                    || GolemInventoryViews.same(level,pos,host.homeInventory()))continue;
            for(var stack:missing){
                var colors=stack.isEmpty()?List.of((byte)-1):host.filters().matchingColors(stack,host.configuration());
                boolean available=colors.stream().flatMap(color->host.markers().faces(pos,level.dimension().location(),color).stream())
                        .map(side->GolemInventoryViews.single(level,pos,side))
                        .anyMatch(view->!(stack.isEmpty()?GolemItemTransfer.first(view,host.carrySpace(),false)
                                :GolemItemTransfer.extract(view,stack,stack.getCount(),host.configuration(),false)).isEmpty());
                if(available){goods.put(pos,stack);break;}
            }
        }
        var target=host.configuration().chooseContainer(host,goods.keySet());
        host.watched(target==null?ItemStack.EMPTY:goods.get(target).copy());
        return target;
    }
}
