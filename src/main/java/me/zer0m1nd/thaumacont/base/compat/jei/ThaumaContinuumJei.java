package me.zer0m1nd.thaumacont.base.compat.jei;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import mezz.jei.api.*;
import mezz.jei.api.ingredients.*;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.*;
import mezz.jei.api.registration.*;
import mezz.jei.api.runtime.IJeiRuntime;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.client.*;
import me.zer0m1nd.thaumacont.base.content.*;
import me.zer0m1nd.thaumacont.base.network.*;
import me.zer0m1nd.thaumacont.base.research.*;

/** JEI discovers this class only when installed; dedicated/common startup never links it. */
@JeiPlugin
public class ThaumaContinuumJei implements IModPlugin {
    public record AspectValue(String tag,int amount,boolean vis) {
        public AspectValue(String tag,int amount) { this(tag,amount,false); }
        public String displayAmount() { return vis?ArcaneRecipe.formatHundredths(amount):Integer.toString(amount); }
    }
    public static final IIngredientType<AspectValue> ASPECTS=()->AspectValue.class;
    public static final Map<String,RecipeType<BrowserRecipe>> TYPES=new LinkedHashMap<>();
    static {for(var kind:List.of("arcane","crucible","infusion","infusion_enchantment","aspect_combine","item_aspects"))TYPES.put(kind,RecipeType.create("thaumacontinuum",kind,BrowserRecipe.class));}
    private IJeiRuntime runtime;
    private IIngredientRenderer<ItemStack> itemRenderer;
    private final JeiResearch researchQueries=new JeiResearch();
    private boolean researchEnabled;
    private boolean researchBookClick;
    private int ticks,catalogRequest,dataVersion,appliedDataVersion=-1,appliedDefinitionsVersion=-1,appliedAspectVersion=-1;
    private boolean pendingCatalog;
    private int emiRefreshAt=-1;
    private boolean emiRefreshFailed;
    private BrowserRecipes.Catalog localCatalog;
    private int sentAt;
    private record QueryStack(ItemStack stack, boolean catalog) {}
    private int catalogQueriesPending;
    private final ClientQueryCache<net.minecraft.nbt.CompoundTag,QueryStack,BrowserRecipe> queries=new ClientQueryCache<>();
    private final ClientQueryCache<net.minecraft.nbt.CompoundTag,QueryStack,BrowserRecipe> dynamicQueries=new ClientQueryCache<>();
    private List<InfusionRecipe> dynamicDefinitions=List.of();
    private QueryStack dynamicStack;
    private int dynamicAt;
    private final Map<String,BrowserRecipe> registered=new LinkedHashMap<>();
    private final Set<BrowserRecipe> visible=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Deque<BrowserRecipe> incoming=new ArrayDeque<>();
    private final Deque<BrowserRecipe> catalogRows=new ArrayDeque<>();
    private final Set<String> visibleAspects=new HashSet<>();
    private String projectionRevision="";
    private List<ItemStack> projectedHiddenItems=List.of();
    private void restoreProjectedItems(){
        if(runtime!=null&&!projectedHiddenItems.isEmpty())runtime.getIngredientManager().addIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK,projectedHiddenItems);
        projectedHiddenItems=List.of();
    }
    private void refreshProjection(){
        String revision=me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.revision();
        if(revision.equals(projectionRevision))return;projectionRevision=revision;dataVersion++;
        if(!visibleAspects.isEmpty())runtime.getIngredientManager().removeIngredientsAtRuntime(ASPECTS,visibleAspects.stream().map(a->new AspectValue(a,1)).toList());visibleAspects.clear();
        restoreProjectedItems();
        projectedHiddenItems=runtime.getIngredientManager().getAllIngredients(mezz.jei.api.constants.VanillaTypes.ITEM_STACK).stream()
            .filter(stack->!me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.item(stack)).map(ItemStack::copy).toList();
        if(!projectedHiddenItems.isEmpty())runtime.getIngredientManager().removeIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK,projectedHiddenItems);
    }
    private final Map<ResourceLocation,NavigableMap<Integer,BrowserRecipe>> enchantmentLevels=new HashMap<>();
    private boolean indexEnchantment(BrowserRecipe row) {
        if(!row.kind().equals("infusion_enchantment"))return true;
        var level=EnchantmentRecipeLevel.parse(ResourceLocation.parse(row.id()));
        if(level==null)return false;
        var levels=enchantmentLevels.computeIfAbsent(level.recipe(),key->new TreeMap<>());
        if(level.before()==0)levels.put(level.after(),row);
        else levels.putIfAbsent(level.after(),row);
        return level.before()==0;
    }
    private Object connectionIdentity;
    private final QueryFailureIsolation<net.minecraft.nbt.CompoundTag> failures=new QueryFailureIsolation<>();
    public ResourceLocation getPluginUid(){return ResourceLocation.parse("thaumacontinuum:jei");}
    @Override public void registerItemSubtypes(ISubtypeRegistration r){
        // Wand parts, focus upgrades and runic/enchantment outputs carry recipe identity in NBT.
        net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries().stream()
                .filter(e->e.getKey().location().getNamespace().equals("thaumacontinuum")
                        || e.getValue() instanceof me.zer0m1nd.thaumacont.base.content.CastingWandItem)
                .forEach(e->r.registerSubtypeInterpreter(e.getValue(),(stack,context)->BrowserQueryStacks.recipeKey(stack).toString()));
    }
    @Override public void registerIngredients(IModIngredientRegistration r){
        var aspects=registrationOnly()?TCAspects.catalog().all().stream()
                .filter(a->me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.aspect(a.tag())).map(a->new AspectValue(a.tag(),1)).toList():List.<AspectValue>of();
        var research=registrationOnly() && BookRecipeViewer.enabled()?ResearchCatalogs.bundled().all().stream()
                .filter(ResearchCatalogs::enabled).filter(row->!row.mirror()).map(row->new JeiResearch.Value(row.key())).toList():List.<JeiResearch.Value>of();
        r.register(ASPECTS,aspects,new AspectHelper(),new AspectRenderer());
        r.register(JeiResearch.TYPE,research,new JeiResearch.Helper(),new JeiResearch.Renderer());
    }
    @Override public void registerAdvanced(IAdvancedRegistration r){
        r.addTypedRecipeManagerPlugin(TYPES.get("infusion_enchantment"),new EnchantmentRecipeLookup(()->List.copyOf(visible)));
        r.addRecipeCategoryDecorator(mezz.jei.api.constants.RecipeTypes.CRAFTING, new CraftingRetentionDecorator());
    }
    @Override public void registerCategories(IRecipeCategoryRegistration r){
        itemRenderer = r.getJeiHelpers().getIngredientManager().getIngredientRenderer(mezz.jei.api.constants.VanillaTypes.ITEM_STACK);
        for(var kind:TYPES.keySet())r.addRecipeCategories(new Category(kind,r.getJeiHelpers().getGuiHelper()));
        r.addRecipeCategories(new JeiResearchCategory(r.getJeiHelpers().getGuiHelper()));
        r.addRecipeCategories(new JeiBookCreation(r.getJeiHelpers().getGuiHelper()));
    }
    private static boolean registrationOnly() { return net.minecraftforge.fml.ModList.get().isLoaded("toomanyrecipeviewers"); }
    @Override public void registerRecipes(IRecipeRegistration r) {
        for (var wood : me.zer0m1nd.thaumacont.base.content.MagicalWood.ALL) {
            r.addItemStackInfo(java.util.List.of(new net.minecraft.world.item.ItemStack(wood.log.get()),
                    new net.minecraft.world.item.ItemStack(wood.wood.get()), new net.minecraft.world.item.ItemStack(wood.strippedLog.get()),
                    new net.minecraft.world.item.ItemStack(wood.strippedWood.get())), net.minecraft.network.chat.Component.translatable("thaumacontinuum.jei.magical_wood"));
        }
        r.addRecipes(JeiBookCreation.TYPE,List.of(new JeiBookCreation.Page()));
        if (!registrationOnly()) return;
        var level=Minecraft.getInstance().level;
        var calculation=ClientItemAspects.calculation();
        if (level==null || calculation==null) return;
        appliedAspectVersion=ClientItemAspects.version();
        var catalog=BrowserRecipes.catalog(level,calculation.identity());
        while (!catalog.done()) {
            var rows=catalog.drain(512,Long.MAX_VALUE).stream().map(me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection::recipe)
                    .flatMap(Optional::stream).filter(this::indexEnchantment).collect(java.util.stream.Collectors.groupingBy(BrowserRecipe::kind));
            rows.forEach((kind,recipes)->r.addRecipes(TYPES.get(kind),recipes));
        }
        var cache=new me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectCache(calculation);
        var items=new ArrayList<BrowserRecipe>();
        for(var stack:r.getIngredientManager().getAllIngredients(mezz.jei.api.constants.VanillaTypes.ITEM_STACK)) {
            if (stack.isEmpty() || !me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.item(stack)) continue;
            isolated(stack,()->{
                var entry=cache.resolve(stack);
                me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.recipe(BrowserRecipes.item(stack,entry.identity(),entry.amounts())).ifPresent(items::add);
            });
        }
        r.addRecipes(TYPES.get("item_aspects"),items);
        if (BookRecipeViewer.enabled()) {
            // TMRV can register on its indexer. The player knowledge ledger and the
            // research guidance cache belong to the client thread.
            var research=Minecraft.getInstance().submit(()->ResearchCatalogs.bundled().all().stream()
                    .filter(ResearchCatalogs::enabled).filter(row->!row.mirror()).map(JeiResearchRecipe::create).toList()).join();
            r.addRecipes(JeiResearch.RECIPES,research);
        }
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        r.addRecipeCatalyst(new ItemStack(TCItems.THAUMONOMICON.get()),JeiResearch.RECIPES);
        r.addRecipeCatalyst(new ItemStack(TCArcane.BLOCK.get()),TYPES.get("arcane"),mezz.jei.api.constants.RecipeTypes.CRAFTING);
        r.addRecipeCatalyst(new ItemStack(TCArcane.CRUCIBLE.get()),TYPES.get("crucible"));
        r.addRecipeCatalyst(new ItemStack(TCItems.THAUMOMETER.get()),TYPES.get("item_aspects"));
        r.addRecipeCatalyst(new ItemStack(TCArcane.INFUSION_MATRIX.get()),TYPES.get("infusion"),TYPES.get("infusion_enchantment"));
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration r){
        r.addRecipeTransferHandler(ArcaneWorkbenchMenu.class,TCArcane.MENU.get(),mezz.jei.api.constants.RecipeTypes.CRAFTING,2,9,11,36);
        for(String kind:List.of("infusion","infusion_enchantment"))
            r.addRecipeTransferHandler(new InfusionInventoryTransfer(kind),TYPES.get(kind));
        var info=new mezz.jei.api.recipe.transfer.IRecipeTransferInfo<ArcaneWorkbenchMenu,BrowserRecipe>(){
            public Class<ArcaneWorkbenchMenu> getContainerClass(){return ArcaneWorkbenchMenu.class;}
            public Optional<net.minecraft.world.inventory.MenuType<ArcaneWorkbenchMenu>> getMenuType(){return Optional.of(TCArcane.MENU.get());}
            public RecipeType<BrowserRecipe> getRecipeType(){return TYPES.get("arcane");}
            public boolean canHandle(ArcaneWorkbenchMenu menu,BrowserRecipe recipe){return recipe.inputs().size()==9;}
            public List<net.minecraft.world.inventory.Slot> getRecipeSlots(ArcaneWorkbenchMenu menu,BrowserRecipe recipe){return List.copyOf(menu.slots.subList(2,11));}
            public List<net.minecraft.world.inventory.Slot> getInventorySlots(ArcaneWorkbenchMenu menu,BrowserRecipe recipe){return List.copyOf(menu.slots.subList(11,47));}
        };
        var delegate=r.getTransferHelper().createUnregisteredRecipeTransferHandler(info);
        r.addRecipeTransferHandler(new mezz.jei.api.recipe.transfer.IRecipeTransferHandler<ArcaneWorkbenchMenu,BrowserRecipe>(){
            public Class<ArcaneWorkbenchMenu> getContainerClass(){return ArcaneWorkbenchMenu.class;}
            public Optional<net.minecraft.world.inventory.MenuType<ArcaneWorkbenchMenu>> getMenuType(){return Optional.of(TCArcane.MENU.get());}
            public RecipeType<BrowserRecipe> getRecipeType(){return TYPES.get("arcane");}
            public mezz.jei.api.recipe.transfer.IRecipeTransferError transferRecipe(ArcaneWorkbenchMenu menu,BrowserRecipe recipe,
                    mezz.jei.api.gui.ingredient.IRecipeSlotsView slots,net.minecraft.world.entity.player.Player player,boolean max,boolean transfer){
                var items=r.getTransferHelper().createRecipeSlotsView(ArcaneTransferSlots.items(slots,recipe.inputs()));
                return delegate.transferRecipe(menu,recipe,items,player,max,transfer);
            }
        },TYPES.get("arcane"));
    }
    @Override public void onRuntimeAvailable(IJeiRuntime r){runtime=r;
        me.zer0m1nd.thaumacont.base.client.InventoryAspectOverlay.viewerHover=screen->{
            var type=mezz.jei.api.constants.VanillaTypes.ITEM_STACK;
            var stack=r.getIngredientListOverlay().getIngredientUnderMouse(type);
            if(stack==null)stack=r.getBookmarkOverlay().getIngredientUnderMouse(type);
            if(stack==null && screen==(Object)r.getRecipesGui())stack=r.getRecipesGui().getIngredientUnderMouse(type).orElse(null);
            return stack==null?ItemStack.EMPTY:stack;
        };JeiInferenceExport.runtime(r);ClientBrowserRecipes.receiver=this::receive;MinecraftForge.EVENT_BUS.register(this);
        researchQueries.start(r);
        me.zer0m1nd.thaumacont.base.client.EditorSearch.search=query->{
            var filter=r.getIngredientFilter();String previous=filter.getFilterText();
            try{filter.setFilterText(query);var result=new java.util.HashSet<net.minecraft.world.item.Item>();filter.getFilteredIngredients(mezz.jei.api.constants.VanillaTypes.ITEM_STACK).forEach(s->result.add(s.getItem()));return result;}
            finally{filter.setFilterText(previous);}
        };
    }
    @Override public void onRuntimeUnavailable(){me.zer0m1nd.thaumacont.base.client.InventoryAspectOverlay.viewerHover=ignored->ItemStack.EMPTY;JeiAspectRefresh.clear();restoreProjectedItems();projectionRevision="";researchBookClick=false;researchQueries.stop();JeiInferenceExport.runtime(null);me.zer0m1nd.thaumacont.base.client.EditorSearch.search=null;MinecraftForge.EVENT_BUS.unregister(this);ClientBrowserRecipes.receiver=p->{};runtime=null;clearQueries();dynamicDefinitions=List.of();registered.clear();visible.clear();enchantmentLevels.clear();emiRefreshAt=-1;visibleAspects.clear();connectionIdentity=null;appliedDataVersion=-1;}
    @SubscribeEvent public void reload(net.minecraftforge.client.event.RecipesUpdatedEvent e){dataVersion++;}
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public void researchClick(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre event) {
        if(event.getButton()!=0)return;
        researchBookClick=false;
        if(net.minecraft.client.gui.screens.Screen.hasControlDown()&&JeiResearch.openHovered(event.getScreen())) {
            researchBookClick=true;event.setCanceled(true);
        }
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public void researchRelease(net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre event) {
        if(event.getButton()==0&&researchBookClick){researchBookClick=false;event.setCanceled(true);}
    }
    @SubscribeEvent public void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){
        researchBookClick=false;restoreProjectedItems();projectionRevision="";
        researchQueries.clear();
        if(runtime!=null)hideAll();
        clearQueries();connectionIdentity=null;dynamicDefinitions=List.of();
    }
    private void clearQueries(){
        queries.clear();dynamicQueries.clear();failures.clear();
        incoming.clear();catalogRows.clear();catalogQueriesPending=0;
        dynamicStack=null;localCatalog=null;pendingCatalog=false;
    }
    private void hideAll(){
        for(var type:TYPES.values())runtime.getRecipeManager().hideRecipes(type,visible.stream().filter(v->TYPES.get(v.kind())==type).toList());
        visible.clear();enchantmentLevels.clear();
        scheduleEmiRefresh();
    }
    private boolean isolated(ItemStack stack,Runnable action){
        // Do not invoke addon serialization/name/tooltip callbacks just to identify an error.
        var identity=new net.minecraft.nbt.CompoundTag();
        identity.putString("id",String.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem())));
        if(stack.hasTag())identity.put("tag",stack.getTag().copy());
        return failures.run(identity,action,(key,error)->me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.warn(
                "Skipping failed JEI item query for {} until data reload/reconnect",key.getString("id"),error));
    }
    private void offer(ItemStack stack,boolean priority){
        if(stack.isEmpty())return;
        isolated(stack,()->offerChecked(stack,priority));
    }
    private void offerChecked(ItemStack stack,boolean priority){
        var key=ClientItemAspects.key(stack);
        if(key.sizeInBytes()>262144)return;
        queries.offerLazy(presentationKey(stack,key),()->newQuery(stack,priority),priority);
        // Only equipment can have the remaining dynamic infusion upgrades.
        // Keep this independent of aspect keys: runic state affects recipes.
        if(!dynamicDefinitions.isEmpty()&&(stack.isDamageableItem()||stack.getItem() instanceof RunicGear)
                &&stack.hasTag()&&BrowserQueryStacks.eligible(stack))
            dynamicQueries.offerLazy(BrowserQueryStacks.key(stack),()->newQuery(stack,priority),priority);
    }
    private QueryStack newQuery(ItemStack stack,boolean priority){
        // Only the initial JEI ingredient enumeration uses background priority.
        // A later inventory lookup may promote that same entry in the queue.
        var query=new QueryStack(stack.copyWithCount(1),!priority);
        if(query.catalog())catalogQueriesPending++;
        return query;
    }
    private Deque<BrowserRecipe> rowsFor(QueryStack query){return query.catalog()?catalogRows:incoming;}
    private net.minecraft.nbt.CompoundTag presentationKey(ItemStack stack,net.minecraft.nbt.CompoundTag aspects){
        // JEI may distinguish variants with equal aspects (e.g. a wand's attached focus).
        // Such variants need a display row, but share the same calculation table entry.
        var key=new net.minecraft.nbt.CompoundTag();key.put("aspects",aspects);
        key.putString("subtype",runtime.getIngredientManager().getIngredientHelper(mezz.jei.api.constants.VanillaTypes.ITEM_STACK).getUniqueId(stack,UidContext.Recipe));
        return key;
    }
    private void refresh(Minecraft mc){
        researchEnabled=BookRecipeViewer.enabled();
        appliedDataVersion=dataVersion;appliedDefinitionsVersion=ClientBrowserRecipes.dataVersion;appliedAspectVersion=ClientItemAspects.version();
        connectionIdentity=mc.getConnection();catalogRequest++;sentAt=ticks;
        hideAll();clearQueries();pendingCatalog=true;
        dynamicDefinitions=BrowserRecipes.dynamicDefinitions(mc.level);
        updateAspects();
        runtime.getIngredientManager().getAllIngredients(mezz.jei.api.constants.VanillaTypes.ITEM_STACK).forEach(s->offer(s,false));
        localCatalog=BrowserRecipes.catalog(mc.level,ClientItemAspects.calculation().identity());
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END||runtime==null)return;
        JeiAspectRefresh.tick();
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null)return;ticks++;
        if(registrationOnly()){
            // TMRV locks both registries after registration. Rebuild its snapshot once
            // when synchronized aspect data arrives after the initial EMI index.
            if(ClientItemAspects.ready() && appliedAspectVersion!=ClientItemAspects.version()){
                appliedAspectVersion=ClientItemAspects.version();
                scheduleEmiRefresh();
            }
            refreshEmiWhenReady();
            return;
        }
        if(ticks%2!=0)return;
        refreshProjection();
        researchQueries.refresh(dataVersion);
        if(!ClientItemAspects.ready()){if(!visible.isEmpty())hideAll();return;}
        // Inventory changes never invalidate a catalog or the completed/queued stack cache.
        // A new connection and server data synchronization are the only full invalidations.
        if(connectionIdentity!=mc.getConnection()||appliedDataVersion!=dataVersion||appliedDefinitionsVersion!=ClientBrowserRecipes.dataVersion||appliedAspectVersion!=ClientItemAspects.version()||researchEnabled!=BookRecipeViewer.enabled())refresh(mc);
        if(ticks%10==0){
            var seen=Collections.newSetFromMap(new IdentityHashMap<ItemStack,Boolean>());
            var inventory=mc.player.getInventory();
            for(int slot=0;slot<inventory.getContainerSize();slot++){var stack=inventory.getItem(slot);if(seen.add(stack))offer(stack,true);}
            if(seen.add(mc.player.containerMenu.getCarried()))offer(mc.player.containerMenu.getCarried(),true);
            for(var slot:mc.player.containerMenu.slots)if(seen.add(slot.getItem()))offer(slot.getItem(),true);
        }
        // JEI runtime registration itself rebuilds indices: coalesce rows instead of doing it 10x/s.
        if(ticks%10==0)flushIncoming();
        refreshEmiWhenReady();
        if(pendingCatalog){
            if(catalogRows.size()<512)catalogRows.addAll(localCatalog.drain(32,2_000_000L));
            if(localCatalog.done()){pendingCatalog=false;localCatalog=null;}
            return;
        }
        long started=System.nanoTime();
        for(int i=0;i<32&&incoming.size()+catalogRows.size()<512;i++){
            var batch=queries.begin(1);if(batch.values().isEmpty())break;
            var query=batch.values().get(0);var stack=query.stack();
            var aspectKey=new net.minecraft.nbt.CompoundTag[1];
            if(!isolated(stack,()->{
                var key=ClientItemAspects.key(stack);aspectKey[0]=key;
                // Validate third-party subtype callbacks before committing an aspect result.
                var displayKey=presentationKey(stack,key);
                var value=ClientItemAspects.resolve(stack,key).orElseThrow();
                var row=BrowserRecipes.item(stack,value.identity(),value.amounts());
                queries.complete(batch.id(),List.of(row),r->displayKey);
                rowsFor(query).add(row);
            })){
                queries.discard(batch.id());
                if(aspectKey[0]!=null)ClientItemAspects.discard(aspectKey[0]);
            }
            if(query.catalog())catalogQueriesPending--;
            if(System.nanoTime()-started>=2_000_000L)break;
        }
        // Do not run the entire dynamic recipe set as one unbudgeted stack operation.
        for(int i=0;i<32&&incoming.size()+catalogRows.size()<512&&System.nanoTime()-started<2_000_000L;i++){
            if(dynamicStack==null){
                var batch=dynamicQueries.begin(1);if(batch.values().isEmpty())break;
                dynamicStack=batch.values().get(0);dynamicAt=0;
            }
            var query=dynamicStack;
            boolean success=isolated(query.stack(),()->rowsFor(query).addAll(
                    BrowserRecipes.dynamicItem(mc.level,query.stack(),dynamicDefinitions.get(dynamicAt++))));
            if(success && dynamicAt<dynamicDefinitions.size())continue;
            if(success)dynamicQueries.complete(dynamicQueries.current().id(),List.of(),r->null);
            else dynamicQueries.discard(dynamicQueries.current().id());
            if(query.catalog())catalogQueriesPending--;
            dynamicStack=null;
        }
    }
    private void updateAspects(){
        var desired=new HashSet<String>();for(var a:TCAspects.catalog().all())if(me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.aspect(a.tag()))desired.add(a.tag());
        var remove=visibleAspects.stream().filter(a->!desired.contains(a)).map(a->new AspectValue(a,1)).toList();
        var add=desired.stream().filter(a->!visibleAspects.contains(a)).map(a->new AspectValue(a,1)).toList();
        if(!remove.isEmpty())runtime.getIngredientManager().removeIngredientsAtRuntime(ASPECTS,remove);
        if(!add.isEmpty())runtime.getIngredientManager().addIngredientsAtRuntime(ASPECTS,add);
        visibleAspects.clear();visibleAspects.addAll(desired);
    }
    private static String signature(BrowserRecipe r){var s=new StringBuilder(r.kind()).append(r.id()).append(r.research()).append(r.aspectInputs()).append(r.aspectOutputs()).append(r.instability()).append('/').append(r.xp()).append(r.dynamic()).append(BookRecipeViewer.enabled());
        for(var g:r.inputs()){s.append('|');for(var i:g)s.append(i.save(new net.minecraft.nbt.CompoundTag()));}return s.append(r.output().save(new net.minecraft.nbt.CompoundTag())).toString();}
    private void receive(BrowserRecipesPacket p){
        if(runtime==null||!p.catalog()||!pendingCatalog||p.request()!=catalogRequest)return;
        catalogRows.addAll(p.recipes());sentAt=ticks;
        if(p.last())pendingCatalog=false;
    }
    private void flushIncoming(){
        var additions=new HashMap<String,List<BrowserRecipe>>();var restored=new HashMap<String,List<BrowserRecipe>>();
        for(int i=0;i<128;i++){
            var next=catalogRows.isEmpty()?incoming.pollFirst():catalogRows.removeFirst();
            if(next==null)break;
            var projected=me.zer0m1nd.thaumacont.base.api.client.RecipeViewerProjection.recipe(next);if(projected.isEmpty())continue;var row=projected.get();
            if(!indexEnchantment(row))continue;
            var key=signature(row);var old=registered.get(key);var type=TYPES.get(row.kind());
            if(old==null){registered.put(key,row);additions.computeIfAbsent(row.kind(),k->new ArrayList<>()).add(row);visible.add(row);}
            else if(!visible.contains(old)){restored.computeIfAbsent(row.kind(),k->new ArrayList<>()).add(old);visible.add(old);}
        }
        additions.forEach((kind,rows)->runtime.getRecipeManager().addRecipes(TYPES.get(kind),rows));
        restored.forEach((kind,rows)->runtime.getRecipeManager().unhideRecipes(TYPES.get(kind),rows));
    }
    private void scheduleEmiRefresh(){
        if(!emiRefreshFailed&&net.minecraftforge.fml.ModList.get().isLoaded("emi"))emiRefreshAt=ticks+20;
    }
    private void refreshEmiWhenReady(){
        if(emiRefreshAt<0||ticks<emiRefreshAt||pendingCatalog||catalogQueriesPending>0||!catalogRows.isEmpty())return;
        try{
            // EMI's JEI bridge takes a snapshot before our login-time catalog is ready.
            // Once all catalog rows reach JEI, rebuild that snapshot. Inventory-specific
            // aspect and infusion lookups continue to be registered with JEI independently.
            var manager=Class.forName("dev.emi.emi.runtime.EmiReloadManager");
            if(!Boolean.TRUE.equals(manager.getMethod("isLoaded").invoke(null)))return;
            emiRefreshAt=-1;
            manager.getMethod("reload").invoke(null);
        }catch(ReflectiveOperationException|LinkageError error){
            emiRefreshAt=-1;emiRefreshFailed=true;
            me.zer0m1nd.thaumacont.base.ThaumaContinuum.LOGGER.warn("Unable to refresh EMI after JEI recipe catalog synchronization",error);
        }
    }
    public static class AspectHelper implements IIngredientHelper<AspectValue>{
        public IIngredientType<AspectValue> getIngredientType(){return ASPECTS;}
        public String getDisplayName(AspectValue a){return Component.translatable("thaumacontinuum.jei.aspect_name",me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(TCAspects.catalog().require(a.tag())).displayName()).getString()+" "+Component.translatable(me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(TCAspects.catalog().require(a.tag())).descriptionKey()).getString();}
        public String getUniqueId(AspectValue a,UidContext context){return a.tag();}
        public ResourceLocation getResourceLocation(AspectValue a){return me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(TCAspects.catalog().require(a.tag())).identity();}
        public AspectValue copyIngredient(AspectValue a){return a;}
        public long getAmount(AspectValue a){return me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.visible(a.tag())?a.amount():0;}
        public AspectValue normalizeIngredient(AspectValue a){return new AspectValue(a.tag(),1);}
        public String getErrorInfo(AspectValue a){return String.valueOf(a);}
        public boolean isValidIngredient(AspectValue a){return a!=null&&a.amount()>0&&TCAspects.catalog().find(a.tag()).isPresent();}
        public ItemStack getCheatItemStack(AspectValue a){return ItemStack.EMPTY;}
    }
    public static class AspectRenderer implements IIngredientRenderer<AspectValue>{
        private boolean known(AspectValue a){if(!me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.visible(a.tag()))return false;var mc=Minecraft.getInstance();return ClientKnowledge.knownAspectTags().contains(a.tag())||(mc.isSameThread()&&mc.player!=null&&mc.player.isCreative());}
        public void render(GuiGraphics g,AspectValue a){
            if(!me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.visible(a.tag())){AspectTooltips.draw(g,Minecraft.getInstance().font,new AspectTooltips.Cell("",""),0,0);return;}
            boolean known=known(a);AspectTooltips.draw(g,Minecraft.getInstance().font,new AspectTooltips.Cell(known?a.tag():"",""),0,0); var font=Minecraft.getInstance().font; String count=a.displayAmount(); g.pose().pushPose(); g.pose().translate(0,0,200); g.drawString(font,count,17-font.width(count),9,0xFFFFFF,true); g.pose().popPose();}
        public List<Component> getTooltip(AspectValue a,TooltipFlag flag){if(!known(a))return List.of(Component.literal("?"));var aspect=TCAspects.catalog().require(a.tag());return List.of(Component.translatable("thaumacontinuum.jei.aspect_name",me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(aspect).displayName()),Component.translatable(me.zer0m1nd.thaumacont.base.api.client.ClientAspectViews.view(aspect).descriptionKey()),Component.translatable("thaumacontinuum.jei.amount",a.displayAmount()));}
    }
    public class Category implements mezz.jei.api.recipe.category.IRecipeCategory<BrowserRecipe>{
        private final String kind;private final mezz.jei.api.gui.drawable.IDrawable background,icon;
        public Category(String kind,mezz.jei.api.helpers.IGuiHelper gui){this.kind=kind;background=gui.createBlankDrawable(JeiRecipeLayout.width(kind),JeiRecipeLayout.height(kind));icon=gui.createDrawableItemStack(JeiResearchLink.categoryIcon(kind));}
        public RecipeType<BrowserRecipe> getRecipeType(){return TYPES.get(kind);}
        @Override public ResourceLocation getRegistryName(BrowserRecipe recipe) { return kind.equals("crucible") ? recipe.sourceRecipeId() : null; }
        public Component getTitle(){return Component.translatable("thaumacontinuum.jei."+kind);}
        public mezz.jei.api.gui.drawable.IDrawable getBackground(){return background;}
        public mezz.jei.api.gui.drawable.IDrawable getIcon(){return icon;}
        public void setRecipe(mezz.jei.api.gui.builder.IRecipeLayoutBuilder b,BrowserRecipe r,IFocusGroup focus){
            if(BookRecipeViewer.enabled()&&!r.research().isEmpty()&&ResearchCatalogs.bundled().find(r.research()).isPresent()) {
                var pos=JeiRecipeLayout.book(kind);
                b.addSlot(RecipeIngredientRole.INPUT,pos.x(),pos.y()).setSlotName("research")
                        .addIngredient(JeiResearch.TYPE,JeiResearch.value(r.research()))
                        .addRichTooltipCallback((slot,tooltip)->{
                            tooltip.addAll(JeiResearchLink.details(r));
                        });
            }
            var retained = JeiRetainedInputs.forRecipe(r);
            for(int i=0;i<r.inputs().size();i++){
                var pos=JeiRecipeLayout.item(kind,i,r.inputs().size());
                var slot = b.addSlot(RecipeIngredientRole.INPUT,pos.x(),pos.y()).setSlotName(
                    JeiRecipeLayout.infusion(kind)&&i>0?"components/"+i:"items/"+i).addItemStacks(r.inputs().get(i));
                int index = i;
                if (retained != null) JeiRetainedInputs.decorate(slot, r.inputs().get(i),
                        stack -> retained.test(index, stack), itemRenderer);
            }
            if(!r.output().isEmpty()) {
                var output=JeiRecipeLayout.output(kind);
                var slot = b.addSlot(RecipeIngredientRole.OUTPUT,output.x(),output.y()).addItemStack(r.output());
                // Several arcane and infusion previews share a data-pack recipe. Display its
                // name without registering the different previews as the same JEI bookmark.
                var source = r.sourceRecipeId();
                if (!kind.equals("crucible") && source != null) slot.addRichTooltipCallback((view, tooltip) -> {
                    if (Minecraft.getInstance().options.advancedItemTooltips || net.minecraft.client.gui.screens.Screen.hasShiftDown())
                        tooltip.add(Component.translatable("jei.tooltip.recipe.id", source.toString())
                                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                });
                var books=JeiResearchLink.enchantmentBooks(r);
                if(!books.isEmpty())b.addInvisibleIngredients(RecipeIngredientRole.OUTPUT).addItemStacks(books);
            }
            int i=0;for(var a:new TreeMap<>(r.aspectInputs()).entrySet()){
                var pos=JeiRecipeLayout.cost(kind,i++,r.aspectInputs().size());
                b.addSlot(RecipeIngredientRole.INPUT,pos.x(),pos.y()).setSlotName("cost/"+(i-1)).addIngredient(ASPECTS,new AspectValue(a.getKey(),a.getValue(),kind.equals("arcane")));
            }
            i=0;for(var a:new TreeMap<>(r.aspectOutputs()).entrySet()){
                b.addSlot(RecipeIngredientRole.OUTPUT,kind.equals("aspect_combine")?132:54,24).setSlotName("aspects/"+i++).addIngredient(ASPECTS,new AspectValue(a.getKey(),a.getValue(),kind.equals("arcane")));
            }
        }
        @Override public void createRecipeExtras(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder b,BrowserRecipe r,IFocusGroup focus){
            if(kind.equals("infusion_enchantment")){
                var current=EnchantmentRecipeLevel.parse(ResourceLocation.parse(r.id()));
                var levels=current==null?null:enchantmentLevels.get(current.recipe());
                if(levels!=null){
                    levelButton(b,140,"−",levels.get(current.after()-1));
                    levelButton(b,157,"+",levels.get(current.after()+1));
                }
            }
            if(BookRecipeViewer.enabled()&&!r.research().isEmpty()) {
                var pos=JeiRecipeLayout.book(kind);
                b.addInputHandler(new mezz.jei.api.gui.inputs.IJeiInputHandler() {
                    public net.minecraft.client.gui.navigation.ScreenRectangle getArea() {
                        return new net.minecraft.client.gui.navigation.ScreenRectangle(pos.x(),pos.y(),18,18);
                    }
                    public boolean handleInput(double x,double y,mezz.jei.api.gui.inputs.IJeiUserInput input) {
                        var key=input.getKey();
                        if(key.getType()!=com.mojang.blaze3d.platform.InputConstants.Type.MOUSE||key.getValue()!=0
                                ||((input.getModifiers()&org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL)==0
                                &&!net.minecraft.client.gui.screens.Screen.hasControlDown()))return false;
                        // Claim both halves of this click before JEI's normal ingredient lookup.
                        return input.isSimulate()||JeiResearchLink.open(r);
                    }
                });
            }
            if(JeiRecipeLayout.infusion(kind)&&JeiRecipeLayout.scrollComponents(r.inputs().size()))grid(b,"components/",6,2,8,kind.equals("infusion_enchantment")?74:66);
            if(r.aspectInputs().size()>JeiRecipeLayout.costCapacity(kind))
                grid(b,"cost/",kind.equals("crucible")?3:kind.equals("aspect_combine")?4:8,kind.equals("aspect_combine")?1:2,kind.equals("crucible")?28:8,JeiRecipeLayout.costY(kind));
            if(kind.equals("item_aspects"))grid(b,"aspects/",6,5,54,24);
            else if(r.aspectOutputs().size()>1)grid(b,"aspects/",1,2,132,24);
        }
        private void levelButton(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder extras,int x,String label,BrowserRecipe target){
            var button=net.minecraft.client.gui.components.Button.builder(Component.literal(label),ignored->{
                if(runtime!=null && target!=null)runtime.getRecipesGui().showRecipes(this,List.of(target),List.of());
            }).bounds(x,0,16,12).build();
            button.active=target!=null;
            extras.addDrawable(new mezz.jei.api.gui.drawable.IDrawable(){
                public int getWidth(){return 16;}
                public int getHeight(){return 12;}
                public void draw(GuiGraphics g,int offsetX,int offsetY){
                    g.fill(offsetX,offsetY,offsetX+16,offsetY+12,button.active?0xff666666:0xffaaaaaa);
                    g.drawCenteredString(Minecraft.getInstance().font,label,offsetX+8,offsetY+2,button.active?0xffffff:0x666666);
                }
            },x,0);
            if(target!=null)extras.addInputHandler(new mezz.jei.api.gui.inputs.IJeiInputHandler(){
                public net.minecraft.client.gui.navigation.ScreenRectangle getArea(){return new net.minecraft.client.gui.navigation.ScreenRectangle(x,0,16,12);}
                public boolean handleInput(double mx,double my,mezz.jei.api.gui.inputs.IJeiUserInput input){
                    if(input.getKey().getType()!=com.mojang.blaze3d.platform.InputConstants.Type.MOUSE || input.getKey().getValue()!=0)return false;
                    if(!input.isSimulate())button.onPress();
                    return true;
                }
            });
        }
        private static void grid(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder b,String prefix,int columns,int rows,int x,int y){
            var slots=b.getRecipeSlots().getSlots().stream().filter(s->s.getSlotName().orElse("").startsWith(prefix)).toList();
            if(!slots.isEmpty())b.addScrollGridWidget(slots,columns,rows).setPosition(x,y);
        }
        public void draw(BrowserRecipe r,mezz.jei.api.gui.ingredient.IRecipeSlotsView slots,GuiGraphics g,double mouseX,double mouseY){
            var font=Minecraft.getInstance().font;
            JeiRecipeArtwork.draw(g,kind);
            if(!BookRecipeViewer.enabled())JeiResearchLink.draw(g,r);
            if(kind.equals("infusion_enchantment")){
                var levels=r.id().substring(r.id().lastIndexOf("/levels/")+8).split("/");
                g.drawString(font,Component.translatable("thaumacontinuum.jei.enchantment_levels",levels[0],levels[1]),8,0,0x555555,false);
            }
            if(kind.equals("item_aspects")&&r.aspectOutputs().isEmpty())g.drawWordWrap(font,Component.translatable(r.dynamic()?"thaumacontinuum.jei.unknown":"thaumacontinuum.jei.empty"),52,24,115,0x555555);
        }
        @Override public List<Component> getTooltipStrings(BrowserRecipe r,mezz.jei.api.gui.ingredient.IRecipeSlotsView slots,double x,double y) {
            if(!BookRecipeViewer.enabled()&&JeiRecipeLayout.overBook(kind,x,y))return JeiResearchLink.tooltip(r);
            if(kind.equals("infusion_enchantment")&&y<12&&x<140)return JeiResearchLink.details(r);
            return List.of();
        }
        @Override public boolean handleInput(BrowserRecipe r,double x,double y,com.mojang.blaze3d.platform.InputConstants.Key key) {
            if(key.getType()!=com.mojang.blaze3d.platform.InputConstants.Type.MOUSE||key.getValue()!=0||!JeiRecipeLayout.overBook(kind,x,y))return false;
            if(BookRecipeViewer.enabled())return false;
            return JeiResearchLink.open(r);
        }
    }
}
