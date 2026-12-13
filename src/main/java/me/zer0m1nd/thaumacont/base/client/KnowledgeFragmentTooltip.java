package me.zer0m1nd.thaumacont.base.client;

import java.util.Comparator;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectNbt;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.content.TCItems;

/** ItemResource's optional stored-aspect names, separate from scan-derived tooltips. */
@Mod.EventBusSubscriber(modid = ThaumaContinuum.MOD_ID, value = Dist.CLIENT)
public  class KnowledgeFragmentTooltip {
    private KnowledgeFragmentTooltip() {}
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if(AspectTooltips.enabled())return;
        var stack = event.getItemStack();
        if (!(stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.StoredAspectItem) || !stack.hasTag() || event.getEntity() == null) return;
        var knowledge = ClientKnowledge.displaySnapshot();
        var stored = AspectNbt.read(stack.getTag(), TCAspects.catalog()).amounts();
        var names = stored.view().keySet().stream()
                .sorted(Comparator.comparing(Aspect::tag))
                .map(aspect -> knowledge.filter(state -> state.knows(aspect)).isPresent()
                        ? Component.literal(me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(aspect).displayName() + (stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.ManaBeanItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.WispEssenceItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssenceCrystalItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssentiaPhialItem || stack.getItem() instanceof me.zer0m1nd.thaumacont.base.content.EssentiaJarItem ? " x" + stored.amount(aspect) : "")) : Component.translatable("tc.aspect.unknown"))
                .toList();
        event.getToolTip().addAll(Math.min(1, event.getToolTip().size()), names);
    }
}
