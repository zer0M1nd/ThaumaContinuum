package me.zer0m1nd.thaumacont.base.api.research;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

/** Fired once per newly committed research key, including automatic and administrative unlocks. */
public class ResearchCompletedEvent extends PlayerEvent {
    private final String researchKey;

    public ResearchCompletedEvent(ServerPlayer player, String researchKey) {
        super(player);
        this.researchKey = researchKey;
    }

    public ServerPlayer getPlayer() { return (ServerPlayer) getEntity(); }
    public String getResearchKey() { return researchKey; }
}
