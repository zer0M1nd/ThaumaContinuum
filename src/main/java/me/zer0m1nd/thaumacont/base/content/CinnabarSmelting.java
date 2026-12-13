package me.zer0m1nd.thaumacont.base.content;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraftforge.common.crafting.DifferenceIngredient;
import net.minecraftforge.registries.ForgeRegistries;

/** Keep the furnace's cached recipe from overriding GregTech's own cinnabar smelting. */
public final class CinnabarSmelting {
    private static final ResourceLocation RECIPE = ResourceLocation.parse("thaumacontinuum:cinnabar_ore_smelting");

    private CinnabarSmelting() {}

    public static List<Recipe<?>> resolve(List<Recipe<?>> recipes) {
        var fallback = recipes.stream().filter(r -> r.getId().equals(RECIPE)).findFirst().orElse(null);
        if (!(fallback instanceof SmeltingRecipe smelting) || fallback.getClass() != SmeltingRecipe.class) return recipes;
        var ore = smelting.getIngredients().get(0);
        var json = ore.toJson();
        // Respect any pack that replaces the default tag ingredient or has already narrowed it.
        if (!json.isJsonObject() || json.getAsJsonObject().size() != 1 || !json.getAsJsonObject().has("tag")
                || !"forge:ores/cinnabar".equals(json.getAsJsonObject().get("tag").getAsString())) return recipes;
        var nativeInputs = recipes.stream()
                .filter(r -> r.getType() == RecipeType.SMELTING && r.getId().getNamespace().equals("gtceu"))
                .filter(r -> r.getIngredients().size() == 1)
                .map(r -> r.getIngredients().get(0))
                .toList();
        if (nativeInputs.isEmpty()) return recipes;
        var excluded = Arrays.stream(ore.getItems())
                .filter(stack -> ForgeRegistries.ITEMS.getKey(stack.getItem()).getNamespace().equals("gtceu"))
                .filter(stack -> nativeInputs.stream().anyMatch(input -> input.test(stack)))
                .toList();
        if (excluded.isEmpty()) return recipes;
        var remaining = DifferenceIngredient.of(ore, Ingredient.of(excluded.stream()));
        var replacement = new SmeltingRecipe(RECIPE, smelting.getGroup(), smelting.category(), remaining,
                smelting.getResultItem(RegistryAccess.EMPTY).copy(), smelting.getExperience(), smelting.getCookingTime());
        var updated = new ArrayList<>(recipes);
        updated.set(updated.indexOf(fallback), replacement);
        return updated;
    }
}
