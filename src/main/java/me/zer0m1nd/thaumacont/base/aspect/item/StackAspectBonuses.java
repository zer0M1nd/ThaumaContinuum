package me.zer0m1nd.thaumacont.base.aspect.item;

import java.util.List;
import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;

/** Ordered container/base/equipment/enchantment composition, without truncating distinct aspects. */
public  class StackAspectBonuses {
    public record EnchantmentContribution(String aspect, short level) {}
    /** Intrinsic (scannable) aspects separated from extra (enchantment, stored-essentia, modifier) aspects. */
    public record Split(AspectAmounts intrinsic, AspectAmounts extra) {
        public static final Split EMPTY = new Split(new AspectAmounts(), new AspectAmounts());
        public Split {
            intrinsic = intrinsic == null ? new AspectAmounts() : intrinsic.copy();
            extra = extra == null ? new AspectAmounts() : extra.copy();
        }
        @Override public AspectAmounts intrinsic() { return intrinsic.copy(); }
        @Override public AspectAmounts extra() { return extra.copy(); }
        public static Split ofIntrinsic(AspectAmounts intrinsic) { return new Split(intrinsic, new AspectAmounts()); }
        public boolean isEmpty() { return intrinsic.isEmpty() && extra.isEmpty(); }
        public AspectAmounts total() {
            var combined = intrinsic.copy();
            extra.view().forEach((aspect, amount) -> { if (amount > 0) combined.add(aspect, amount); });
            return combined;
        }
        public Split limitTypes(AspectCatalog catalog, int maximumTypes) {
            var merged = total();
            if (merged.size() <= maximumTypes) return this;
            var kept = me.zer0m1nd.thaumacont.base.aspect.recipe.GeneratedAspectLimit.limitTypes(merged, catalog, maximumTypes);
            var keptIntrinsic = new AspectAmounts();
            var keptExtra = new AspectAmounts();
            for (var aspect : kept.aspects()) {
                int i = intrinsic.amount(aspect);
                int e = extra.amount(aspect);
                if (i > 0) keptIntrinsic.add(aspect, i);
                if (e > 0) keptExtra.add(aspect, e);
            }
            return new Split(keptIntrinsic, keptExtra);
        }
    }
    private final AspectCatalog catalog;
    public StackAspectBonuses(AspectCatalog catalog) { this.catalog = catalog; }

    public AspectAmounts apply(AspectAmounts base, AspectAmounts contained, AspectAmounts equipment,
                               List<EnchantmentContribution> enchantments) {
        var result = new AspectAmounts();
        if (contained != null) contained.view().forEach((aspect, amount) -> { if (amount > 0) result.add(aspect, amount); });
        if (base != null) result.add(base);
        if (equipment != null) result.add(equipment);
        int levels = 0;
        for (var enchantment : enchantments) {
            if (enchantment.aspect() != null) result.merge(catalog.require(enchantment.aspect()), enchantment.level());
            levels += enchantment.level();
        }
        if (levels > 0) result.merge(catalog.require("praecantatio"), levels);
        return cull(result);
    }

    /** Separate intrinsic (base + equipment) from extra (stored contents + enchantments) while preserving exact total values. */
    public Split split(AspectAmounts base, AspectAmounts contained, AspectAmounts equipment,
                       List<EnchantmentContribution> enchantments) {
        var intrinsic = new AspectAmounts();
        if (base != null) intrinsic.add(base);
        if (equipment != null) intrinsic.add(equipment);
        var combined = apply(base, contained, equipment, enchantments);
        var extra = new AspectAmounts();
        combined.view().forEach((aspect, total) -> {
            int delta = total - intrinsic.amount(aspect);
            if (delta > 0) extra.add(aspect, delta);
        });
        return new Split(intrinsic, extra);
    }

    /** Merge vanilla enchantments onto an existing intrinsic/extra split as extra aspects. */
    public Split withEnchantments(Split source, List<EnchantmentContribution> enchantments) {
        if (enchantments == null || enchantments.isEmpty()) return source;
        var intrinsic = source.intrinsic();
        var combined = apply(source.total(), null, null, enchantments);
        var extra = new AspectAmounts();
        combined.view().forEach((aspect, total) -> {
            int delta = total - intrinsic.amount(aspect);
            if (delta > 0) extra.add(aspect, delta);
        });
        return new Split(intrinsic, extra);
    }

    /** Compatibility entry point: retain every aspect, with no six-type truncation. */
    public AspectAmounts cull(AspectAmounts source) { return source.copy(); }
}
