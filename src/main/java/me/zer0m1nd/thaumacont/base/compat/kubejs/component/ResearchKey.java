package me.zer0m1nd.thaumacont.base.compat.kubejs.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.typings.desc.DescriptionContext;
import dev.latvian.mods.kubejs.typings.desc.TypeDescJS;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import me.zer0m1nd.thaumacont.base.api.research.ResearchCategories;

public final class ResearchKey implements RecipeComponent<String> {
    private static final Pattern FORMAT = Pattern.compile("(?:[a-z0-9_.-]+:)?[a-zA-Z0-9_./-]+");
    private final Set<String> references = ConcurrentHashMap.newKeySet();

    public Class<?> componentClass() { return String.class; }
    public String componentType() { return "thaumacontinuum:research_key"; }
    public TypeDescJS constructorDescription(DescriptionContext ctx) { return TypeDescJS.STRING; }
    public JsonElement write(RecipeJS recipe, String value) { return new JsonPrimitive(value); }
    public String read(RecipeJS recipe, Object from) {
        String key = StringComponent.ANY.read(recipe, from);
        if (!key.isEmpty() && (!FORMAT.matcher(key).matches() || key.length() > 256))
            throw new IllegalArgumentException("Invalid research key '" + key + "'");
        if (!key.isEmpty() && recipe != null && recipe.newRecipe) references.add(key);
        return key;
    }
    public void reset() { references.clear(); }
    public void validate() {
        for (String key : Set.copyOf(references)) {
            if (ResearchCategories.getResearch(key).isEmpty()) ConsoleJS.SERVER.warn("Unknown Thauma Continuum research key '" + key + "'");
            references.remove(key);
        }
    }
}
