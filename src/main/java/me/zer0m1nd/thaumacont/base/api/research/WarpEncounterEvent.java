package me.zer0m1nd.thaumacont.base.api.research;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Cancelable;

/** Before a selected random encounter. Listeners can substitute another enabled data entry. */
@Cancelable
public class WarpEncounterEvent extends PlayerEvent {
    private ResourceLocation eventId;
    private final int strength;

    public WarpEncounterEvent(ServerPlayer player, ResourceLocation eventId, int strength) {
        super(player);
        this.eventId = eventId;
        this.strength = strength;
    }
    public ServerPlayer getPlayer() { return (ServerPlayer) getEntity(); }
    public ResourceLocation getEventId() { return eventId; }
    public void setEventId(ResourceLocation value) { eventId = Objects.requireNonNull(value); }
    public int getStrength() { return strength; }
}
