package me.zer0m1nd.thaumacont.base.content;

import java.util.function.Consumer;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/** The picked research variant retains its old icon, but places a plain table as TC4 did. */
public  class TableItem extends LegacyWoodBlockItem {
    private final boolean research;
    public TableItem(boolean research) { super(TCTables.TABLE.get(), new Properties()); this.research = research; }
    public boolean research() { return research; }
    @Override public void registerBlocks(java.util.Map<net.minecraft.world.level.block.Block, net.minecraft.world.item.Item> map,
            net.minecraft.world.item.Item item) {
        if (!research) super.registerBlocks(map, item);
    }
    @Override public String getDescriptionId() { return research ? "block.thaumacontinuum.research_table" : "block.thaumacontinuum.table"; }
    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return me.zer0m1nd.thaumacont.base.client.TableItemRenderer.instance();
            }
        });
    }
}
