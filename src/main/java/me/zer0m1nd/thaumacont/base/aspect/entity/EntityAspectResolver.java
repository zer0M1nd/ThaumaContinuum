package me.zer0m1nd.thaumacont.base.aspect.entity;

import java.util.List;
import java.util.Optional;
import java.util.Random;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;

public  class EntityAspectResolver {
    public record Result(AspectAmounts aspects, String legacyIdentity) {
        public int scanHash() { return legacyIdentity.hashCode(); }
    }
    private final List<EntityAspectRule> rules;
    private final AspectCatalog catalog;
    private final EntityAspectContributions contributions;
    private final java.util.Map<String,java.util.Map<String,Integer>> minimums;

    public EntityAspectResolver(List<EntityAspectRule> rules, AspectCatalog catalog) {
        this(rules,catalog,new EntityAspectContributions(List.of(),catalog));
    }
    public EntityAspectResolver(List<EntityAspectRule> rules, AspectCatalog catalog, EntityAspectContributions contributions) {
        this(new EntityAspectJson.Tables(rules,java.util.Map.of()),catalog,contributions);
    }
    public EntityAspectResolver(EntityAspectJson.Tables data, AspectCatalog catalog, EntityAspectContributions contributions) {
        var rules=data.rules();
        this.minimums=data.minimums();
        this.contributions=contributions;
        this.rules = List.copyOf(rules);
        this.catalog = catalog;
        for (var rule : rules) {
            rule.amounts(catalog); // reject unknown aspects before publishing a reloaded table
        }
    }

    public int ruleCount() { return rules.size(); }
    public List<EntityAspectRule> rules() { return rules; }
    public EntityAspectResolver withAdditional(List<EntityAspectRule> additional){var all=new java.util.ArrayList<>(rules);all.addAll(additional);return new EntityAspectResolver(new EntityAspectJson.Tables(all,minimums),catalog,contributions);}

    /** EntityList identity has no scan hash qualifiers; players had no EntityList name. */
    public Optional<String> legacyName(EntityFacts facts) {
        if (facts.playerName() != null) return Optional.empty();
        return Optional.ofNullable(select(facts)).map(EntityAspectRule::legacyName);
    }

    private EntityAspectRule select(EntityFacts facts) {
        EntityAspectRule selected = null;
        for (var candidate : rules) {
            if (candidate.matches(facts) && (selected == null || candidate.specificity() >= selected.specificity())) {
                selected = candidate;
            }
        }
        return selected;
    }

    public Optional<Result> resolve(EntityFacts facts) {
        if (facts.playerName() != null) {
            String identity = "player_" + facts.playerName();
            return Optional.of(contribute(facts,new Result(playerAspects(facts.playerName(), identity), identity)));
        }
        var selected = select(facts);
        if (selected == null) return Optional.empty();
        String identity = selected.legacyName() + selected.qualifier();
        if (facts.baby()) identity += "CHILD";
        if (facts.zombieVillager()) identity += "VILLAGER";
        if (facts.swellingCreeper()) identity += "FLASHING";
        if (facts.powered()) identity += "POWERED";
        identity+=facts.golemMaterial();
        return Optional.of(contribute(facts,new Result(selected.amounts(catalog), identity)));
    }

    public AspectAmounts applyMinimums(String type,AspectAmounts base) {
        var extra=minimums.get(type);
        if(extra!=null)extra.forEach((key,value)->base.merge(catalog.require(key),value));
        return base;
    }
    public Result contribute(EntityFacts facts,Result base) {
        applyMinimums(facts.type(),base.aspects());
        return contributions.apply(facts,base);
    }
    private AspectAmounts playerAspects(String name, String identity) {
        var result = new AspectAmounts().add(catalog.require("humanus"), 4);
        String special = name.equalsIgnoreCase("azanor") ? "alienis"
                : name.equalsIgnoreCase("direwolf20") ? "bestia" : name.equalsIgnoreCase("pahimar") ? "permutatio" : null;
        if (special != null) return result.add(catalog.require(special), 20);
        var random = new Random(identity.hashCode());
        var choices = catalog.all();
        for (int draw = 0; draw < 3; draw++) result.add(choices.get(random.nextInt(choices.size())), 4);
        return result;
    }
}
