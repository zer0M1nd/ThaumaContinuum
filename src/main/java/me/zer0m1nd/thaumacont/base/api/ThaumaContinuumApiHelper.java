package me.zer0m1nd.thaumacont.base.api;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.api.aspects.*;
import me.zer0m1nd.thaumacont.base.research.*;

/** Server-owned knowledge and vis operations. No player-name lookup or client authority. */
public  class ThaumaContinuumApiHelper {
    private ThaumaContinuumApiHelper() {}
    public static AspectList getObjectAspects(ItemStack stack) { return new AspectList(stack); }
    public static boolean isResearchComplete(ServerPlayer player,String key) {
        return KnowledgeSavedData.get(player.server).snapshot(player.getUUID()).map(k->ResearchCatalogs.rules().completed(k,key)).orElse(false);
    }
    public static boolean hasDiscoveredAspect(ServerPlayer player,Aspect aspect) { return KnowledgeSavedData.get(player.server).snapshot(player.getUUID()).map(k->k.knows(aspect.unwrap())).orElse(false); }
    public static AspectList getDiscoveredAspects(ServerPlayer player) {
        var result=new AspectList();KnowledgeSavedData.get(player.server).snapshot(player.getUUID()).ifPresent(k->k.knownAspects().forEach((aspect,amount)->result.add(Aspect.wrap(aspect),amount)));return result;
    }
    public static boolean completeResearch(ServerPlayer player,String key) {
        ResearchCatalogs.catalog().require(key);
        return KnowledgeSavedData.get(player.server).update(player,player.getRandom()::nextInt,k->ResearchCatalogs.progression().completeTrusted(k,key,me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.disableWarp.get()).isPresent());
    }
    public static void addResearchPoints(ServerPlayer player,Aspect aspect,short amount) {
        var reward=KnowledgeSavedData.get(player.server).update(player,player.getRandom()::nextInt,k->{
            var value=aspect.unwrap(); boolean discovered=!k.knows(value); int before=k.poolAmount(value);
            k.changePool(value,amount);
            return new me.zer0m1nd.thaumacont.base.network.ScanFeedbackPacket.Reward(value.tag(),Math.max(0,k.poolAmount(value)-before),discovered);
        });
        if (reward.gainedAmount()>0) me.zer0m1nd.thaumacont.base.network.TCNetwork.send(player,new me.zer0m1nd.thaumacont.base.network.ScanFeedbackPacket(
                me.zer0m1nd.thaumacont.base.research.ScanRules.Status.SUCCESS,"",java.util.List.of(reward)));
    }
    public static void addWarpToPlayer(ServerPlayer player,int amount,boolean temporary) { addWarp(player,amount,temporary?PlayerKnowledge.WarpKind.TEMPORARY:PlayerKnowledge.WarpKind.PERMANENT); }
    public static void addStickyWarpToPlayer(ServerPlayer player,int amount) { addWarp(player,amount,PlayerKnowledge.WarpKind.STICKY); }
    private static void addWarp(ServerPlayer player,int amount,PlayerKnowledge.WarpKind kind) {
        if(amount==0||me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.disableWarp.get())return;
        KnowledgeSavedData.get(player.server).addWarp(player, player.getRandom()::nextInt, kind, amount);
    }
    /** Costs are whole vis points, matching the old helper. Simulation does not change the wand. */
    public static boolean consumeVisFromWand(ItemStack stack,ServerPlayer player,AspectList cost,boolean commit,boolean crafting) {
        return stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem wand&&wand.consumeForPlayer(stack,player,cost.unwrap().view(),true,crafting,commit);
    }
    public static boolean consumeVisFromWandCrafting(ItemStack stack,ServerPlayer player,AspectList cost,boolean commit) { return consumeVisFromWand(stack,player,cost,commit,true); }
    public static boolean consumeVisFromInventory(ServerPlayer player,AspectList costs) { var centivis=new java.util.LinkedHashMap<me.zer0m1nd.thaumacont.base.aspect.Aspect,Integer>();costs.unwrap().view().forEach((aspect,amount)->centivis.put(aspect,Math.multiplyExact(amount,100)));return me.zer0m1nd.thaumacont.base.content.WandInventory.consume(player,centivis); }
    public static AspectList getAllAspects(int amount) { var result=new AspectList();me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().all().forEach(a->result.add(Aspect.wrap(a),amount));return result; }
    public static AspectList getAllCompoundAspects(int amount) { var result=new AspectList();Aspect.getCompoundAspects().forEach(a->result.add(a,amount));return result; }
    public static me.zer0m1nd.thaumacont.base.content.EssentiaTransport getConnectableTile(net.minecraft.world.level.Level level,net.minecraft.core.BlockPos pos,net.minecraft.core.Direction face) {
        var adjacent=pos.relative(face);if(!level.hasChunkAt(adjacent))return null;
        return level.getBlockEntity(adjacent) instanceof me.zer0m1nd.thaumacont.base.content.EssentiaTransport transport&&transport.connectable(face.getOpposite())?transport:null;
    }
}
