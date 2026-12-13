package me.zer0m1nd.thaumacont.base.research;
import java.util.*;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemStackAspects;
import me.zer0m1nd.thaumacont.base.aspect.item.StackAspectBonuses;
/** Read-only container display; unknown aspects never expose their identity or quantity. */
public  class InventoryAspectDisplay {
    public record Icon(String tag,int amount,int extra) {
        public Icon(String tag,int amount) { this(tag,amount,0); }
        public int total() { return amount+extra; }
    }
    private InventoryAspectDisplay() {}
    public static boolean visible(boolean normallyVisible,boolean shift) { return normallyVisible!=shift; }
    public static List<Icon> resolveSelf(net.minecraft.server.level.ServerPlayer player,PlayerKnowledge knowledge) {
        var target=ScanTargetResolver.entity(player).orElse(null);
        if(target==null||knowledge==null||target.identity().isEmpty()||!knowledge.scanned(target.kind(),target.identity().get()))return List.of();
        return presentTarget(target.kind(),target.identity().get(),target.aspects(),new AspectAmounts(),knowledge);
    }
    public static List<Icon> resolve(ItemStack stack,PlayerKnowledge knowledge) {
        if(stack.isEmpty() || knowledge==null)return List.of();
        if(!knowledge.scanned(PlayerKnowledge.ScanKind.OBJECT,ScanIdentity.item(stack)))return List.of();
        var split=ItemStackAspects.resolveSplit(stack).orElse(null);
        if(split==null)return List.of(new Icon(ScanIdentity.EMPTY_ICON,0,0));
        return present(ScanIdentity.item(stack),split.intrinsic(),split.extra(),knowledge);
    }
    public static List<Icon> present(String identity,AspectAmounts amounts,PlayerKnowledge knowledge){
        return presentTarget(PlayerKnowledge.ScanKind.OBJECT,identity,amounts,new AspectAmounts(),knowledge);
    }
    public static List<Icon> present(String identity,AspectAmounts intrinsic,AspectAmounts extra,PlayerKnowledge knowledge){
        return presentTarget(PlayerKnowledge.ScanKind.OBJECT,identity,intrinsic,extra,knowledge);
    }
    public static List<Icon> presentTarget(PlayerKnowledge.ScanKind kind,String identity,AspectAmounts amounts,PlayerKnowledge knowledge){
        return presentTarget(kind,identity,amounts,new AspectAmounts(),knowledge);
    }
    public static List<Icon> presentTarget(PlayerKnowledge.ScanKind kind,String identity,AspectAmounts intrinsic,AspectAmounts extra,PlayerKnowledge knowledge){
        if(knowledge==null||!knowledge.scanned(kind,identity))return List.of();
        var base=intrinsic==null?new AspectAmounts():intrinsic;
        var bonus=extra==null?new AspectAmounts():extra;
        var total=new StackAspectBonuses.Split(base,bonus).total();
        if(total.isEmpty())return List.of(new Icon(ScanIdentity.EMPTY_ICON,0,0));
        var projected=me.zer0m1nd.thaumacont.base.api.research.ScannerViews.inventory(new me.zer0m1nd.thaumacont.base.api.research.ScannerViews.Inventory(kind,identity,total,knowledge));
        if(projected.isPresent())return projected.get();
        var aspects=new ArrayList<Aspect>(total.aspects());
        aspects.sort(Comparator.comparingInt((Aspect a)->total.amount(a)).reversed()
                .thenComparing(Comparator.comparingInt((Aspect a)->base.amount(a)).reversed())
                .thenComparing(Aspect::tag));
        return aspects.stream().map(a->knowledge.knows(a)?new Icon(a.tag(),base.amount(a),bonus.amount(a)):new Icon("",0,0)).toList();
    }
}
