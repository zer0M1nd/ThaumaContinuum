package me.zer0m1nd.thaumacont.base.content;

import me.zer0m1nd.thaumacont.base.aspect.Aspect;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;

/** Legacy primal registration order, which differs from shard metadata order. */
public enum ElementalRingType {
    AIR(3, "air", "aer"), EARTH(4, "earth", "terra"), FIRE(5, "fire", "ignis"),
    WATER(6, "water", "aqua"), ORDER(7, "order", "ordo"), ENTROPY(8, "entropy", "perditio");

    private final int metadata;
    private final String path, aspectTag;
    ElementalRingType(int metadata, String element, String aspectTag) {
        this.metadata = metadata;
        this.path = element + "_ring";
        this.aspectTag = aspectTag;
    }
    public int metadata() { return metadata; }
    public String path() { return path; }
    public String aspectTag() { return aspectTag; }
    public me.zer0m1nd.thaumacont.base.aspect.LegacyAspect definition() { return me.zer0m1nd.thaumacont.base.aspect.LegacyAspect.valueOf(name()); }
    public Aspect aspect() { return TCAspects.get(definition()); }
}
