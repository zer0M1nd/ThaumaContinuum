package me.zer0m1nd.thaumacont.base.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import me.zer0m1nd.thaumacont.base.content.MagicalWood;

/** Resources for drawers that Functional Storage registers under its own namespace. */
public class MagicalDrawerData implements DataProvider {
    private final PackOutput output;
    public MagicalDrawerData(PackOutput output) { this.output = output; }
    @Override public String getName() { return "Thauma Continuum Functional Storage drawer resources"; }

    @Override public CompletableFuture<?> run(CachedOutput cache) {
        Path assets = output.getOutputFolder(PackOutput.Target.RESOURCE_PACK).resolve("functionalstorage");
        Path data = output.getOutputFolder(PackOutput.Target.DATA_PACK).resolve("functionalstorage");
        var files = new ArrayList<CompletableFuture<?>>();
        var tag = new JsonArray();
        for (var wood : MagicalWood.ALL) for (int slots : List.of(1, 2, 4)) {
            String path = wood.name + "_" + slots;
            String id = "functionalstorage:" + path, model = "functionalstorage:block/" + path;
            String texture = "thaumacontinuum:block/compat/functionalstorage/" + wood.name;
            var base = property("parent", "functionalstorage:block/base_x_" + slots);
            var faces = property("side", texture + "_side");
            faces.addProperty("front", texture + "_front_" + slots);
            faces.addProperty("particle", texture + "_front_" + slots);
            base.add("textures", faces);
            var locked = property("parent", model);
            locked.add("textures", property("lock_icon", "functionalstorage:block/lock"));
            files.add(save(cache, assets, "models/block/" + path, base));
            files.add(save(cache, assets, "models/block/" + path + "_locked", locked));
            files.add(save(cache, assets, "models/item/" + path, property("parent", "minecraft:builtin/entity")));
            var variants = new JsonObject();
            for (int turn = 0; turn < 4; turn++) for (boolean lock : List.of(false, true)) {
                var variant = property("model", model + (lock ? "_locked" : ""));
                if (turn != 0) variant.addProperty("y", turn * 90);
                variant.addProperty("uvlock", true);
                variants.add("locked=" + lock + ",subfacing=" + List.of("north", "east", "south", "west").get(turn), variant);
            }
            var state = new JsonObject();
            state.add("variants", variants);
            files.add(save(cache, assets, "blockstates/" + path, state));
            // DrawerBlock supplies its own dynamic drops with inventory and upgrades.
            var loot = property("type", "minecraft:block");
            loot.addProperty("random_sequence", "functionalstorage:blocks/" + path);
            files.add(save(cache, data, "loot_tables/blocks/" + path, loot));
            files.add(save(cache, data, "recipes/" + path, recipe(id, slots, wood.name)));
            var optional = property("id", id);
            optional.addProperty("required", false);
            tag.add(optional);
        }
        var drawers = new JsonObject();
        drawers.add("values", tag);
        files.add(save(cache, data, "tags/items/drawer", drawers));
        return CompletableFuture.allOf(files.toArray(CompletableFuture[]::new));
    }

    private static JsonObject recipe(String id, int slots, String wood) {
        var result = property("item", id);
        if (slots > 1) result.addProperty("count", slots);
        var pattern = new JsonArray();
        switch (slots) {
            case 1 -> List.of("PPP", "PCP", "PPP").forEach(pattern::add);
            case 2 -> List.of("PCP", "PPP", "PCP").forEach(pattern::add);
            case 4 -> List.of("CPC", "PPP", "CPC").forEach(pattern::add);
            default -> throw new IllegalArgumentException("Unknown drawer size " + slots);
        }
        var key = new JsonObject();
        key.add("P", property("item", "thaumacontinuum:" + wood + "_planks"));
        key.add("C", property("tag", "forge:chests/wooden"));
        var recipe = property("type", "minecraft:crafting_shaped");
        var conditions = new JsonArray();
        var condition = property("type", "forge:item_exists");
        condition.addProperty("item", id);
        conditions.add(condition);
        recipe.add("conditions", conditions);
        recipe.add("key", key);
        recipe.add("pattern", pattern);
        recipe.add("result", result);
        return recipe;
    }

    private static JsonObject property(String key, String value) {
        var obj = new JsonObject();
        obj.addProperty(key, value);
        return obj;
    }

    private static CompletableFuture<?> save(CachedOutput cache, Path root, String path, JsonObject json) {
        return DataProvider.saveStable(cache, json, root.resolve(path + ".json"));
    }
}
