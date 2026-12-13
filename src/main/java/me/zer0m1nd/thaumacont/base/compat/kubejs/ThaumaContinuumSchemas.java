package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.*;
import dev.latvian.mods.kubejs.recipe.schema.*;
import java.util.Arrays;
import java.util.stream.Stream;
import me.zer0m1nd.thaumacont.base.compat.kubejs.component.*;

/** Reusable keys for addon serializers that delegate to TC4's recipe implementations. */
public final class ThaumaContinuumSchemas {
    private ThaumaContinuumSchemas() {}
    public static final ResearchKey RESEARCH = new ResearchKey();
    public static final RecipeComponent<String> ASPECT = new StringComponent("unknown Thauma Continuum aspect",
            tag -> me.zer0m1nd.thaumacont.base.aspect.TCAspects.catalog().find(tag).isPresent());
    public static final ScriptJson JSON = new ScriptJson();
    public static final PedestalIngredient PEDESTAL = new PedestalIngredient();
    private static final InfusionResult INFUSION_RESULT = new InfusionResult();

    public static RecipeKey<?> input(String name) { return ItemComponents.INPUT.key(name); }
    public static RecipeKey<?> inputs(String name) { return ItemComponents.INPUT_ARRAY.key(name); }
    public static RecipeKey<?> output(String name) { return ItemComponents.OUTPUT.key(name); }
    public static RecipeKey<?> outputs(String name) { return ItemComponents.OUTPUT_ARRAY.key(name); }
    public static RecipeKey<?> text(String name) { return StringComponent.NON_EMPTY.key(name); }
    public static RecipeKey<?> strings(String name) { return StringComponent.NON_EMPTY.asArray().key(name); }
    public static RecipeKey<?> integer(String name) { return NumberComponent.ANY_INT.key(name); }
    public static RecipeKey<?> decimal(String name) { return NumberComponent.ANY_DOUBLE.key(name); }
    public static RecipeKey<?> bool(String name) { return BooleanComponent.BOOLEAN.key(name); }
    public static RecipeKey<?> json(String name) { return JSON.key(name); }
    public static RecipeKey<?> aspects(String name) { return AspectCosts.ASPECTS.key(name); }
    public static RecipeKey<?> aspect(String name) { return ASPECT.key(name); }
    public static RecipeKey<?> pattern() { return StringComponent.NON_EMPTY.asArray().key("pattern"); }
    public static RecipeKey<?> key() { return MapRecipeComponent.ITEM_PATTERN_KEY.key("key"); }
    public static RecipeKey<?> research() { return RESEARCH.key("research"); }

    private static RecipeKey<?>[] join(RecipeKey<?>[]... sets) {
        return Stream.of(sets).flatMap(Arrays::stream).toArray(RecipeKey<?>[]::new);
    }
    private static RecipeKey<?>[] optional(RecipeKey<?>[] keys) {
        for (var key : keys) key.defaultOptional();
        return keys;
    }
    /** Required arguments appear first. Optional fields can also be supplied in the JSON form. */
    public static RecipeSchema simple(RecipeKey<?>[] arguments, RecipeKey<?>... options) {
        return new RecipeSchema(join(arguments, optional(options))).constructor(arguments);
    }
    public static RecipeSchema arcane(RecipeKey<?>... fields) {
        var result = output("result");
        var pattern = pattern();
        var key = key();
        var vis = AspectCosts.VIS.key("vis");
        var ingredients = inputs("ingredients");
        var mode = StringComponent.NON_EMPTY.key("mode");
        var args = new RecipeKey<?>[]{result, pattern, key, vis};
        var advanced = new RecipeKey<?>[]{research(), mode, ingredients, bool("requires_warded_stone"),
                json("result_transform"), strings("undamaged")};
        var schema = new RecipeSchema(optional(join(args, advanced, fields))).constructor(args).constructor();
        schema.constructor((recipe, type, keys, from) -> {
            RecipeConstructor.Factory.DEFAULT.setValues(recipe, type, keys, from);
            recipe.setValue(mode, "shapeless");
        }, result, ingredients, vis);
        if (fields.length != 0) schema.constructor(join(args, fields));
        return schema;
    }
    public static RecipeSchema crucible(RecipeKey<?>... fields) {
        var args = new RecipeKey<?>[]{output("result"), input("catalyst"), aspects("aspects")};
        var options = optional(join(new RecipeKey<?>[]{integer("legacy_order"), bool("nugget_transmutation")}, fields));
        var gate = RESEARCH.key("research").optional("").alwaysWrite().allowEmpty();
        var schema = new RecipeSchema(join(args, new RecipeKey<?>[]{gate}, options)).constructor(args);
        if (fields.length != 0) schema.constructor(join(args, fields));
        return schema;
    }
    public static RecipeSchema infusion(RecipeKey<?>... fields) {
        var result = INFUSION_RESULT.key("result");
        var center = PEDESTAL.key("center");
        var components = PEDESTAL.asArray().key("components");
        var cost = aspects("aspects");
        var instability = integer("instability");
        var enchantment = StringComponent.ID.key("enchantment");
        var args = new RecipeKey<?>[]{result, center, components, cost, instability};
        var advanced = new RecipeKey<?>[]{research(), integer("legacy_order"), text("mode"), enchantment, integer("base_xp")};
        var schema = new RecipeSchema(optional(join(args, advanced, fields))).constructor(args).constructor()
                .constructor(enchantment, components, cost, instability);
        if (fields.length != 0) schema.constructor(join(args, fields));
        return schema;
    }
    public static void register(RegisterRecipeSchemasEvent event) {
        var tc = event.namespace("thaumacontinuum");
        tc.register("arcane", arcane());
        tc.register("crucible", crucible());
        tc.register("infusion", infusion());
        tc.register("infernal_bonus", simple(new RecipeKey<?>[]{input("ingredient"), output("result"), integer("base_count")}, integer("legacy_order")));
        tc.register("jar_label", simple(new RecipeKey<?>[]{input("label"), input("source"), output("result"), integer("source_amount")}));
    }
    public static void registerComponents(RecipeComponentFactoryRegistryEvent event) {
        event.register("thaumacontinuum:aspect_list", AspectCosts.ASPECTS);
        event.register("thaumacontinuum:vis", AspectCosts.VIS);
        event.register("thaumacontinuum:aspect", ASPECT);
        event.register("thaumacontinuum:research_key", RESEARCH);
        event.register("thaumacontinuum:ingredient", PEDESTAL);
        event.register("thaumacontinuum:ingredient_list", PEDESTAL.asArray());
    }
}
