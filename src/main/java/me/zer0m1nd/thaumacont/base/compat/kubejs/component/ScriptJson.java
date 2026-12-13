package me.zer0m1nd.thaumacont.base.compat.kubejs.component;

import com.google.gson.JsonElement;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.util.JsonIO;

/** Pass-through for serializer-specific structures such as Create heat conditions. */
public final class ScriptJson implements RecipeComponent<JsonElement> {
    public Class<?> componentClass() { return JsonElement.class; }
    public JsonElement read(RecipeJS recipe, Object from) {
        var json = JsonIO.of(from);
        if (json == null || json.isJsonNull()) throw new IllegalArgumentException("Expected JSON value");
        return json.deepCopy();
    }
    public JsonElement write(RecipeJS recipe, JsonElement value) { return value.deepCopy(); }
}
