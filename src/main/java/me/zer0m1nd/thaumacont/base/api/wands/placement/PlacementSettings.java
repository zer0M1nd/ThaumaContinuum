package me.zer0m1nd.thaumacont.base.api.wands.placement;

import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

public class PlacementSettings {
    private static <T extends Enum<T>> T read(ItemStack wand,String key,String field,T[] values) {
        var tag=wand.getTagElement(key);
        if(tag!=null) for(T value:values) if(value.name().equalsIgnoreCase(tag.getString(field))) return value;
        return values[0];
    }
    public static PlacementMode mode(ItemStack w,String key){return read(w,key,"mode",PlacementMode.values());}
    public static ExtendFilter filter(ItemStack w,String key){return read(w,key,"filter",ExtendFilter.values());}
    public static ExtendLock lock(ItemStack w,String key){return read(w,key,"lock",ExtendLock.values());}
    private static void set(CompoundTag tag,String field,Enum<?> value){tag.putString(field,value.name().toLowerCase(Locale.ROOT));}
    public static void cycleMode(ItemStack w,String key) {
        set(w.getOrCreateTagElement(key),"mode",PlacementMode.values()[(mode(w,key).ordinal()+1)%3]);
    }
    public static void cycleSubOption(ItemStack w,String key) {
        if(mode(w,key)!=PlacementMode.EXTEND)return;
        int option=switch(lock(w,key)){case NONE -> filter(w,key).ordinal(); case HORIZONTAL -> 3; case VERTICAL -> 4;};
        option=(option+1)%5;
        var tag=w.getOrCreateTagElement(key);
        set(tag,"filter",option<3?ExtendFilter.values()[option]:ExtendFilter.SAME_STATE);
        set(tag,"lock",option<3?ExtendLock.NONE:ExtendLock.values()[option-2]);
    }
    public static void toggle(ItemStack wand,String key,boolean shifted,net.minecraft.world.entity.player.Player player) {
        if(shifted) cycleSubOption(wand,key); else cycleMode(wand,key);
        var mode=mode(wand,key);
        var label=net.minecraft.network.chat.Component.translatable("thaumacontinuum.placement."+mode.name().toLowerCase(Locale.ROOT));
        if(mode==PlacementMode.EXTEND) label.append(" · ").append(net.minecraft.network.chat.Component.translatable(
                "thaumacontinuum.placement."+filter(wand,key).name().toLowerCase(Locale.ROOT))).append(" · ").append(
                net.minecraft.network.chat.Component.translatable("thaumacontinuum.placement."+lock(wand,key).name().toLowerCase(Locale.ROOT)));
        player.displayClientMessage(label,true);
    }
}
