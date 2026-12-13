package me.zer0m1nd.thaumacont.base.migration;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.List;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;

/** Keep existing command blocks, functions and client chat commands callable by their old roots. */
@Mod.EventBusSubscriber(modid=ThaumaContinuum.MOD_ID)
public final class LegacyCommandRoots {
    private LegacyCommandRoots() {}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void register(RegisterCommandsEvent event) { registerAliases(event.getDispatcher()); }

    static <S> void registerAliases(CommandDispatcher<S> dispatcher) {
        var root=dispatcher.getRoot();
        for (var child:List.copyOf(root.getChildren())) {
            if (!(child instanceof LiteralCommandNode<S> target)) continue;
            String name=target.getName();
            String old=SeriesNamespaces.former(name);
            for (int i=name.lastIndexOf('_'); old==null && i>0; i=name.lastIndexOf('_',i-1)) {
                String prefix=SeriesNamespaces.former(name.substring(0,i));
                if (prefix!=null) old=prefix+name.substring(i);
            }
            if (old==null || root.getChild(old)!=null) continue;
            var alias=LiteralArgumentBuilder.<S>literal(old).requires(target.getRequirement());
            if (target.getCommand()!=null) alias.executes(target.getCommand());
            if (target.getRedirect()!=null) alias.forward(target.getRedirect(),target.getRedirectModifier(),target.isFork());
            else target.getChildren().forEach(alias::then);
            dispatcher.register(alias);
        }
    }
}
