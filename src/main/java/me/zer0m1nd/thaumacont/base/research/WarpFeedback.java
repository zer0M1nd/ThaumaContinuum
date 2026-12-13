package me.zer0m1nd.thaumacont.base.research;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;
import me.zer0m1nd.thaumacont.base.network.WarpGainPacket;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge.WarpKind;

/** Balances from one committed transaction, before a research listener can grant additional rewards. */
public final class WarpFeedback {
    private final EnumMap<WarpKind,Integer> changes = new EnumMap<>(WarpKind.class);
    private final EnumMap<WarpKind,Integer> balances = new EnumMap<>(WarpKind.class);

    void committed(PlayerKnowledge before, PlayerKnowledge after) {
        for (var kind : WarpKind.values()) {
            balances.put(kind, after.warp(kind));
            changes.put(kind, after.warp(kind) - (before == null ? 0 : before.warp(kind)));
        }
    }
    public int delta(WarpKind kind) { return changes.get(kind); }
    public int balance(WarpKind kind) { return balances.get(kind); }
    public void notify(ServerPlayer player, WarpKind kind) {
        int delta = delta(kind);
        if (delta != 0) TCNetwork.send(player, new WarpGainPacket(kind, delta));
    }

    /** Other callers can complete siblings in a single payment. Allocate the committed amounts to their notices. */
    public List<ResearchProgression.Completion> completions(List<ResearchProgression.Completion> requested) {
        int permanent = Math.max(0, delta(WarpKind.PERMANENT));
        int sticky = Math.max(0, delta(WarpKind.STICKY));
        long expectedPermanent = requested.stream().mapToLong(ResearchProgression.Completion::permanentWarp).sum();
        long expectedSticky = requested.stream().mapToLong(ResearchProgression.Completion::stickyWarp).sum();
        if (expectedPermanent == permanent && expectedSticky == sticky) return requested;
        var results = new ArrayList<ResearchProgression.Completion>(requested.size());
        for (var row : requested) {
            int p = payment(row.permanentWarp(), expectedPermanent, permanent);
            int s = payment(row.stickyWarp(), expectedSticky, sticky);
            results.add(new ResearchProgression.Completion(row.key(), p, s));
            permanent -= p; sticky -= s;
            expectedPermanent -= row.permanentWarp(); expectedSticky -= row.stickyWarp();
        }
        return List.copyOf(results);
    }
    public ResearchProgression.Completion completion(ResearchProgression.Completion row) {
        return completions(List.of(row)).get(0);
    }
    private static int payment(int nominal, long remainingNominal, int available) {
        if (nominal == 0) return 0;
        return remainingNominal == nominal ? available : Math.min(available, nominal);
    }
}
