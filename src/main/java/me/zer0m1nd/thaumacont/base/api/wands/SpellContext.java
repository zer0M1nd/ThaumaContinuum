package me.zer0m1nd.thaumacont.base.api.wands;

/** Effect of one dispatch. Nested casts restore the caller's context, including on exceptions. */
public record SpellContext(double effectMultiplier, double overcharge, boolean isSelfCast, boolean isPassiveProgram) {
    public static final SpellContext DEFAULT = new SpellContext(1, 1, false, false);
    private static final ThreadLocal<SpellContext> ACTIVE = new ThreadLocal<>();

    public SpellContext {
        if (!Double.isFinite(effectMultiplier) || effectMultiplier < 0 || !Double.isFinite(overcharge) || overcharge < 1)
            throw new IllegalArgumentException("Invalid spell multiplier");
    }
    /** Optional potency equivalent for foci which do not scale their own parameter or damage. */
    public int virtualPotency() { return (int)Math.min(5, Math.max(0, Math.floor((effectMultiplier - 1) / .25))); }
    public int virtualEnlarge() { return (int)Math.floor(Math.log(overcharge) / Math.log(4)); }
    public int overchargeTier() { return 0; }
    public static SpellContext current() {
        var value = ACTIVE.get();
        return value == null ? DEFAULT : value;
    }
    public static Scope open(SpellContext context) { return new Scope(java.util.Objects.requireNonNull(context)); }
    public static class Scope implements AutoCloseable {
        private final SpellContext previous = ACTIVE.get();
        private boolean closed;
        private Scope(SpellContext value) { ACTIVE.set(value); }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        }
    }
}
