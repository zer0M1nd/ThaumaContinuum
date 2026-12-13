package me.zer0m1nd.thaumacont.base.compat.kubejs.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.OutputReplacement;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.ItemComponents;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.typings.desc.DescriptionContext;
import dev.latvian.mods.kubejs.typings.desc.TypeDescJS;
import dev.latvian.mods.kubejs.util.MapJS;

public final class InfusionResult implements RecipeComponent<InfusionResult.Value> {
    public record Value(OutputItem stack, JsonObject patch) {}
    public Class<?> componentClass() { return Value.class; }
    public ComponentRole role() { return ComponentRole.OUTPUT; }
    public Value read(RecipeJS recipe, Object from) {
        var map = MapJS.of(from);
        if (map != null && map.containsKey("patch")) return new Value(null, MapJS.json(from).deepCopy());
        var item = recipe.readOutputItem(from);
        if (item.isEmpty()) throw new IllegalArgumentException("Empty infusion result");
        return new Value(item, null);
    }
    public JsonElement write(RecipeJS recipe, Value value) {
        return value.patch() == null ? recipe.writeOutputItem(value.stack()) : value.patch().deepCopy();
    }
    public boolean isOutput(RecipeJS recipe, Value value, ReplacementMatch match) {
        return value.stack() != null && ItemComponents.OUTPUT.isOutput(recipe, value.stack(), match);
    }
    public Value replaceOutput(RecipeJS recipe, Value original, ReplacementMatch match, OutputReplacement replacement) {
        if (original.stack() == null) return original;
        var changed = ItemComponents.OUTPUT.replaceOutput(recipe, original.stack(), match, replacement);
        return changed == original.stack() ? original : new Value(changed, null);
    }
    public TypeDescJS constructorDescription(DescriptionContext ctx) {
        return ItemComponents.OUTPUT.constructorDescription(ctx).or(TypeDescJS.object().add("patch", TypeDescJS.STRING));
    }
}
