package me.zer0m1nd.thaumacont.base.api.client;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Client listeners receive completed scans only after connection and dimension validation. */
public final class ProspectingResults {
    public record Mark(int x,int y,int z,int value) {}
    public record Scan(ResourceLocation dimension,BlockPos center,List<Mark> marks){
        public Scan{center=center.immutable();marks=List.copyOf(marks);}
    }
    private static final ExtensionRegistry<Consumer<Scan>> LISTENERS=new ExtensionRegistry<>();
    public static void register(String id,int priority,Consumer<Scan> listener){LISTENERS.register(id,priority,listener);}
    public static void accepted(ResourceLocation dimension,BlockPos center,java.util.function.Supplier<List<Mark>> marks){
        var listeners=LISTENERS.entries();if(listeners.isEmpty())return;
        var scan=new Scan(dimension,center,marks.get());for(var e:listeners)e.value().accept(scan);
    }
    private ProspectingResults(){}
}
