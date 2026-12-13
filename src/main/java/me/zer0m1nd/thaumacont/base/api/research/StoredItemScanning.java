package me.zer0m1nd.thaumacont.base.api.research;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.research.*;
import me.zer0m1nd.thaumacont.base.network.*;

/** Scans one physical stored stack with the same identity, prerequisites, rewards and events as a dropped item. */
public final class StoredItemScanning {
    private StoredItemScanning(){}
    public static void scan(ServerPlayer player,ItemStack stack){
        if(stack.isEmpty())return;
        var observation=new ItemEntity(player.serverLevel(),player.getX(),player.getY(),player.getZ(),stack.copyWithCount(1));
        var target=ScanTargetResolver.entity(observation).orElse(null);if(target==null)return;
        var data=KnowledgeSavedData.get(player.getServer());data.ensure(player.getUUID(),player.getRandom()::nextInt);
        if(!target.canTrack(data.snapshot(player.getUUID()).orElseThrow(),PlayerKnowledge.ScanMode.THAUMOMETER))return;
        var result=data.update(player.getUUID(),player.getRandom()::nextInt,knowledge->target.completeWithClue(knowledge,
                me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog(),PlayerKnowledge.ScanMode.THAUMOMETER,
                me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.aspectPoolSoftCap.get(),ResearchCatalogs.rules(),player.getRandom()::nextInt));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new me.zer0m1nd.thaumacont.base.api.research.ScanEvent(player,target,result.scan()));
        TCNetwork.send(player,ScanFeedbackPacket.from(result.scan()));
        result.clue().ifPresent(key->TCNetwork.send(player,new CluePacket(key)));
    }
}
