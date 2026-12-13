package me.zer0m1nd.thaumacont.base.api.aspects;

import java.util.*;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.api.util.ExtensionRegistry;

/** Semantic primal sets. Registry membership and per-player presentation are independent. */
public class AspectSelection {
    public static final String FOCUS_COST="thaumacontinuum:focus_cost", STRUCTURE_COST="thaumacontinuum:structure_cost",
        GATEWAY_COST="thaumacontinuum:gateway_cost", WAND_ASSEMBLY_COST="thaumacontinuum:wand_assembly_cost",
        INITIAL_KNOWLEDGE="thaumacontinuum:initial_knowledge", KNOWLEDGE_GRANT="thaumacontinuum:knowledge_grant",
        NODE_MANIPULATION="thaumacontinuum:node_manipulation", LEGACY_SIX="thaumacontinuum:legacy_six";
    private static final Set<String> SIX=Set.of("aer","terra","ignis","aqua","ordo","perditio");
    private static final String OLD_PREFIX=me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces.former("thaumacontinuum")+":";
    @FunctionalInterface public interface Rule { boolean include(String use, Aspect aspect); }
    private static final ExtensionRegistry<Rule> RULES=new ExtensionRegistry<>();
    private AspectSelection() {}
    public static void register(String id, Rule rule) { RULES.register(id,0,rule); }
    public static List<Aspect> select(AspectCatalog catalog, String use) {
        Objects.requireNonNull(use);
        return catalog.primals().stream().filter(a -> includes(use,a)).toList();
    }
    public static boolean includes(String use, Aspect aspect) {
        // API constants in already published add-ons were inlined by javac.
        if(use.startsWith(OLD_PREFIX)) use="thaumacontinuum:"+use.substring(OLD_PREFIX.length());
        if (LEGACY_SIX.equals(use)) return SIX.contains(aspect.tag());
        for (var rule:RULES.entries()) if (!rule.value().include(use,aspect)) return false;
        return true;
    }
}
