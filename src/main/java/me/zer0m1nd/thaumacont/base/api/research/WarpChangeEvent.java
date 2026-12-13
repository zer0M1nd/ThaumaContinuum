package me.zer0m1nd.thaumacont.base.api.research;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Cancelable;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge.WarpKind;

/** Synchronous, pre-commit change of one warp balance. Cancel or edit the delta on this event. */
@Cancelable
public class WarpChangeEvent extends PlayerEvent {
    private final WarpKind kind;
    private final int before;
    private int delta;

    public WarpChangeEvent(ServerPlayer player, WarpKind kind, int before, int delta) {
        super(player);
        this.kind = kind;
        this.before = before;
        this.delta = delta;
    }

    public ServerPlayer getPlayer() { return (ServerPlayer) getEntity(); }
    public WarpKind getKind() { return kind; }
    public int getBefore() { return before; }
    public int getDelta() { return delta; }
    public void setDelta(int delta) { this.delta = delta; }
    public int getAfter() { return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, (long) before + delta)); }
}
