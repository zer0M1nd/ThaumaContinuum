package me.zer0m1nd.thaumacont.base.content;

import me.zer0m1nd.thaumacont.base.aspect.AspectAmounts;

/** Balances an explicitly marked recipe against one item's aspects. */
public final class CrucibleBalance {
    private CrucibleBalance() {}
    public static boolean validMultiplier(Object value) {
        if ("default".equals(value)) return true;
        if (!(value instanceof String || value instanceof Number)) return false;
        try {
            double n = Double.parseDouble(value.toString());
            return Double.isFinite(n) && n >= 0;
        } catch (NumberFormatException e) { return false; }
    }
    static double multiplier(Object value, boolean omniverse) {
        if ("default".equals(value)) return omniverse ? 2 : 1;
        return Double.parseDouble(value.toString());
    }
    static AspectAmounts costs(AspectAmounts recipe, AspectAmounts unit, int netCount, boolean balance, double multiplier) {
        var adjusted = recipe.copy();
        if (balance && netCount > 0) unit.view().forEach((aspect, n) -> {
            if (n > 0) adjusted.merge(aspect, (int)Math.min(Integer.MAX_VALUE, (long)n * netCount));
        });
        if (multiplier == 1) return adjusted;
        var result = new AspectAmounts();
        adjusted.view().forEach((aspect, n) -> {
            int cost = (int)Math.ceil(n * multiplier);
            // A deliberately zero-cost recipe still has its defined aspects and consumes catalyst and water.
            result.add(aspect, cost);
        });
        return result;
    }
}
