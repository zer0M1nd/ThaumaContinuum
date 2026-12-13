package me.zer0m1nd.thaumacont.base.aspect.entity;

import java.util.List;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;

public record EntityAspectRule(String entity, String legacyName, Variant variant, String qualifier, List<Quantity> aspects,String golemMaterial) {
    public EntityAspectRule(String entity,String legacyName,Variant variant,String qualifier,List<Quantity> aspects){this(entity,legacyName,variant,qualifier,aspects,null);}
    public enum Variant { ANY, POWERED, OAK_BOAT, PECH_FORAGER, PECH_MAGE, PECH_ARCHER }
    public record Quantity(String aspect, int amount) {}

    public EntityAspectRule {
        if (!entity.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid entity ID " + entity);
        if (legacyName.isEmpty()) throw new IllegalArgumentException("Empty legacy entity identity");
        aspects = List.copyOf(aspects);
        if (aspects.isEmpty()) throw new IllegalArgumentException("Empty entity aspect rule");
        for (Quantity quantity : aspects) {
            if (quantity.amount() < 0 || quantity.amount() > 10000) throw new IllegalArgumentException("Invalid entity aspect quantity");
        }
    }

    // Keep authored scan names before fallback registry IDs. A stable tie-break keeps
    // existing research hashes identical across server and client resource ordering.
    private static final java.util.Comparator<EntityAspectRule> SCAN_ID_ORDER =
            java.util.Comparator.comparing((EntityAspectRule rule) -> rule.legacyName().equals(rule.entity()))
                    .thenComparing(rule -> rule.qualifier().isEmpty())
                    .thenComparing(EntityAspectRule::legacyName)
                    .thenComparing(EntityAspectRule::qualifier);

    EntityAspectRule mergeDefinition(EntityAspectRule other) {
        var identity = SCAN_ID_ORDER.compare(this, other) <= 0 ? this : other;
        var maxima = new java.util.TreeMap<String, Integer>();
        for (var definition : List.of(this, other)) {
            for (var quantity : definition.aspects()) maxima.merge(quantity.aspect(), quantity.amount(), Math::max);
        }
        var merged = maxima.entrySet().stream().map(e -> new Quantity(e.getKey(), e.getValue())).toList();
        return new EntityAspectRule(entity, identity.legacyName(), variant, identity.qualifier(), merged, golemMaterial);
    }

    int specificity() {
        return (golemMaterial == null ? 0 : 1) + (variant == Variant.ANY ? 0 : 1);
    }

    public AspectAmounts amounts(AspectCatalog catalog) {
        var result = new AspectAmounts();
        aspects.forEach(quantity -> result.merge(catalog.require(quantity.aspect()), quantity.amount()));
        return result;
    }

    public boolean matches(EntityFacts facts) {
        return entity.equals(facts.type()) && (golemMaterial==null||golemMaterial.equals(facts.golemMaterial())) && switch (variant) {
            case ANY -> true;
            case POWERED -> facts.powered();
            case OAK_BOAT -> facts.oakBoat();
            case PECH_FORAGER -> facts.pechType()==0;
            case PECH_MAGE -> facts.pechType()==1;
            case PECH_ARCHER -> facts.pechType()==2;
        };
    }
}
