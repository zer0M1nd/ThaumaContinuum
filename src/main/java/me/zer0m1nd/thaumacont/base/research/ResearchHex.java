package me.zer0m1nd.thaumacont.base.research;

import java.util.ArrayList;
import java.util.List;

/** Axial coordinates; direction and ring order are part of TC4's note generation. */
public record ResearchHex(int q, int r) {
    public ResearchHex neighbor(int direction) {
        return switch (direction) {
            case 0 -> new ResearchHex(q + 1, r);
            case 1 -> new ResearchHex(q + 1, r - 1);
            case 2 -> new ResearchHex(q, r - 1);
            case 3 -> new ResearchHex(q - 1, r);
            case 4 -> new ResearchHex(q - 1, r + 1);
            case 5 -> new ResearchHex(q, r + 1);
            default -> throw new IllegalArgumentException("Invalid hex direction");
        };
    }
    private static long radius(long q,long r){return Math.max(Math.abs(q),Math.max(Math.abs(r),Math.abs(q+r)));}
    public int radius() { return (int)Math.min(Integer.MAX_VALUE,radius((long)q,r)); }
    public boolean inside(int side) { return side>0 && radius((long)q,r)<side; }
    public int distance(ResearchHex other) { return (int)Math.min(Integer.MAX_VALUE,radius((long)q-other.q,(long)r-other.r)); }
    public String legacyKey() { return q + ":" + r; }
    public static List<ResearchHex> ring(int radius) {
        if (radius < 1 || radius > Integer.MAX_VALUE/6) throw new IllegalArgumentException("Ring does not fit a Java list");
        var cells = new ArrayList<ResearchHex>(radius * 6);
        var current = new ResearchHex(-radius, radius);
        for (int side = 0; side < 6; side++) {
            for (int step = 0; step < radius; step++) {
                cells.add(current);
                current = current.neighbor(side);
            }
        }
        return List.copyOf(cells);
    }
}
