package me.zer0m1nd.thaumacont.base.api.research;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import me.zer0m1nd.thaumacont.base.api.aspects.Aspect;

/** Fired after learning an aspect that was absent from the player's previous knowledge. */
public class AspectDiscoveredEvent extends PlayerEvent {
    private final Aspect aspect;

    public AspectDiscoveredEvent(ServerPlayer player, Aspect aspect) { super(player); this.aspect = aspect; }
    public ServerPlayer getPlayer() { return (ServerPlayer) getEntity(); }
    public Aspect getAspect() { return aspect; }
}
