package me.zer0m1nd.thaumacont.base.content;

import java.util.EnumSet;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;

/** Eligibility checks only simulate; item extraction happens once when the task starts. */
public class GolemFillTakeGoal extends Goal {
    private final GolemWorkHost host;
    private BlockPos selected,opened;
    private Direction side;
    private int chestTicks;
    public GolemFillTakeGoal(GolemWorkHost host) {this.host=host;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    private ItemStack extract(ServerLevel level, BlockPos pos, Direction face, boolean execute) {
        var inventory = GolemInventoryViews.single(level, pos, face);
        if (host.filters().isEmpty()) return GolemItemTransfer.first(inventory, host.carrySpace(), execute);
        int amount = host.configuration().toggle(0) ? host.carrySpace() : Math.min(host.watched().getCount(), host.carrySpace());
        return GolemItemTransfer.extract(inventory, host.watched(), amount, host.configuration(), execute);
    }
    @Override public boolean canUse() {
        selected=null;
        if(!host.workEnabled() || !(host.mob().level() instanceof ServerLevel level) || !host.carried().isEmpty()
                || host.mob().tickCount % Math.max(1, host.workDelay()) != 0)return false;
        var pos=GolemFillTravelGoal.source(host);
        if(pos!=null && GolemWorkRange.reaches(host,pos)) {
            for(byte color:host.filters().isEmpty() ? java.util.List.of((byte)-1) : host.filters().matchingColors(host.watched(),host.configuration()))
                for(var face:host.markers().faces(pos,level.dimension().location(),color))
                    if(!extract(level,pos,face,false).isEmpty()) {
                        selected=pos;side=face;return true;
                    }
        }
        return false;
    }
    @Override public void start() {
        chestTicks=0;
        if(!(host.mob().level() instanceof ServerLevel level) || selected==null || !host.carried().isEmpty() || !GolemWorkRange.reaches(host,selected,4))return;
        var result=extract(level,selected,side,true);
        if(result.isEmpty())return;
        host.mob().getNavigation().stop();host.carried(result);host.watched(ItemStack.EMPTY);
        host.configuration().transferredAt(selected);
        opened=selected;host.openInventory(opened);chestTicks=5;
    }
    @Override public boolean canContinueToUse(){return host.workEnabled() && chestTicks>0;}
    @Override public void tick(){chestTicks--;}
    @Override public void stop(){if(opened!=null){host.closeInventory(opened);opened=null;}}
}
