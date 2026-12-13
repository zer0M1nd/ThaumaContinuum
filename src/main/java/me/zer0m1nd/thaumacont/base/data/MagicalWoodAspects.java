package me.zer0m1nd.thaumacont.base.data;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectJson;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemAspectRule;

class MagicalWoodAspects {
    private MagicalWoodAspects() {}
    static List<ItemAspectRule> build() {
        var base = new HashMap<String, List<ItemAspectRule.Quantity>>();
        try (var reader = new InputStreamReader(Objects.requireNonNull(MagicalWoodAspects.class.getResourceAsStream(
                "/data/thaumacontinuum/item_aspects/explicit.json")), StandardCharsets.UTF_8)) {
            for (var rule : ItemAspectJson.decode(JsonParser.parseReader(reader)))
                if (rule.requiredTag() == null && rule.nbt().isEmpty()) rule.items().forEach(id -> base.put(id, rule.aspects()));
        } catch (IOException failure) { throw new java.io.UncheckedIOException(failure); }
        var output = new ArrayList<ItemAspectRule>();
        for (String wood : List.of("greatwood", "silverwood")) {
            var log = "thaumacontinuum:" + wood;
            output.add(new ItemAspectRule(List.of(log + "_wood", "thaumacontinuum:stripped_" + wood + "_log", "thaumacontinuum:stripped_" + wood + "_wood"),
                    null, Objects.requireNonNull(base.get(log + "_log"))));
        }
        // Both original plank items carry the same Arbor as oak. Use the established values for their crafted counterparts.
        for (String suffix : List.of("fence", "fence_gate", "door", "trapdoor", "button", "pressure_plate", "sign", "hanging_sign", "boat", "chest_boat"))
            output.add(new ItemAspectRule(List.of("thaumacontinuum:greatwood_" + suffix, "thaumacontinuum:silverwood_" + suffix),
                    null, Objects.requireNonNull(base.get("minecraft:oak_" + suffix))));
        return output;
    }
}
