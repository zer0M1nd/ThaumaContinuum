package me.zer0m1nd.thaumacont.base.compat.kubejs.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import dev.latvian.mods.kubejs.typings.desc.DescriptionContext;
import dev.latvian.mods.kubejs.typings.desc.TypeDescJS;
import dev.latvian.mods.kubejs.util.JsonIO;
import java.math.BigDecimal;
import java.util.regex.Pattern;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.api.aspects.AspectList;

public enum AspectCosts implements RecipeComponent<JsonObject> {
    ASPECTS, VIS;
    private static final Pattern AMOUNT = Pattern.compile("([0-9]+(?:\\.[0-9]+)?)\\s*[xX]\\s*(\\S+)");

    public static JsonObject amounts(Object from, boolean vis) {
        JsonObject values;
        if (from instanceof AspectList list) {
            values = new JsonObject();
            for (var aspect : list.getAspects()) values.addProperty(aspect.getTag(), list.getAmount(aspect));
        } else {
            var json = JsonIO.of(from);
            if (json != null && json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                var matcher = AMOUNT.matcher(json.getAsString().trim());
                if (!matcher.matches()) throw new IllegalArgumentException("Expected an aspect cost such as '3x ignis'");
                values = new JsonObject();
                values.addProperty(matcher.group(2), new BigDecimal(matcher.group(1)));
            } else if (json != null && json.isJsonObject()) {
                values = json.getAsJsonObject();
            } else {
                throw new IllegalArgumentException("Expected an object mapping aspects to amounts");
            }
        }
        var result = new JsonObject();
        for (var entry : values.entrySet()) {
            var aspect = TCAspects.catalog().require(entry.getKey());
            if (vis && !aspect.isPrimal()) throw new IllegalArgumentException("vis requires a primal aspect: " + entry.getKey());
            var value = entry.getValue();
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
                throw new IllegalArgumentException("Expected a number for " + entry.getKey());
            var amount = value.getAsBigDecimal();
            try {
                int units = amount.movePointRight(vis ? 2 : 0).intValueExact();
                if (units < 0) throw new ArithmeticException();
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Invalid " + (vis ? "vis" : "aspect") + " cost for " + entry.getKey() + ": " + amount);
            }
            result.addProperty(aspect.tag(), amount);
        }
        return result;
    }

    public Class<?> componentClass() { return JsonObject.class; }
    public String componentType() { return this == VIS ? "thaumacontinuum:vis" : "thaumacontinuum:aspect_list"; }
    public JsonElement write(RecipeJS recipe, JsonObject value) { return value.deepCopy(); }
    public JsonObject read(RecipeJS recipe, Object from) { return amounts(from, this == VIS); }
    public TypeDescJS constructorDescription(DescriptionContext ctx) {
        return TypeDescJS.STRING.or(TypeDescJS.NUMBER.asMap());
    }
}
