package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.gametest.framework.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.api.aspects.EntityEssentia;

@GameTestHolder("thaumacontinuum") @PrefixGameTestTemplate(false)
public class AlchemySuggestionsServerTests {
    private static CrucibleRecipe recipe(GameTestHelper t,String path){return (CrucibleRecipe)t.getLevel().getRecipeManager().byKey(
            ResourceLocation.parse("thaumacontinuum:crucible/"+path)).orElseThrow();}
    @GameTest(template="wand_test_empty") public static void markedCostsAndRealPayment(GameTestHelper t) {
        var r=recipe(t,"duplicate_gunpowder");var cost=r.costs();var gunpowder=new ItemStack(Items.GUNPOWDER);
        var unit=me.zer0m1nd.thaumacont.base.aspect.item.ItemStackAspects.resolve(gunpowder).orElseThrow();
        var f=me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER;var requested=CrucibleBalance.multiplier(f.loopRecipeMultiplier.get(),net.minecraftforge.fml.ModList.get().isLoaded("thaumacont_omniverse"));
        if(System.getProperty("thaumacontinuum.test.loopCostMultiplier")!=null)
            t.assertTrue(requested==Double.parseDouble(System.getProperty("thaumacontinuum.test.loopCostMultiplier"))
                    && f.entityEssentiaMultiplier.get()==Integer.parseInt(System.getProperty("thaumacontinuum.test.entityYieldMultiplier")),
                    "World configuration resolves the expected loop and entity multipliers: "+requested+", "+f.entityEssentiaMultiplier.get());
        t.assertTrue(r.loopProduction()&&!recipe(t,"transmute_iron").loopProduction(),"Definitions distinguish copies and transmutations");
        var expected=new AspectAmounts().add(TCAspects.catalog().require("ignis"),4).add(TCAspects.catalog().require("perditio"),4);
        var actual=CrucibleBalance.costs(expected,unit,1,f.balanceLoopRecipes.get(),requested);
        t.assertTrue(cost.view().equals(actual.view()),"Cost fits the actual world aspect table");
        var input=new CrucibleRecipe.Input(gunpowder,cost,k->true);
        t.assertTrue(r.matches(input,t.getLevel())&&r.assemble(input,t.getLevel().registryAccess()).getCount()==2,"Can craft exact output with displayed costs");
        var pot=new CrucibleContents(TCAspects.catalog());pot.fill(100,true);pot.dissolve(cost);
        t.assertTrue(pot.pay(r)&&pot.aspects().total()==0&&pot.water()==50,"Physical crucible charges those exact amounts");
        if(cost.total()>0){var shortfall=cost.copy();shortfall.remove(cost.aspects().get(0),1);
            t.assertTrue(!r.matches(new CrucibleRecipe.Input(gunpowder,shortfall,k->true),t.getLevel())&&r.remainder(shortfall).isEmpty(),"A one-point shortfall cannot craft");}
        var buffer=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try{var codec=new CrucibleRecipe.Serializer();codec.toNetwork(buffer,r);var client=codec.fromNetwork(r.getId(),buffer);
            t.assertTrue(client.loopProduction()&&client.costs().view().equals(cost.view()),"Remote JEI and handbook receive the server costs");}
        finally{buffer.release();}
        pass(t,"marked-costs");
    }
    @GameTest(template="wand_test_empty") public static void optionalMetalTagsAndFurnace(GameTestHelper t) {
        var level=t.getLevel();
        for(var m:MetalAlchemy.Metal.values()){
            var trans=level.getRecipeManager().byKey(ResourceLocation.parse("thaumacontinuum:crucible/transmute_"+m.material()));
            t.assertTrue(trans.isPresent()==m.hasNugget(),"Nugget tags gate recipe "+m);
            t.assertTrue(me.zer0m1nd.thaumacont.base.api.research.ResearchCategories.enabled(m.trans())==m.hasNugget(),"Nugget tags gate research "+m);
            if(trans.isPresent()){var r=(CrucibleRecipe)trans.get();var input=MetalAlchemy.materialItem("nuggets",m.input());
                t.assertTrue(r.matches(new CrucibleRecipe.Input(input,r.costs(),k->true),level)&&!r.loopProduction(),"Right catalyst and exact costs "+m);
                t.assertTrue(r.getResultItem(level.registryAccess()).is(MetalAlchemy.materialItem("nuggets",m.material()).getItem())&&r.getResultItem(level.registryAccess()).getCount()==(m==MetalAlchemy.Metal.STEEL?1:3),"Original output "+m);}
            t.assertTrue(me.zer0m1nd.thaumacont.base.api.research.ResearchCategories.enabled(m.pure())==m.hasCluster(),"Native cluster availability "+m);
        }
        var raw=InfernalBonusRecipe.find(level,new ItemStack(Items.RAW_IRON)).orElseThrow();
        var ore=InfernalBonusRecipe.find(level,new ItemStack(Items.IRON_ORE)).orElseThrow();
        var iron=new ItemStack(Items.RAW_IRON);var ironOre=new ItemStack(Items.IRON_ORE);
        var authored=ResourceLocation.parse("thaumacont_technomancy:infernal_bonus/iron");
        if(level.getRecipeManager().byKey(authored).isEmpty())authored=ResourceLocation.parse("thaumacontinuum:infernal_bonus/ore_iron");
        t.assertTrue(raw.getId().getPath().equals("infernal_bonus/by_tag/raw_materials/iron")&&raw.getResultItem(level.registryAccess()).is(Items.IRON_NUGGET)
                        &&ore.getId().equals(authored)&&ore.getResultItem(level.registryAccess()).is(Items.IRON_NUGGET),
                "Raw iron: "+raw.getId()+" -> "+raw.getResultItem(level.registryAccess())+" from "+iron.getTags().map(k->k.location().toString()).toList()
                        +", iron ore: "+ore.getId()+" -> "+ore.getResultItem(level.registryAccess())+" from "+ironOre.getTags().map(k->k.location().toString()).toList());
        for(int n=0;n<=3;n++)for(int s=0;s<32;s++)t.assertTrue(ItemStack.matches(raw.roll(n,net.minecraft.util.RandomSource.create(s)),ore.roll(n,net.minecraft.util.RandomSource.create(s))),"Bellows odds remain identical");
        t.assertTrue(InfernalBonusRecipe.find(level,new ItemStack(Items.DIRT)).isEmpty(),"Non-ores do not gain nuggets");
        pass(t,"metals-furnace");
    }
    @GameTest(template="wand_test_empty") public static void mixedCatalystsCountOnlyIdenticalConsumedOutputs(GameTestHelper t) {
        var json=com.google.gson.JsonParser.parseString("""
                {"research":"","loop_production":true,"legacy_order":-10000,
                 "catalyst":[{"item":"minecraft:diamond"},{"item":"minecraft:milk_bucket"}],
                 "result":{"item":"minecraft:diamond","count":2},"aspects":{"aer":1}}
                """).getAsJsonObject();var id=ResourceLocation.parse("alchemy_test:mixed_catalysts");
        var codec=new CrucibleRecipe.Serializer();var r=codec.fromJson(id,json);var diamond=new ItemStack(Items.DIAMOND);
        var milk=new ItemStack(Items.MILK_BUCKET);var named=diamond.copy();named.setHoverName(net.minecraft.network.chat.Component.literal("keepsake"));
        var unit=me.zer0m1nd.thaumacont.base.aspect.item.ItemStackAspects.resolve(diamond).orElseThrow();var f=me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER;
        var multiplier=CrucibleBalance.multiplier(f.loopRecipeMultiplier.get(),net.minecraftforge.fml.ModList.get().isLoaded("thaumacont_omniverse"));
        var raw=new AspectAmounts().add(TCAspects.catalog().require("aer"),1);var buffer=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            codec.toNetwork(buffer,r);var remote=codec.fromNetwork(id,buffer);
            for(var catalyst:java.util.List.of(diamond,named,milk)){
                int net=catalyst==diamond?1:2;var expected=CrucibleBalance.costs(raw,unit,net,f.balanceLoopRecipes.get(),multiplier);
                var groups=r.costVariants().stream().filter(g->g.ingredient().test(catalyst)).toList();
                t.assertTrue(r.matches(new CrucibleRecipe.Input(catalyst,expected,k->true),t.getLevel()) && r.costs(catalyst).view().equals(expected.view())
                        && remote.costs(catalyst).view().equals(expected.view()) && groups.size()==1 && groups.get(0).costs().view().equals(expected.view()),
                        "Actual catalyst and both sides of the network agree for "+catalyst+" net "+net);
            }
        } finally {buffer.release();}
        // A milk bucket has a vanilla crafting remainder. A crucible consumes it completely.
        var level=t.getLevel();var manager=level.getRecipeManager();var original=java.util.List.copyOf(manager.getRecipes());
        t.assertTrue(milk.getCraftingRemainingItem().is(Items.BUCKET),"Ordinary crafting returns a bucket");
        try {
            var all=new java.util.ArrayList<>(original);all.add(r);manager.replaceRecipes(all);
            var pos=t.absolutePos(new net.minecraft.core.BlockPos(4,3,4));level.setBlock(pos,TCArcane.CRUCIBLE.get().defaultBlockState(),2);
            var tile=(CrucibleBlockEntity)level.getBlockEntity(pos);var state=new net.minecraft.nbt.CompoundTag();
            state.putShort("Heat",(short)200);state.putString("FluidName","water");state.putInt("Amount",100);tile.load(state);
            tile.contents().dissolve(r.costs(milk));var area=new net.minecraft.world.phys.AABB(pos).inflate(3);
            var before=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,area).stream().map(e->e.getUUID()).toList();
            var input=new net.minecraft.world.entity.item.ItemEntity(level,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,milk.copy());tile.dissolve(input);
            var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,area,e->!before.contains(e.getUUID()));
            t.assertTrue(input.isRemoved()&&drops.size()==1&&drops.get(0).getItem().is(Items.DIAMOND)&&drops.get(0).getItem().getCount()==2
                    &&tile.contents().aspects().total()==0&&tile.contents().water()==50,"The real crucible debits the full cost and returns only the two products");
            drops.forEach(net.minecraft.world.entity.Entity::discard);
        } finally {manager.replaceRecipes(original);}
        pass(t,"mixed-catalyst-net-output");
    }
    @GameTest(template="wand_test_empty") public static void yieldsRespectStackSizeAndScanning(GameTestHelper t) {
        var cow=net.minecraft.world.entity.EntityType.COW.create(t.getLevel());
        var before=me.zer0m1nd.thaumacont.base.aspect.entity.EntityAspects.resolve(cow).orElseThrow().aspects();
        var aspect=TCAspects.catalog().require("aer");var unit=TCItems.ESSENCE_CRYSTAL.get().of(aspect,1);
        var drops=new java.util.ArrayList<ItemStack>();EntityEssentia.dropStacks(unit,35,drops::add);
        t.assertTrue(drops.stream().mapToInt(ItemStack::getCount).sum()==35*me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.entityEssentiaMultiplier.get()
                &&drops.stream().allMatch(s->s.getCount()<=s.getMaxStackSize()&&ItemStack.isSameItemSameTags(s,unit)),"Actual yield is split without losing aspects");
        t.assertTrue(me.zer0m1nd.thaumacont.base.aspect.entity.EntityAspects.resolve(cow).orElseThrow().aspects().view().equals(before.view()),"Scanning returns the original quantities");
        cow.discard();pass(t,"entity-yield");
    }
    private static void pass(GameTestHelper t,String label){me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.info("ALCHEMY_CHECK_PASS {}",label);t.succeed();}
}
