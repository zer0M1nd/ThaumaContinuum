package me.zer0m1nd.thaumacont.base.aspect.entity;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public  class EntityAspectJson {
    private EntityAspectJson() {}

    public static JsonObject encode(List<EntityAspectRule> rules) {
        var root = new JsonObject();
        root.addProperty("format", 1);
        var rows = new JsonArray();
        for (var rule : rules) {
            var row = new JsonObject();
            row.addProperty("entity", rule.entity());
            row.addProperty("legacy_name", rule.legacyName());
            row.addProperty("variant", rule.variant().name().toLowerCase(Locale.ROOT));
            row.addProperty("legacy_qualifier", rule.qualifier());
            if(rule.golemMaterial()!=null)row.addProperty("golem_material",rule.golemMaterial());
            var aspects = new JsonArray();
            for (var quantity : rule.aspects()) {
                var value = new JsonObject();
                value.addProperty("aspect", quantity.aspect());
                value.addProperty("amount", quantity.amount());
                aspects.add(value);
            }
            row.add("aspects", aspects);
            rows.add(row);
        }
        root.add("entries", rows);
        return root;
    }

    /** Script base rows merge by maximum without replacing a mob's historical scan identity or variants. */
    public record Tables(List<EntityAspectRule> rules, java.util.Map<String, java.util.Map<String,Integer>> minimums) {
        public Tables {
            record Selector(String entity, EntityAspectRule.Variant variant, String material) {}
            var unique = new java.util.LinkedHashMap<Selector, EntityAspectRule>();
            for (var rule : rules) {
                var key = new Selector(rule.entity(), rule.variant(), rule.golemMaterial());
                unique.merge(key, rule, EntityAspectRule::mergeDefinition);
            }
            rules = List.copyOf(unique.values());
        }
    }
    public static List<EntityAspectRule> decodeFiles(java.util.Collection<JsonElement> files) {
        return tables(files).rules();
    }
    public static Tables tables(java.util.Collection<JsonElement> files) {
        return tables(files, null, null, me.zer0m1nd.thaumacont.base.aspect.item.AspectModConditions::loaded);
    }
    public static Tables tablesKnown(java.util.Collection<JsonElement> files, me.zer0m1nd.thaumacont.base.aspect.AspectCatalog catalog,
            java.util.function.Predicate<String> entityExists) {
        return tables(files, catalog, entityExists, me.zer0m1nd.thaumacont.base.aspect.item.AspectModConditions::loaded);
    }
    public static Tables tables(java.util.Collection<JsonElement> files, me.zer0m1nd.thaumacont.base.aspect.AspectCatalog catalog,
            java.util.function.Predicate<String> entityExists, java.util.function.Predicate<String> modLoaded) {
        var ordinary=new ArrayList<EntityAspectRule>();
        var additions=new java.util.LinkedHashMap<String,java.util.Map<String,Integer>>();
        for(var file:files){
            var root=file.getAsJsonObject();
            if(integer(root,"format")!=1)throw new IllegalArgumentException("Unsupported entity aspect format");
            if(!me.zer0m1nd.thaumacont.base.aspect.item.AspectModConditions.matches(root,modLoaded))continue;
            boolean fileOptional=root.has("optional")&&root.get("optional").getAsBoolean();
            var rows=root.getAsJsonArray("entries");
            for(int i=0;i<rows.size();i++){
                var row=rows.get(i).getAsJsonObject();
                if(!me.zer0m1nd.thaumacont.base.aspect.item.AspectModConditions.matches(row,modLoaded))continue;
                boolean rowOptional=fileOptional||(row.has("optional")&&row.get("optional").getAsBoolean());
                String entity = string(row, "entity");
                if (entityExists != null && !entityExists.test(entity)) {
                    if (rowOptional) continue;
                    throw new IllegalArgumentException("Unknown entity in aspect table: " + entity);
                }
                var rule = decodeRow(row, catalog, rowOptional);
                if (rule == null) continue; // All quantities belonged to absent optional aspects.
                if(row.has("merge_base") && row.get("merge_base").getAsBoolean()){
                    var extra=additions.computeIfAbsent(rule.entity(),k->new java.util.LinkedHashMap<>());
                    rule.aspects().forEach(q->extra.merge(q.aspect(),q.amount(),Math::max));
                }else {
                    ordinary.add(rule);
                }
            }
        }
        if(additions.isEmpty())return new Tables(List.copyOf(ordinary),java.util.Map.of());
        var result=new ArrayList<EntityAspectRule>();
        additions.forEach((id,amounts)->{
            boolean base=ordinary.stream().anyMatch(r->r.entity().equals(id)&&r.variant()==EntityAspectRule.Variant.ANY&&r.golemMaterial()==null);
            if(!base)result.add(new EntityAspectRule(id,id,EntityAspectRule.Variant.ANY,"",amounts.entrySet().stream()
                    .map(e->new EntityAspectRule.Quantity(e.getKey(),e.getValue())).toList()));
        });
        for(var rule:ordinary){
            var extra=additions.get(rule.entity());
            if(extra==null){result.add(rule);continue;}
            var amounts=new java.util.LinkedHashMap<>(extra);
            rule.aspects().forEach(q->amounts.merge(q.aspect(),q.amount(),Math::max));
            result.add(new EntityAspectRule(rule.entity(),rule.legacyName(),rule.variant(),rule.qualifier(),amounts.entrySet().stream()
                    .map(e->new EntityAspectRule.Quantity(e.getKey(),e.getValue())).toList(),rule.golemMaterial()));
        }
        additions.replaceAll((key,value)->java.util.Map.copyOf(value));
        return new Tables(List.copyOf(result),java.util.Map.copyOf(additions));
    }

    public static List<EntityAspectRule> decode(JsonElement json) {
        var root = json.getAsJsonObject();
        if (integer(root, "format") != 1) throw new IllegalArgumentException("Unsupported entity aspect format");
        var result = new ArrayList<EntityAspectRule>();
        for (JsonElement element : root.getAsJsonArray("entries")) {
            result.add(decodeRow(element.getAsJsonObject(), null, false));
        }
        return List.copyOf(result);
    }

    private static EntityAspectRule decodeRow(JsonObject row, me.zer0m1nd.thaumacont.base.aspect.AspectCatalog catalog, boolean filterUnknownAspects) {
        String entity = string(row, "entity");
        String legacyName = row.has("legacy_name") ? string(row, "legacy_name") : entity;
        var variant = row.has("variant") ? EntityAspectRule.Variant.valueOf(string(row, "variant").toUpperCase(Locale.ROOT)) : EntityAspectRule.Variant.ANY;
        String qualifier = row.has("legacy_qualifier") ? string(row, "legacy_qualifier") : "";
        var quantities = new ArrayList<EntityAspectRule.Quantity>();
        var aspectsElem = row.get("aspects");
        if (aspectsElem != null && aspectsElem.isJsonObject()) {
            for (var entry : aspectsElem.getAsJsonObject().entrySet()) {
                if (filterUnknownAspects && catalog != null && catalog.find(entry.getKey()).isEmpty()) continue;
                quantities.add(new EntityAspectRule.Quantity(entry.getKey(), integerValue(entry.getValue())));
            }
        } else {
            for (JsonElement value : row.getAsJsonArray("aspects")) {
                var quantity = value.getAsJsonObject();
                String aspect = string(quantity, "aspect");
                if (filterUnknownAspects && catalog != null && catalog.find(aspect).isEmpty()) continue;
                quantities.add(new EntityAspectRule.Quantity(aspect, integer(quantity, "amount")));
            }
        }
        if (filterUnknownAspects && catalog != null && quantities.isEmpty()
                && (aspectsElem.isJsonObject() ? aspectsElem.getAsJsonObject().size() : aspectsElem.getAsJsonArray().size()) > 0) {
            return null;
        }
        return new EntityAspectRule(entity, legacyName, variant, qualifier, quantities,
                row.has("golem_material") ? string(row, "golem_material") : null);
    }

    private static int integerValue(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected integer amount");
        }
        return value.getAsBigDecimal().intValueExact();
    }

    private static String string(JsonObject object, String key) {
        var value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected string " + key);
        }
        return value.getAsString();
    }

    private static int integer(JsonObject object, String key) {
        var value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected integer " + key);
        }
        return value.getAsBigDecimal().intValueExact();
    }
}
