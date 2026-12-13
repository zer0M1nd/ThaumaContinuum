package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import net.minecraft.world.item.context.BlockPlaceContext;

public  class EssentiaJarItem extends BlockItem implements StoredAspectItem {
    private final boolean portable;
    public EssentiaJarItem(boolean voidJar,boolean portable) {
        this(voidJar ? TCArcane.VOID_JAR.get() : TCArcane.ESSENTIA_JAR.get(),portable);
    }
    protected EssentiaJarItem(EssentiaJarBlock block,boolean portable) {
        super(block,new Properties().stacksTo(portable ? 1 : 64));
        this.portable=portable;
    }
    public int capacity() { return 64; }
    public boolean voidJar() { return getBlock()==TCArcane.VOID_JAR.get(); }
    protected net.minecraft.world.item.Item form(boolean filled) {
        return filled ? (voidJar() ? TCItems.FILLED_VOID_JAR.get() : TCItems.FILLED_ESSENTIA_JAR.get()) : getBlock().asItem();
    }
    public ItemStack withContents(ItemStack original,AspectAmounts contents) {
        boolean labeled=original.hasTag() && original.getTag().contains("AspectFilter");
        var result=new ItemStack(form(labeled || !contents.isEmpty()));
        if(original.hasTag())result.setTag(original.getTag().copy());
        if(contents.isEmpty())result.removeTagKey("Aspects");
        else setStoredAspects(result,contents);
        return result;
    }
    protected boolean portable(ItemStack stack) { return portable; }
    @Override public me.zer0m1nd.thaumacont.base.aspect.AspectAmounts scanAspects(net.minecraft.world.item.ItemStack stack) {
        return new me.zer0m1nd.thaumacont.base.aspect.AspectAmounts();
    }
    @Override public String getDescriptionId() { return portable ? getBlock()==TCArcane.VOID_JAR.get() ? "item.thaumacontinuum.filled_void_jar" : "item.thaumacontinuum.filled_essentia_jar" : super.getDescriptionId(); }
    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() { return me.zer0m1nd.thaumacont.base.client.EssentiaJarRenderer.itemRenderer(); }
        });
    }
    @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack,net.minecraft.world.level.Level level,java.util.List<net.minecraft.network.chat.Component> lines,net.minecraft.world.item.TooltipFlag flags) {
        if(me.zer0m1nd.thaumacont.base.client.AspectTooltips.enabled())return;
        if (!stack.hasTag()) return;
        me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().find(stack.getTag().getString("AspectFilter")).ifPresent(filter->lines.add(
                (me.zer0m1nd.thaumacont.base.client.ClientKnowledge.snapshot().map(k->k.knows(filter)).orElse(false) ? net.minecraft.network.chat.Component.literal(me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.display(filter).displayName())
                        : net.minecraft.network.chat.Component.translatable("tc.aspect.unknown")).withStyle(net.minecraft.ChatFormatting.DARK_PURPLE)));
    }
    @Override public InteractionResult place(BlockPlaceContext context) {
        boolean filledBefore=portable(context.getItemInHand());
        var result=super.place(context);
        if (filledBefore && result.consumesAction() && context.getPlayer()!=null && context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
        return result;
    }
    @Override public void registerBlocks(java.util.Map<net.minecraft.world.level.block.Block,net.minecraft.world.item.Item> map,net.minecraft.world.item.Item item) {
        // Filled forms place the same block but must not replace its ordinary asItem() identity.
        if (!portable) super.registerBlocks(map,item);
    }
}
