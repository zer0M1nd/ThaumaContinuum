package me.zer0m1nd.thaumacont.base.compat.kubejs;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.script.ScriptType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import me.zer0m1nd.thaumacont.base.api.data.StartupDefinitionSources;
import me.zer0m1nd.thaumacont.base.api.wands.FocusUpgradeType;
import me.zer0m1nd.thaumacont.base.api.wands.WandRod;

/** Collects startup data before Forge registry events. No game registry reads during script collection. */
public final class StartupScriptEvents {
    private StartupScriptEvents() {}

    private static ResourceLocation packId(String raw) {
        var id = ResourceLocation.parse(raw);
        if (!raw.contains(":") || id.getNamespace().equals("minecraft") || id.getNamespace().equals("thaumacontinuum")
                || ModList.get().getMods().stream().anyMatch(mod -> mod.getModId().equals(id.getNamespace())))
            throw new IllegalArgumentException("Use a new pack namespace for " + raw);
        return id;
    }

    private static String texture(String raw) {
        var id = ResourceLocation.parse(raw);
        var path = id.getPath();
        if (!path.startsWith("textures/")) path = "textures/" + path;
        if (!path.endsWith(".png")) path += ".png";
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path).toString();
    }

    private static JsonArray strings(String... values) {
        var rows = new JsonArray();
        for (var value : values) rows.add(value);
        return rows;
    }

    public abstract static class Definition {
        final String id;
        final JsonObject row = new JsonObject();
        private final String location;
        boolean rejected;

        Definition(String raw, String field, String defaultTexture) {
            var key = packId(raw);
            id = key.toString();
            var context = dev.latvian.mods.kubejs.script.ScriptManager.getCurrentContext();
            var line = new int[1];
            String source = context == null ? null : dev.latvian.mods.rhino.Context.getSourcePositionFromStack(context, line);
            location = source == null ? id : source + "#" + line[0] + " " + id;
            row.addProperty(field, id);
            row.addProperty("texture", texture(key.getNamespace() + ":" + defaultTexture + key.getPath()));
        }
        void validate() {}
        void validateReferences(JsonArray allRows) {}
        void install() {}
        final void error(RuntimeException error) {
            if (!rejected) ScriptType.STARTUP.console.warn("Skipping startup definition at " + location + ": " + error.getMessage());
            rejected = true;
        }
    }

    private static final class Definitions<T extends Definition> {
        final Map<String,T> values = new LinkedHashMap<>();
        T add(T item) {
            if (values.putIfAbsent(item.id, item) != null) throw new IllegalArgumentException("Duplicate startup definition " + item.id);
            return item;
        }
        void publish(String kind, List<Runnable> installers) {
            var rows = new JsonArray();
            for (var value : values.values()) {
                try {
                    value.validate();
                    rows.add(value.row);
                    installers.add(() -> {
                        if (!value.rejected) try { value.install(); } catch (RuntimeException ex) { value.error(ex); }
                    });
                } catch (RuntimeException ex) { value.error(ex); }
            }
            String key = kind.equals("focus_upgrades") ? "key" : "tag";
            StartupDefinitionSources.registerScriptRows(kind, rows, (row, all) -> {
                var value = values.get(row.get(key).getAsString());
                if (!value.rejected) try { value.validateReferences(all); } catch (RuntimeException ex) { value.error(ex); }
                return !value.rejected;
            });
        }
    }

    public static final class AspectTypes extends EventJS {
        private final Definitions<AspectType> entries = new Definitions<>();
        public AspectType create(String id) { return entries.add(new AspectType(id)); }
    }

    public static final class AspectType extends Definition {
        AspectType(String id) {
            super(id, "tag", "aspects/");
            if (id.length() > 64) throw new IllegalArgumentException("Aspect tag exceeds 64 characters: " + id);
            row.addProperty("color", 0xffffff);
            row.add("components", new JsonArray());
            row.addProperty("chatColor", "f");
            row.addProperty("blendFactor", 1);
        }
        public AspectType color(int rgb) {
            if (rgb < 0 || rgb > 0xffffff) throw new IllegalArgumentException("color must be 0x000000..0xffffff");
            row.addProperty("color", rgb); return this;
        }
        public AspectType components(String left, String right) {
            row.add("components", strings(left, right)); return this;
        }
        public AspectType texture(String path) { row.addProperty("texture", StartupScriptEvents.texture(path)); return this; }
        public AspectType chatColor(String color) { row.addProperty("chatColor", color); return this; }
        public AspectType blendFactor(int factor) { row.addProperty("blendFactor", factor); return this; }
        @Override void validateReferences(JsonArray all) {
            var byId = new java.util.HashMap<String,JsonObject>();
            all.forEach(element -> byId.put(element.getAsJsonObject().get("tag").getAsString(), element.getAsJsonObject()));
            checkParents(id, byId, new java.util.HashSet<>(), new java.util.HashSet<>(),
                    me.zer0m1nd.thaumacont.base.api.data.StartupDefinitions.rules().allowAspectCycles());
        }
        private static void checkParents(String tag, Map<String,JsonObject> rows, java.util.Set<String> path,
                java.util.Set<String> complete, boolean allowCycles) {
            if (complete.contains(tag)) return;
            if (!path.add(tag)) {
                if (!allowCycles) throw new IllegalArgumentException("Cyclic aspect components at " + tag);
                return;
            }
            if (path.size() > 256) throw new IllegalArgumentException("Aspect component chain exceeds the catalog depth limit");
            var definition = rows.get(tag);
            if (definition == null) throw new IllegalArgumentException("Unknown component aspect " + tag);
            for (var parent : definition.getAsJsonArray("components"))
                checkParents(parent.getAsString(), rows, path, complete, allowCycles);
            path.remove(tag); complete.add(tag);
        }
    }

    public static final class WandPartsEvent extends EventJS {
        private final Definitions<Rod> rods = new Definitions<>();
        private final Definitions<Cap> caps = new Definitions<>();
        public Rod rod(String id, int capacity) { return rods.add(new Rod(id, capacity)); }
        public Cap cap(String id, double cost) { return caps.add(new Cap(id, cost)); }
    }

    public abstract static class Part<T extends Part<T>> extends Definition {
        Part(String id, String prefix) { super(id, "tag", "models/wand_" + prefix + "_"); }
        abstract T self();
        public T texture(String path) { row.addProperty("texture", StartupScriptEvents.texture(path)); return self(); }
        public T item(String item) { row.addProperty("item", ResourceLocation.parse(item).toString()); return self(); }
        public T research(String key) { row.addProperty("research", key); return self(); }
        public T craftCost(int cost) {
            if (cost < 0 || cost > 10000) throw new IllegalArgumentException("craftCost must be 0..10000");
            row.addProperty("craftCost", cost); return self();
        }
        @Override void validate() {
            if (!row.has("item")) throw new IllegalArgumentException("Missing wand component item");
        }
    }

    public static final class Rod extends Part<Rod> {
        private BiConsumer<ItemStack, ServerPlayer> update;
        Rod(String id, int capacity) {
            super(id, "rod");
            if (capacity < 1 || capacity > me.zer0m1nd.thaumacont.base.api.wands.WandPropertyLayers.MAX_CAPACITY)
                throw new IllegalArgumentException("Invalid wand capacity: " + capacity);
            row.addProperty("capacity", capacity);
        }
        @Override Rod self() { return this; }
        public Rod staff(boolean value) { row.addProperty("staff", value); return this; }
        public Rod regenerates(String aspect) { row.addProperty("regenerates", aspect); return this; }
        public Rod onUpdate(BiConsumer<ItemStack, ServerPlayer> handler) { update = handler; return this; }
        @Override void validateReferences(JsonArray all) {
            if (row.has("regenerates")) me.zer0m1nd.thaumacont.base.aspect.AspectDefinitions.bundled().require(row.get("regenerates").getAsString());
        }
        @Override void install() {
            if (update != null) WandRod.registerUpdate(id, (stack, player) -> {
                if (player instanceof ServerPlayer server && player.tickCount % 20 == 0)
                    observe("wand onUpdate", id, () -> update.accept(stack, server));
            });
        }
    }

    public static final class Cap extends Part<Cap> {
        Cap(String id, double cost) {
            super(id, "cap"); row.addProperty("cost", cost(cost)); row.add("aspectCosts", new JsonObject());
        }
        private static double cost(double cost) {
            if (!Double.isFinite(cost) || cost < 0 || cost > Float.MAX_VALUE) throw new IllegalArgumentException("Invalid cost: " + cost);
            return cost;
        }
        @Override Cap self() { return this; }
        public Cap aspectCost(String aspect, double multiplier) {
            row.getAsJsonObject("aspectCosts").addProperty(aspect, cost(multiplier)); return this;
        }
        @Override void validateReferences(JsonArray all) {
            for (String tag : row.getAsJsonObject("aspectCosts").keySet()) me.zer0m1nd.thaumacont.base.aspect.AspectDefinitions.bundled().require(tag);
        }
    }

    public static final class FocusUpgrades extends EventJS {
        private final Definitions<Upgrade> upgrades = new Definitions<>();
        public Upgrade create(String id) { return upgrades.add(new Upgrade(id)); }
    }

    /** Named golem definitions are common to both sides. Only the server runs work goals. */
    public static final class Golems extends EventJS {
        private final Map<String, JsonObject> definitions = new java.util.TreeMap<>();
        public void material(String raw, JsonObject options) {
            var id = packId(raw);
            var base = me.zer0m1nd.thaumacont.base.api.golems.GolemApi.Material.legacy(me.zer0m1nd.thaumacont.base.content.GolemMaterial.WOOD);
            var accepted = java.util.Set.of("health","armor","speed","fireResistant","upgrades","carry","regenerationDelay","strength","sinks","texture");
            for (String field : options.keySet())
                if (!accepted.contains(field)) throw new IllegalArgumentException("Unknown golem material field " + field + " for " + id);
            var material = new me.zer0m1nd.thaumacont.base.api.golems.GolemApi.Material(integer(options,"health",base.health()),
                    integer(options,"armor",base.armor()), net.minecraft.util.GsonHelper.getAsFloat(options,"speed",base.speed()),
                    net.minecraft.util.GsonHelper.getAsBoolean(options,"fireResistant",base.fireResistant()),
                    integer(options,"upgrades",base.upgrades()),integer(options,"carry",base.carry()),
                    integer(options,"regenerationDelay",base.regenerationDelay()),integer(options,"strength",base.strength()),
                    net.minecraft.util.GsonHelper.getAsBoolean(options,"sinks",base.sinks()),
                    ResourceLocation.parse(texture(net.minecraft.util.GsonHelper.getAsString(options,"texture",base.texture().toString()))));
            me.zer0m1nd.thaumacont.base.api.golems.GolemApi.registerMaterial(id, material);
            var row = new JsonObject();
            row.addProperty("id", id.toString()); row.addProperty("kind", "material"); row.addProperty("health", material.health());
            row.addProperty("armor", material.armor()); row.addProperty("speed", material.speed()); row.addProperty("fireResistant", material.fireResistant());
            row.addProperty("upgrades", material.upgrades()); row.addProperty("carry", material.carry()); row.addProperty("regenerationDelay", material.regenerationDelay());
            row.addProperty("strength", material.strength()); row.addProperty("sinks", material.sinks()); row.addProperty("texture", material.texture().toString());
            definitions.put("material/" + id, row);
        }
        private static int integer(JsonObject fields, String name, int fallback) {
            return fields.has(name) ? fields.get(name).getAsBigDecimal().intValueExact() : fallback;
        }
        public void task(String raw, Consumer<me.zer0m1nd.thaumacont.base.content.GolemEntity> work) {
            var id = packId(raw);
            java.util.Objects.requireNonNull(work, "task needs a function");
            me.zer0m1nd.thaumacont.base.api.golems.GolemApi.registerTask(id, (golem, goals, targets) -> {
                if (golem.level().isClientSide) return;
                goals.addGoal(1, new net.minecraft.world.entity.ai.goal.Goal() {
                    @Override public boolean canUse() { return true; }
                    @Override public boolean requiresUpdateEveryTick() { return true; }
                    @Override public void tick() {
                        if (golem.tickCount % 20 == 0) observe("golem task", raw, () -> work.accept(golem));
                    }
                });
            });
            var row = new JsonObject();
            row.addProperty("id", id.toString()); row.addProperty("kind", "task"); definitions.put("task/" + id, row);
        }
        void publish() {
            if (definitions.isEmpty()) return;
            var rows = new JsonArray();
            definitions.values().forEach(rows::add);
            StartupDefinitionSources.includeInFingerprint("golems", () -> rows);
        }
    }

    public static final class InstalledFocus {
        public final ItemStack focus;
        public final ServerLevel level;
        public final BlockPos pos;
        public final ServerPlayer player;
        public final int rank;
        InstalledFocus(ItemStack focus, ServerLevel level, BlockPos pos, ServerPlayer player, int rank) {
            this.focus = focus; this.level = level; this.pos = pos; this.player = player; this.rank = rank;
        }
    }
    public static final class Upgrade extends Definition {
        private Consumer<InstalledFocus> applied;
        Upgrade(String id) { super(id, "key", "focus_upgrades/"); }
        public Upgrade aspects(String... tags) { row.add("aspects", strings(tags)); return this; }
        public Upgrade foci(String... items) {
            for (var item : items) ResourceLocation.parse(item);
            row.add("foci", strings(items)); return this;
        }
        public Upgrade ranks(int... ranks) {
            var values = new JsonArray();
            for (int rank : ranks) {
                if (rank < 1 || rank > 5) throw new IllegalArgumentException("rank must be 1..5");
                values.add(rank);
            }
            row.add("ranks", values); return this;
        }
        public Upgrade texture(String path) { row.addProperty("texture", StartupScriptEvents.texture(path)); return this; }
        public Upgrade name(String key) { row.addProperty("name", key); return this; }
        public Upgrade description(String key) { row.addProperty("description", key); return this; }
        public Upgrade onApply(Consumer<InstalledFocus> handler) { applied = handler; return this; }
        @Override void validate() {
            for (String field : List.of("aspects", "foci", "ranks"))
                if (!row.has(field) || row.getAsJsonArray(field).isEmpty()) throw new IllegalArgumentException("Missing " + field);
        }
        @Override void validateReferences(JsonArray all) {
            for (var tag : row.getAsJsonArray("aspects")) me.zer0m1nd.thaumacont.base.aspect.AspectDefinitions.bundled().require(tag.getAsString());
        }
        @Override void install() {
            if (applied == null) return;
            FocusUpgradeType.registerBehavior(id, new FocusUpgradeType.Behavior() {
                @Override public void installed(ItemStack focus, ServerLevel level, BlockPos pos, ServerPlayer player, int rank) {
                    observe("focus onApply", id, () -> applied.accept(new InstalledFocus(focus, level, pos, player, rank)));
                }
            });
        }
    }

    static List<Runnable> publish(AspectTypes aspects, WandPartsEvent parts, FocusUpgrades focus) {
        var callbacks = new ArrayList<Runnable>();
        aspects.entries.publish("aspects", callbacks);
        parts.rods.publish("wand_rods", callbacks);
        parts.caps.publish("wand_caps", callbacks);
        focus.upgrades.publish("focus_upgrades", callbacks);
        return callbacks;
    }

    private static void observe(String action, String id, Runnable callback) {
        try { callback.run(); }
        catch (RuntimeException ex) { ScriptType.STARTUP.console.error(action + " for " + id, ex); }
    }
}
