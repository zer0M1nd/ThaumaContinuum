package me.zer0m1nd.thaumacont.base.content;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class HungryNodePlayerTrackerTest {
    @Test
    void tenSecondsOfVanillaIframeDamageTriggersExactFiveSecondImmunity() {
        var tracker = new HungryNodePlayerTracker();
        var player = UUID.randomUUID();

        // Simulate vanilla 10-tick i-frame damage cadence for 200 ticks (10 seconds).
        int invuln = 0;
        for (int tick = 0; tick < 200; tick++) {
            assertFalse(tracker.tickServer(), "No immunity expiration before trigger on tick " + tick);
            assertFalse(tracker.isImmune(player), "Should not be immune on tick " + tick);
            boolean hit = invuln <= 10;
            if (hit) invuln = 20;
            boolean triggered = tracker.recordDamageZone(player, hit, invuln);
            if (tick < 199) {
                assertFalse(triggered, "Should not trigger early on tick " + tick);
                assertEquals(tick + 1, tracker.continuousDamageTicks(player));
            } else {
                assertTrue(triggered, "Must trigger immunity on the 200th tick (10 seconds)");
                assertTrue(tracker.isImmune(player));
                assertEquals(HungryNodePlayerTracker.IMMUNITY_TICKS, tracker.remainingImmunityTicks(player));
                assertEquals(0, tracker.continuousDamageTicks(player));
            }
            if (invuln > 0) invuln--;
        }

        // Next 100 ticks (5 seconds): node is ineffective against this player.
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(tracker.tickServer(), "Immunity must stay active on immune tick " + tick);
            assertTrue(tracker.isImmune(player), "Player must remain immune on immune tick " + tick);
            assertEquals(99 - tick, tracker.remainingImmunityTicks(player));
        }

        // Tick 101 after trigger: immunity expires and signals sync.
        assertTrue(tracker.tickServer(), "Expiration tick must signal sync");
        assertFalse(tracker.isImmune(player));
        assertEquals(0, tracker.remainingImmunityTicks(player));

        // Second cycle starts fresh from 0 and takes another full 200 ticks.
        for (int tick = 0; tick < 199; tick++) {
            tracker.tickServer();
            assertFalse(tracker.recordDamageZone(player, true, 0));
        }
        tracker.tickServer();
        assertTrue(tracker.recordDamageZone(player, true, 0));
        assertTrue(tracker.isImmune(player));
    }

    @Test
    void leavingDamageZoneResetsContinuousStreakWithoutTriggering() {
        var tracker = new HungryNodePlayerTracker();
        var player = UUID.randomUUID();

        // Take 120 ticks (6 seconds) of damage.
        for (int tick = 0; tick < 120; tick++) {
            tracker.tickServer();
            assertFalse(tracker.recordDamageZone(player, tick % 10 == 0, 20 - (tick % 10)));
        }
        assertEquals(120, tracker.continuousDamageTicks(player));

        // Step out of the damage zone for 16 ticks (> MAX_HIT_GAP_TICKS).
        for (int tick = 0; tick < 16; tick++) {
            tracker.tickServer();
        }
        assertEquals(0, tracker.continuousDamageTicks(player));
        assertFalse(tracker.isImmune(player));

        // Returning for another 120 ticks must not trigger immunity.
        for (int tick = 0; tick < 120; tick++) {
            tracker.tickServer();
            assertFalse(tracker.recordDamageZone(player, tick % 10 == 0, 20 - (tick % 10)));
        }
        assertEquals(120, tracker.continuousDamageTicks(player));
        assertFalse(tracker.isImmune(player));
    }

    @Test
    void negatedDamageOutsideIframesNeverAccumulates() {
        var tracker = new HungryNodePlayerTracker();
        var player = UUID.randomUUID();

        for (int tick = 0; tick < 250; tick++) {
            tracker.tickServer();
            assertFalse(tracker.recordDamageZone(player, false, 0));
            assertEquals(0, tracker.continuousDamageTicks(player));
        }
        assertFalse(tracker.isImmune(player));
    }

    @Test
    void briefBounceDoesNotLoseProgressOrGrantFreeTicks() {
        var tracker = new HungryNodePlayerTracker();
        var player = UUID.randomUUID();

        // Hit on tick 0, i-frames ticks 1..9 -> 10 damage ticks.
        for (int tick = 0; tick < 10; tick++) {
            tracker.tickServer();
            tracker.recordDamageZone(player, tick == 0, 20 - tick);
        }
        assertEquals(10, tracker.continuousDamageTicks(player));

        // Bounce outside for 2 ticks: no ticks added, streak preserved.
        tracker.tickServer();
        tracker.tickServer();
        assertEquals(10, tracker.continuousDamageTicks(player));

        // Return and get hit: streak resumes at 11.
        tracker.tickServer();
        tracker.recordDamageZone(player, true, 20);
        assertEquals(11, tracker.continuousDamageTicks(player));
    }

    @Test
    void playersAreTrackedIndependentlyAndClearWorks() {
        var tracker = new HungryNodePlayerTracker();
        var alice = UUID.randomUUID();
        var bob = UUID.randomUUID();

        for (int tick = 0; tick < 200; tick++) {
            tracker.tickServer();
            tracker.recordDamageZone(alice, true, 0);
            if (tick >= 100) tracker.recordDamageZone(bob, true, 0);
        }
        assertTrue(tracker.isImmune(alice));
        assertFalse(tracker.isImmune(bob));
        assertEquals(100, tracker.continuousDamageTicks(bob));

        tracker.clearStreak(bob);
        assertEquals(0, tracker.continuousDamageTicks(bob));
        assertTrue(tracker.isImmune(alice));

        assertTrue(tracker.clearAll());
        assertFalse(tracker.isImmune(alice));
        assertFalse(tracker.clearAll());
    }

    @Test
    void nbtSerializationAndClientCountdownStayInSync() {
        var server = new HungryNodePlayerTracker();
        var client = new HungryNodePlayerTracker();
        var player = UUID.randomUUID();

        // Empty state writes nothing to NBT.
        var emptyTag = new CompoundTag();
        server.saveImmunities(emptyTag);
        assertFalse(emptyTag.contains(HungryNodePlayerTracker.IMMUNITY_TAG));

        // Trigger immunity on server.
        for (int tick = 0; tick < 200; tick++) {
            server.tickServer();
            server.recordDamageZone(player, true, 0);
        }
        var syncTag = new CompoundTag();
        server.saveImmunities(syncTag);
        assertTrue(syncTag.contains(HungryNodePlayerTracker.IMMUNITY_TAG));

        // Client loads sync tag at an arbitrary local tick offset.
        for (int i = 0; i < 37; i++) client.tickClient();
        client.loadImmunities(syncTag);

        // Both server and client stay immune for exactly 100 ticks and expire together.
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(server.tickServer());
            client.tickClient();
            assertTrue(server.isImmune(player));
            assertTrue(client.isImmune(player));
        }
        assertTrue(server.tickServer());
        client.tickClient();
        assertFalse(server.isImmune(player));
        assertFalse(client.isImmune(player));

        // Malformed NBT keys are safely ignored, and empty sync clears prior client immunity.
        var malformed = new CompoundTag();
        var nested = new CompoundTag();
        nested.putInt("not-a-uuid", 50);
        nested.putInt(player.toString(), 40);
        malformed.put(HungryNodePlayerTracker.IMMUNITY_TAG, nested);
        client.loadImmunities(malformed);
        assertTrue(client.isImmune(player));

        client.loadImmunities(new CompoundTag());
        assertFalse(client.isImmune(player));
    }
}
