package me.zer0m1nd.thaumacont.base.compat.kubejs.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.recipe.InputReplacement;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.typings.desc.DescriptionContext;
import dev.latvian.mods.kubejs.typings.desc.TypeDescJS;
import dev.latvian.mods.kubejs.util.MapJS;

/** An input plus TC4-specific predicates. Substituting the item keeps damage, display, exact and NBT. */
public final class PedestalIngredient implements RecipeComponent<PedestalIngredient.Value> {
    public record Value(InputItem item, JsonObject fields) {}

    public Class<?> componentClass() { return Value.class; }
    public ComponentRole role() { return ComponentRole.INPUT; }
    public String componentType() { return "thaumacontinuum:ingredient"; }
    public Value read(RecipeJS recipe, Object from) {
        var map = MapJS.of(from);
        var fields = new JsonObject();
        if (map != null && map.containsKey("ingredient")) {
            fields = MapJS.json(from).deepCopy();
            fields.remove("ingredient");
            from = map.get("ingredient");
        }
        var item = recipe.readInputItem(from);
        if (item.isEmpty()) throw new IllegalArgumentException("Empty infusion ingredient");
        return new Value(item, fields);
    }
    public JsonElement write(RecipeJS recipe, Value value) {
        var json = value.fields().deepCopy();
        json.add("ingredient", recipe.writeInputItem(value.item()));
        return json;
    }
    public boolean isInput(RecipeJS recipe, Value value, ReplacementMatch match) {
        return ItemComponents.INPUT.isInput(recipe, value.item(), match);
    }
    public Value replaceInput(RecipeJS recipe, Value original, ReplacementMatch match, InputReplacement replacement) {
        var changed = ItemComponents.INPUT.replaceInput(recipe, original.item(), match, replacement);
        return changed == original.item() ? original : new Value(changed, original.fields());
    }
    public TypeDescJS constructorDescription(DescriptionContext ctx) {
        var input = ItemComponents.INPUT.constructorDescription(ctx);
        return input.or(TypeDescJS.object().add("ingredient", input));
    }
}
