package me.zer0m1nd.thaumacont.base.data;

/** Cross-definition checks after all startup registries exist; reject broken addons before gameplay. */
public  class AddonDefinitionValidation {
    public static void setup(net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(()->{
            var aspects=me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog();
            var items=new java.util.HashSet<String>();
            for(var rod:me.zer0m1nd.thaumacont.base.content.WandParts.Rod.values())validateItem(rod.item,items);
            for(var cap:me.zer0m1nd.thaumacont.base.content.WandParts.Cap.values())validateItem(cap.item,items);
            for(var rod:me.zer0m1nd.thaumacont.base.content.WandParts.Rod.values())if(rod.regenerates!=null&&!aspects.require(rod.regenerates).isPrimal())
                throw new IllegalArgumentException("Rod regeneration requires a primal aspect: "+rod.tag);
            for(var upgrade:me.zer0m1nd.thaumacont.base.content.FocusUpgrade.values())upgrade.aspects.forEach(aspects::require);
            // Force named registry validation even in a dedicated server with no focus items touched yet.
            me.zer0m1nd.thaumacont.base.network.AddonDefinitionsPacket.fingerprintNow();
        });
    }
    private static void validateItem(String item,java.util.Set<String> used) {
        if(item==null)return;
        if(!net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(net.minecraft.resources.ResourceLocation.parse(item)) || item.equals("minecraft:air") || !used.add(item))
            throw new IllegalArgumentException("Unknown or ambiguous wand ingredient "+item);
    }
}
