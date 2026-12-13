package me.zer0m1nd.thaumacont.base.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectEngine;
import me.zer0m1nd.thaumacont.base.aspect.recipe.RecipeAspectJson;

public  class RecipeAspectProvider implements DataProvider {
    private final PackOutput output;
    public RecipeAspectProvider(PackOutput output) { this.output = output; }
    @Override public CompletableFuture<?> run(CachedOutput cache) {
        try {
            var data = LegacyRecipeEvidence.convert(read("item-definitions.json"), read("registered-aspects.json"),
                    read("crafting-recipes.json"), read("thaumcraft-recipes.json"));
            new RecipeAspectEngine(data, TCAspects.catalog());
            return DataProvider.saveStable(cache, RecipeAspectJson.encode(data),
                    output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("thaumacontinuum/recipe_aspect_inputs/legacy.json"));
        } catch (IOException error) { return CompletableFuture.failedFuture(error); }
    }
    private JsonArray read(String file) throws IOException {
        String directory = System.getProperty("thaumacontinuum.legacyBaseline");
        if (directory == null) throw new IllegalStateException("DataGen baseline directory was not configured");
        try (var reader = Files.newBufferedReader(Path.of(directory).resolve(file), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonArray();
        }
    }
    @Override public String getName() { return "Thauma Continuum legacy recipe aspect calculation inputs"; }
}
