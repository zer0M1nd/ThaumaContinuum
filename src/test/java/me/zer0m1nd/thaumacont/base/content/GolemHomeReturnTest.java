package me.zer0m1nd.thaumacont.base.content;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class GolemHomeReturnTest {
    @Test
    void teleportThresholdsDistinguishGroundedAndAirborne() {
        assertFalse(GolemHomeReturn.shouldTeleport(true, GolemHomeReturn.GROUNDED_UNREACHABLE_TICKS - 1));
        assertTrue(GolemHomeReturn.shouldTeleport(true, GolemHomeReturn.GROUNDED_UNREACHABLE_TICKS));

        assertFalse(GolemHomeReturn.shouldTeleport(false, GolemHomeReturn.GROUNDED_UNREACHABLE_TICKS));
        assertFalse(GolemHomeReturn.shouldTeleport(false, GolemHomeReturn.AIRBORNE_UNREACHABLE_TICKS - 1));
        assertTrue(GolemHomeReturn.shouldTeleport(false, GolemHomeReturn.AIRBORNE_UNREACHABLE_TICKS));
    }

    @Test
    void teleportCandidatesPrioritizeHomeThenBelowThenSameLevelNeighbors() {
        var home = new BlockPos(10, 64, -5);
        var candidates = GolemHomeReturn.teleportCandidates(home);

        assertEquals(27, candidates.size());
        assertEquals(27, new HashSet<>(candidates).size(), "All 27 neighborhood positions must be unique");
        assertEquals(home, candidates.get(0), "Exact home position must be tried first");
        assertEquals(home.below(), candidates.get(1), "Directly below home (wall-mounted chest) must be tried second");

        // Next 4 entries must be cardinal same-Y neighbors (distance squared 1).
        for (int i = 2; i < 6; i++) {
            assertEquals(home.getY(), candidates.get(i).getY());
            assertEquals(1, candidates.get(i).distSqr(home));
        }
        // Next 4 entries must be diagonal same-Y neighbors (distance squared 2).
        for (int i = 6; i < 10; i++) {
            assertEquals(home.getY(), candidates.get(i).getY());
            assertEquals(2, candidates.get(i).distSqr(home));
        }
        // Remaining 17 entries are y +/- 1.
        for (int i = 10; i < 27; i++) {
            assertEquals(1, Math.abs(candidates.get(i).getY() - home.getY()));
        }
    }
}
