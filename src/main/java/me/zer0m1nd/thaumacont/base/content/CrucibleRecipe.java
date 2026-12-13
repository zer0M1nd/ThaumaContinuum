package me.zer0m1nd.thaumacont.base.content;

import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;

/** Data-pack crucible recipes; priority depends on distinct aspects, not their total quantity. */
public  class CrucibleRecipe implements Recipe<CrucibleRecipe.Input> {
    public static  class Input extends SimpleContainer {
        private final AspectAmounts aspects;
        private final Predicate<String> research;
        public AspectAmounts aspects() { return aspects.copy(); }
        public boolean researchKnown(String key) { return research.test(key); }
        public Input(ItemStack catalyst, AspectAmounts aspects, Predicate<String> research) {
            super(catalyst); this.aspects = aspects.copy(); this.research = research;
        }
    }
    private final ResourceLocation id;
    private final Ingredient catalyst;
    private final ItemStack output;
    private final AspectAmounts costs = new AspectAmounts();
    private final String research;
    private final int legacyOrder;
    private final JsonObject definition;
    private final boolean loopProduction;
    private AspectAmounts synchronizedCopy, synchronizedOther;
    protected CrucibleRecipe(ResourceLocation id, JsonObject json) {
        this.id = id; definition = json.deepCopy(); research = GsonHelper.getAsString(json, "research");
        loopProduction = GsonHelper.getAsBoolean(json, "loop_production", false);
        legacyOrder = GsonHelper.getAsInt(json, "legacy_order", Integer.MAX_VALUE);
        catalyst = Ingredient.fromJson(json.get("catalyst"));
        output = ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result"));
        var result = GsonHelper.getAsJsonObject(json, "result");
        if (result.has("nbt")) try { output.setTag(net.minecraft.nbt.TagParser.parseTag(GsonHelper.getAsString(result, "nbt"))); }
        catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) { throw new IllegalArgumentException("Invalid crucible result NBT: " + id, error); }
        if (output.isEmpty() || output.getCount() > output.getMaxStackSize()) throw new IllegalArgumentException("Invalid crucible result: " + id);
        GsonHelper.getAsJsonObject(json, "aspects").entrySet().forEach(entry -> {
            int amount = entry.getValue().getAsInt();
            if (amount <= 0) throw new IllegalArgumentException("Nonpositive crucible aspect cost: " + id);
            costs.add(TCAspects.catalog().require(entry.getKey()), amount);
        });
        if (costs.isEmpty()) throw new IllegalArgumentException("Crucible recipes require aspects: " + id);
    }
    public boolean loopProduction() { return loopProduction; }
    public AspectAmounts costs() {
        if (!loopProduction) return costs.copy();
        return balancedCosts(catalyst.test(output.copyWithCount(1)));
    }
    /** The crucible consumes exactly one catalyst. Only an identical item and NBT reduce the net output. */
    public AspectAmounts costs(ItemStack actual) {
        if (!loopProduction || actual.isEmpty()) return costs();
        return balancedCosts(ItemStack.isSameItemSameTags(actual,output));
    }
    private AspectAmounts balancedCosts(boolean copy) {
        var synchronizedFee=copy?synchronizedCopy:synchronizedOther;
        if (synchronizedFee!=null) return synchronizedFee.copy();
        var config = me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER;
        boolean balance = config.balanceLoopRecipes.get();
        var unit = balance ? me.zer0m1nd.thaumacont.base.aspect.item.ItemStackAspects.resolve(output.copyWithCount(1)).orElseGet(AspectAmounts::new) : new AspectAmounts();
        return CrucibleBalance.costs(costs, unit, output.getCount()-(copy?1:0), balance,
                CrucibleBalance.multiplier(config.loopRecipeMultiplier.get(), net.minecraftforge.fml.ModList.get().isLoaded("thaumacont_omniverse")));
    }
    public record CostVariant(Ingredient ingredient, AspectAmounts costs) {}
    /** Separates equal and unequal catalysts when a tag accepts both. Fixed recipes keep their original ingredient. */
    public java.util.List<CostVariant> costVariants() {
        if(!loopProduction || !catalyst.test(output.copyWithCount(1)))return java.util.List.of(new CostVariant(displayCatalyst(),costs()));
        var copy=balancedCosts(true);var other=balancedCosts(false);
        if(copy.view().equals(other.view()))return java.util.List.of(new CostVariant(displayCatalyst(),copy));
        var equal=net.minecraftforge.common.crafting.StrictNBTIngredient.of(output.copyWithCount(1));
        return java.util.List.of(new CostVariant(equal,copy),new CostVariant(net.minecraftforge.common.crafting.DifferenceIngredient.of(catalyst,equal),other));
    }
    public String research() { return research; }
    public net.minecraft.world.item.crafting.Ingredient displayCatalyst() { return catalyst; }
    public int legacyOrder() { return legacyOrder; }
    public boolean catalystMatches(ItemStack stack) { return catalyst.test(stack); }
    @Override public boolean matches(Input input, Level level) {
        if(!me.zer0m1nd.thaumacont.base.api.research.ResearchCategories.enabled(research))return false;
        if (!input.research.test(research) || !catalystMatches(input.getItem(0))) return false;
        return costs(input.getItem(0)).view().entrySet().stream().allMatch(entry -> input.aspects.amount(entry.getKey()) >= entry.getValue());
    }
    public Optional<AspectAmounts> remainder(AspectAmounts contents) {
        return remainderAfter(contents,costs());
    }
    public Optional<AspectAmounts> remainder(AspectAmounts contents,ItemStack actual) {
        return loopProduction ? remainderAfter(contents,costs(actual)) : remainder(contents);
    }
    private static Optional<AspectAmounts> remainderAfter(AspectAmounts contents,AspectAmounts required) {
        if (required.view().entrySet().stream().anyMatch(entry -> contents.amount(entry.getKey()) < entry.getValue())) return Optional.empty();
        var remainder = contents.copy(); required.view().forEach(remainder::remove); return Optional.of(remainder);
    }
    public static Optional<CrucibleRecipe> find(Level level, Input input) {
        var supplied=me.zer0m1nd.thaumacont.base.api.crafting.MagicRecipeProviders.crucible(level,input);if(supplied.isPresent())return supplied;
        return level.getRecipeManager().getAllRecipesFor(TCArcane.CRUCIBLE_RECIPE_TYPE.get()).stream()
                .filter(recipe -> recipe.matches(input, level))
                .sorted(Comparator.<CrucibleRecipe>comparingInt(recipe -> recipe.costs(input.getItem(0)).size()).reversed()
                        .thenComparingInt(recipe -> recipe.legacyOrder).thenComparing(recipe -> recipe.id.toString())).findFirst();
    }
    @Override public ItemStack assemble(Input input, RegistryAccess registries) { return output.copy(); }
    @Override public ItemStack getResultItem(RegistryAccess registries) { return output.copy(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 1; }
    @Override public boolean isSpecial() { return true; }
    @Override public ResourceLocation getId() { return id; }
    @Override public RecipeSerializer<?> getSerializer() { return TCArcane.CRUCIBLE_RECIPE_SERIALIZER.get(); }
    @Override public RecipeType<?> getType() { return TCArcane.CRUCIBLE_RECIPE_TYPE.get(); }
    public static  class Serializer implements RecipeSerializer<CrucibleRecipe> {
        @Override public CrucibleRecipe fromJson(ResourceLocation id, JsonObject json) { return new CrucibleRecipe(id, json); }
        @Override public CrucibleRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf data) {
            var recipe = fromJson(id, com.google.gson.JsonParser.parseString(data.readUtf(1048576)).getAsJsonObject());
            if (recipe.loopProduction) {
                recipe.synchronizedCopy=readCosts(data);recipe.synchronizedOther=readCosts(data);
            }
            return recipe;
        }
        @Override public void toNetwork(FriendlyByteBuf data, CrucibleRecipe recipe) {
            data.writeUtf(recipe.definition.toString(), 1048576);
            if (recipe.loopProduction) {
                writeCosts(data,recipe.balancedCosts(true));writeCosts(data,recipe.balancedCosts(false));
            }
        }
        private static AspectAmounts readCosts(FriendlyByteBuf data){
            var result=new AspectAmounts();int count=data.readVarInt();
            for(int i=0;i<count;i++)result.add(TCAspects.catalog().require(data.readUtf()),data.readVarInt());return result;
        }
        private static void writeCosts(FriendlyByteBuf data,AspectAmounts fee){
            data.writeVarInt(fee.size());fee.view().forEach((a,n)->{data.writeUtf(a.tag());data.writeVarInt(n);});
        }
    }
}
