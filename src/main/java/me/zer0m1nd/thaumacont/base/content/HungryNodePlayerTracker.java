package me.zer0m1nd.thaumacont.base.content;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Tracks continuous hungry-node damage per player. After 10 seconds (200 ticks) of
 * continuous damage, the hungry node ignores that player for 5 seconds (100 ticks).
 */
public final class HungryNodePlayerTracker {
    public static final int CONTINUOUS_DAMAGE_TICKS = 200;
    public static final int IMMUNITY_TICKS = 100;
    public static final int MAX_HIT_GAP_TICKS = 15;
    static final String IMMUNITY_TAG = "HungryImmune";

    private static final class Streak {
        int damageTicks;
        long lastHitTick;
    }

    private final Map<UUID, Streak> streaks = new HashMap<>();
    private final Map<UUID, Long> immuneUntil = new HashMap<>();
    private long currentTick;

    /** Advances the server tick clock, expiring stale streaks and elapsed immunities. */
    public boolean tickServer() {
        currentTick++;
        streaks.values().removeIf(streak -> currentTick - streak.lastHitTick > MAX_HIT_GAP_TICKS);
        return immuneUntil.values().removeIf(until -> currentTick > until);
    }

    /** Advances the client tick clock, expiring elapsed immunities locally. */
    public void tickClient() {
        currentTick++;
        immuneUntil.values().removeIf(until -> currentTick > until);
    }

    public boolean isImmune(UUID playerId) {
        Long until = immuneUntil.get(playerId);
        return until != null && currentTick <= until;
    }

    public int remainingImmunityTicks(UUID playerId) {
        Long until = immuneUntil.get(playerId);
        if (until == null) return 0;
        long remaining = until - currentTick;
        return remaining > 0 ? (int) Math.min(Integer.MAX_VALUE, remaining) : 0;
    }

    public int continuousDamageTicks(UUID playerId) {
        Streak streak = streaks.get(playerId);
        return streak == null ? 0 : streak.damageTicks;
    }

    /**
     * Records one server tick where a vulnerable player is inside the hungry node's damage zone.
     *
     * @return true if this tick triggered the 5-second immunity window
     */
    public boolean recordDamageZone(UUID playerId, boolean damaged, int invulnerableTime) {
        if (isImmune(playerId)) return false;
        Streak streak = streaks.get(playerId);
        if (damaged) {
            if (streak == null || currentTick - streak.lastHitTick > MAX_HIT_GAP_TICKS) {
                streak = new Streak();
                streaks.put(playerId, streak);
            }
            streak.lastHitTick = currentTick;
            streak.damageTicks++;
        } else {
            if (streak == null || currentTick - streak.lastHitTick > MAX_HIT_GAP_TICKS) return false;
            // Count only ticks within vanilla damage invulnerability frames after a real hit.
            if (invulnerableTime <= 10) return false;
            streak.damageTicks++;
        }
        if (streak.damageTicks >= CONTINUOUS_DAMAGE_TICKS) {
            streaks.remove(playerId);
            immuneUntil.put(playerId, currentTick + IMMUNITY_TICKS);
            return true;
        }
        return false;
    }

    public void clearStreak(UUID playerId) {
        streaks.remove(playerId);
    }

    public boolean clearAll() {
        streaks.clear();
        if (immuneUntil.isEmpty()) return false;
        immuneUntil.clear();
        return true;
    }

    public void saveImmunities(CompoundTag parent) {
        if (immuneUntil.isEmpty()) return;
        var tag = new CompoundTag();
        for (var entry : immuneUntil.entrySet()) {
            long remaining = entry.getValue() - currentTick;
            if (remaining > 0) {
                tag.putInt(entry.getKey().toString(), (int) Math.min(IMMUNITY_TICKS, remaining));
            }
        }
        if (!tag.isEmpty()) parent.put(IMMUNITY_TAG, tag);
    }

    public void loadImmunities(CompoundTag parent) {
        immuneUntil.clear();
        if (!parent.contains(IMMUNITY_TAG, Tag.TAG_COMPOUND)) return;
        var tag = parent.getCompound(IMMUNITY_TAG);
        for (var key : tag.getAllKeys()) {
            try {
                var id = UUID.fromString(key);
                int remaining = tag.getInt(key);
                if (remaining > 0) immuneUntil.put(id, currentTick + Math.min(IMMUNITY_TICKS, remaining));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed keys from external edits.
            }
        }
    }
}
