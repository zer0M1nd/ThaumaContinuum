package me.zer0m1nd.thaumacont.base.research;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.aspect.LegacyAspect;
import static org.junit.jupiter.api.Assertions.*;

class KnowledgeTransactionTest {
    private final AspectCatalog catalog = new AspectCatalog(Arrays.stream(LegacyAspect.values()).map(LegacyAspect::create).toList());
    @Test void siblingCompletionNoticesUseOnlyTheWarpActuallyCommitted() {
        var before = PlayerKnowledge.firstLogin(catalog, bound -> 0);
        before.setWarp(PlayerKnowledge.WarpKind.PERMANENT, 6);
        var after = before.copy();
        after.setWarp(PlayerKnowledge.WarpKind.STICKY, 5);
        var feedback = new WarpFeedback();
        feedback.committed(before, after);
        var awards = List.of(new ResearchProgression.Completion("A", 1, 1),
                new ResearchProgression.Completion("B", 2, 1), new ResearchProgression.Completion("C", 0, 0));
        assertEquals(List.of(new ResearchProgression.Completion("A", 0, 1),
                new ResearchProgression.Completion("B", 0, 4), new ResearchProgression.Completion("C", 0, 0)),
                feedback.completions(awards));
        assertEquals(6, feedback.balance(PlayerKnowledge.WarpKind.PERMANENT));
        after.setWarp(PlayerKnowledge.WarpKind.STICKY, 0);
        assertEquals(5, feedback.delta(PlayerKnowledge.WarpKind.STICKY));
    }
    @Test void replacementOwnsItsCopyAndRejectsStaleOrUnknownPlayer() {
        var storage = new KnowledgeSavedData(catalog);
        var id = UUID.randomUUID(); storage.ensure(id, bound -> 0);
        var proposed = storage.snapshot(id).orElseThrow();
        proposed.setPool(catalog.require("aer"), (short) 42);
        long revision = storage.revision(id);
        assertFalse(storage.replace(UUID.randomUUID(), 0, proposed));
        assertFalse(storage.replace(id, revision - 1, proposed));
        assertNotEquals(42, storage.snapshot(id).orElseThrow().pool(catalog.require("aer")));
        assertTrue(storage.replace(id, revision, proposed));
        proposed.setPool(catalog.require("aer"), (short) 99);
        assertEquals(42, storage.snapshot(id).orElseThrow().pool(catalog.require("aer")));
        assertEquals(revision + 1, storage.revision(id));
        assertFalse(storage.replace(id, revision, proposed));
    }
}
