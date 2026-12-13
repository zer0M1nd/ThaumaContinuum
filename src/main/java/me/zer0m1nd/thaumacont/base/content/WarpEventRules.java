package me.zer0m1nd.thaumacont.base.content;

import java.util.function.IntUnaryOperator;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;

/** The old event roll has intentional empty bands and uses only lasting warp for research gates. */
public  class WarpEventRules {
    public enum Event {
        NONE, INSIGHT, PARANOIA, EXHAUSTION, THAUMARHIA, HUNGER, WHISPERS,
        MIST, BLURRED, SUN, FATIGUE, INFECTIOUS, NIGHT_VISION, GAZE,
        SPIDERS, DREAD, MANY_GUARDIANS, BLINDNESS, RELIEF, LONG_HUNGER,
        GREAT_INSIGHT, REAL_SPIDERS, MOST_GUARDIANS
    }
    public record Roll(boolean triggered, int strength, int lastingWarp, String eventId) {
        public Roll(boolean triggered, int strength, int lastingWarp, Event event) {
            this(triggered, strength, lastingWarp, "thaumacontinuum:" + event.name().toLowerCase(java.util.Locale.ROOT));
        }
        /** Compatibility view for callers compiled against the original built-in event list. */
        public Event event() { return legacy(eventId); }
    }
    private WarpEventRules() {}
    public static Roll roll(PlayerKnowledge knowledge,int gearWarp,boolean guardedMask,IntUnaryOperator random) {
        int lasting=(int)Math.min(Integer.MAX_VALUE,(long)knowledge.warp(PlayerKnowledge.WarpKind.PERMANENT)+knowledge.warp(PlayerKnowledge.WarpKind.STICKY));
        int chance=random.applyAsInt(100),counter=knowledge.warpCounter();
        long total=(long)knowledge.warp(PlayerKnowledge.WarpKind.PERMANENT)+knowledge.warp(PlayerKnowledge.WarpKind.STICKY)
                +knowledge.warp(PlayerKnowledge.WarpKind.TEMPORARY)+gearWarp;
        // A stale counter or warping equipment must not reactivate a fully cleansed player.
        if (knowledge.totalWarp()<=0 || counter<=0 || total<=0 || chance>Math.sqrt(counter)) return new Roll(false,0,lasting,Event.NONE);
        int strength=(int)Math.min(100,(total*2+counter)/3);
        knowledge.setWarpCounter((int)(counter-Math.max(5,Math.sqrt(counter)*2)));
        // Invalid edited data must not call nextInt(0).
        int choice=strength>0 ? random.applyAsInt(strength) : 0;
        if (guardedMask) choice-=2+random.applyAsInt(4);
        return new Roll(true,strength,lasting,WarpEventCatalog.choose(choice));
    }
    public static Event event(int choice) { return legacy(WarpEventCatalog.choose(choice)); }
    private static Event legacy(String id) {
        if (id.startsWith("thaumacontinuum:")) {
            try { return Event.valueOf(id.substring(id.indexOf(':') + 1).toUpperCase(java.util.Locale.ROOT)); }
            catch (IllegalArgumentException ignored) { /* custom entry in the core namespace */ }
        }
        return Event.NONE;
    }
}
