package me.zer0m1nd.thaumacont.base.aspect.editor;

import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.nbt.CompoundTag;
import me.zer0m1nd.thaumacont.base.aspect.*;
import me.zer0m1nd.thaumacont.base.aspect.item.ItemNbtPredicate;

/** Final aspect assignments. An explicit empty set is distinct from a missing set. */
public final class AspectOverrides {
    public record Rule(String target, ItemNbtPredicate nbt, Map<String,Integer> set, Map<String,Integer> add,
                       List<String> remove, int priority, int packOrder, String pack, String file, int index) {
        int specificity() { return !nbt.isEmpty() ? 2 : target.startsWith("item_tag:") || target.startsWith("block_tag:")
                || target.startsWith("entity_tag:") ? 0 : 1; }
        public String origin() { return pack + " / " + file + " [" + index + "]"; }
    }

    private static final Comparator<Rule> ORDER = Comparator.comparingInt(Rule::priority)
            .thenComparingInt(Rule::packOrder).thenComparing(Rule::file).thenComparingInt(Rule::index);
    private static final Comparator<Rule> SET_ORDER = Comparator.comparingInt(Rule::specificity).thenComparing(ORDER);
    public static final AspectOverrides EMPTY = new AspectOverrides(List.of());
    private final Map<String,List<Rule>> exact = new HashMap<>(), tags = new HashMap<>();

    public AspectOverrides(List<Rule> rules) {
        for (var rule : rules) {
            int colon = rule.target.indexOf(':');
            String kind = rule.target.substring(0, colon);
            if (kind.endsWith("_tag")) tags.computeIfAbsent(kind.substring(0,kind.length()-4), k -> new ArrayList<>()).add(rule);
            else exact.computeIfAbsent(rule.target,k -> new ArrayList<>()).add(rule);
        }
    }

    public List<Rule> match(String kind, String id, Predicate<String> member, CompoundTag nbt) {
        var byId = exact.get(kind + ":" + id);
        var byTag = tags.get(kind);
        if (byId == null && byTag == null) return List.of();
        var result = new ArrayList<Rule>();
        if (byId != null) for (var rule : byId) if (rule.nbt.matches(nbt)) result.add(rule);
        if (byTag != null) for (var rule : byTag)
            if (member.test(rule.target.substring(rule.target.indexOf(':')+1))) result.add(rule);
        result.sort(ORDER);
        return result;
    }

    public CompoundTag projectedNbt(String id, CompoundTag nbt) {
        var result = new CompoundTag();
        for (var rule : exact.getOrDefault("item:"+id,List.of())) rule.nbt.project(nbt,result);
        return result;
    }

    public static Optional<AspectAmounts> apply(List<Rule> matched, Supplier<Optional<AspectAmounts>> base, AspectCatalog catalog) {
        if (matched.isEmpty()) return base.get();
        var winner = selection(matched);
        Map<String,Integer> initial = winner.map(Rule::set)
                .orElseGet(() -> base.get().map(EditorDefinitions::values).orElseGet(Map::of));
        var totals = new LinkedHashMap<String,Long>();
        initial.forEach((tag, amount) -> totals.put(tag, amount.longValue()));
        for (var rule : matched) {
            rule.add.forEach((tag, amount) -> totals.merge(tag, amount.longValue(), Long::sum));
            rule.remove.forEach(totals::remove);
        }
        var finalValues = new LinkedHashMap<String,Integer>();
        totals.forEach((tag, amount) -> {
            if (amount > 0) finalValues.put(tag, (int) Math.min(EditorDefinitions.MAX_AMOUNT, amount));
        });
        return Optional.of(EditorDefinitions.amounts(finalValues,catalog));
    }

    public static Optional<Rule> selection(List<Rule> rules) {
        return rules.stream().filter(rule -> rule.set != null).max(SET_ORDER);
    }

    public static Rule parse(JsonObject row, int priority, int rank, String pack, String file, int index,
                             AspectCatalog catalog, BiPredicate<String,String> exists) {
        String target = row.get("target").getAsString();
        EditorDefinitions.validateKey(target);
        int colon = target.indexOf(':');
        String kind = target.substring(0,colon), id = target.substring(colon+1);
        if (!exists.test(kind,id)) throw new IllegalArgumentException("unknown target " + target);
        if (row.has("nbt") && !kind.equals("item")) throw new IllegalArgumentException("nbt requires an item ID");
        var nbt = row.has("nbt") ? new ItemNbtPredicate(row.getAsJsonObject("nbt")) : ItemNbtPredicate.EMPTY;
        if (!row.has("set") && !row.has("add") && !row.has("remove")) throw new IllegalArgumentException("missing set, add or remove");
        var set = row.has("set") ? quantities(row.getAsJsonObject("set"),catalog,false) : null;
        var add = row.has("add") ? quantities(row.getAsJsonObject("add"),catalog,true) : Map.<String,Integer>of();
        var remove = new ArrayList<String>();
        if (row.has("remove")) for (var value : row.getAsJsonArray("remove")) remove.add(catalog.require(value.getAsString()).tag());
        return new Rule(target,nbt,set,add,List.copyOf(remove),priority,rank,pack,file,index);
    }

    public static Map<String,Integer> quantities(JsonObject object, AspectCatalog catalog, boolean signed) {
        var result = new LinkedHashMap<String,Integer>();
        for (var entry : object.entrySet()) {
            String tag = catalog.require(entry.getKey()).tag();
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isNumber())
                throw new IllegalArgumentException(tag+" must have an integer quantity");
            int n = entry.getValue().getAsBigDecimal().intValueExact();
            if (n < (signed ? -EditorDefinitions.MAX_AMOUNT : 0) || n > EditorDefinitions.MAX_AMOUNT)
                throw new IllegalArgumentException("invalid quantity for "+tag);
            result.merge(tag, n, Math::max);
        }
        return Collections.unmodifiableMap(result);
    }

    /** The server stamps every effective file with its actual pack position before synchronization. */
    public static AspectOverrides read(Map<String,JsonElement> files, AspectCatalog catalog, BiPredicate<String,String> exists,
                                       Consumer<String> errors) {
        var result = new ArrayList<Rule>();
        var identified = new LinkedHashMap<String,JsonObject>();
        var byId = new LinkedHashMap<String,Rule>();
        var sorted = new ArrayList<>(files.entrySet());
        sorted.sort(Comparator.<Map.Entry<String,JsonElement>>comparingInt(e -> packOrder(e.getValue())).thenComparing(Map.Entry::getKey));
        for (var file : sorted) {
            String pack = file.getKey();
            try {
                var root = file.getValue().getAsJsonObject();
                if (root.has("_tc4_pack")) pack = root.get("_tc4_pack").getAsString();
                if (root.get("format").getAsBigDecimal().intValueExact() != 1) throw new IllegalArgumentException("invalid format");
                int priority = root.has("priority") ? root.get("priority").getAsBigDecimal().intValueExact() : 0;
                int index = 0;
                for (var entry : root.getAsJsonArray("entries")) {
                    int rowIndex = index++;
                    String key = "["+rowIndex+"]";
                    try {
                        var row = entry.getAsJsonObject();
                        // Migrated legacy rules retain their old tag-vs-base behavior through EditorDefinitions.
                        if (row.has("legacy_order")) continue;
                        String id = row.has("id") ? row.get("id").getAsString() : null;
                        if (id != null) {
                            key = id;
                            if (id.isBlank() || id.length()>512) throw new IllegalArgumentException("invalid id");
                            if (row.has("remove") && row.get("remove").isJsonPrimitive() && row.get("remove").getAsBoolean()) {
                                identified.remove(id); byId.remove(id); continue;
                            }
                            if (row.has("patch") && row.get("patch").getAsBoolean()) {
                                var previous = identified.get(id);
                                if (previous == null) throw new IllegalArgumentException("patch references unknown id");
                                var patched = previous.deepCopy(); row.entrySet().forEach(e -> patched.add(e.getKey(),e.getValue())); row = patched;
                            }
                        }
                        if (byId.size()+result.size()>=EditorDefinitions.MAX_ENTRIES && (id==null || !byId.containsKey(id)))
                            throw new IllegalArgumentException("too many overrides");
                        var rule = parse(row,priority,packOrder(root),pack,file.getKey(),rowIndex,catalog,exists);
                        if (id == null) result.add(rule);
                        else { identified.put(id,row); byId.put(id,rule); }
                    } catch (RuntimeException error) { errors.accept(pack+" / "+file.getKey()+" "+key+": "+error.getMessage()); }
                }
            } catch (RuntimeException error) { errors.accept(pack+" / "+file.getKey()+": "+error.getMessage()); }
        }
        result.addAll(byId.values());
        return result.isEmpty() ? EMPTY : new AspectOverrides(result);
    }

    private static int packOrder(JsonElement value) {
        return value.isJsonObject() && value.getAsJsonObject().has("_tc4_rank") ? value.getAsJsonObject().get("_tc4_rank").getAsInt() : 0;
    }
}
