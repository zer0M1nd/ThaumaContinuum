package me.zer0m1nd.thaumacont.base.research;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import me.zer0m1nd.thaumacont.base.content.TCItems;
import me.zer0m1nd.thaumacont.base.network.LensPacket;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;

/** Server publishes the lens display while held; clients cannot request arbitrary hidden world data. */
public class ThaumometerLens {
    private static final Map<Connection, LensPacket> SENT = new IdentityHashMap<>();
    private ThaumometerLens() {}
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        KnowledgeSavedData savedData = null;
        for (var player : event.getServer().getPlayerList().getPlayers()) {
            var connection = player.connection.connection;
            boolean held = player.getMainHandItem().is(TCItems.THAUMOMETER.get())
                    || player.getOffhandItem().is(TCItems.THAUMOMETER.get());
            if (!held && !SENT.containsKey(connection)) continue;
            // When already holding the Thaumometer with an established packet, sample every 2 ticks (10 Hz)
            // instead of 20 Hz; unequipping (held == false) clears immediately.
            if (held && SENT.containsKey(connection) && (player.tickCount & 1) != 0) continue;
            var selection = held ? ScanTargetSelector.select(player) : java.util.Optional.<ScanTargetSelector.Selection>empty();
            Component name = selection.map(ScanTargetSelector.Selection::name).orElse(Component.empty());
            List<LensPacket.Value> aspects = List.of();
            Component details = Component.empty();
            if (savedData == null) savedData = KnowledgeSavedData.get(player.getServer());
            var knowledge = savedData.snapshot(player.getUUID());
            if (selection.isPresent()) {
                var target = selection.get().target();
                if (knowledge.isPresent() && target.identity().filter(id -> knowledge.get().scanned(target.kind(), id)).isPresent()) {
                    var node = selection.get().node();
                    var values = node.map(me.zer0m1nd.thaumacont.base.content.NodeJarData::aspects).orElseGet(target::aspects);
                    if (node.isPresent()) {
                        var value = node.get();
                        var description = Component.translatable("nodetype." + value.type() + ".name");
                        if (value.modifier()!=null) description.append(", ").append(Component.translatable("nodemod." + value.modifier() + ".name"));
                        details = description;
                    }
                    // The old scanner uses getAspectsSorted (tag order), not its amount sorter.
                    aspects = values.alphabetical().stream()
                            .map(aspect -> new LensPacket.Value(aspect.tag(), values.amount(aspect))).toList();
                    if(aspects.isEmpty())aspects=List.of(new LensPacket.Value(ScanIdentity.EMPTY_ICON,0));
                }
            }
            var packet = me.zer0m1nd.thaumacont.base.api.research.ScannerViews.lens(new me.zer0m1nd.thaumacont.base.api.research.ScannerViews.Lens(player,
                    selection.map(ScanTargetSelector.Selection::target).orElse(null),knowledge.orElse(null)),
                    new LensPacket(player.level().dimension().location(), name, aspects, details));
            if (!packet.equals(SENT.get(connection))) TCNetwork.send(player, packet);
            if (held) SENT.put(connection, packet); else SENT.remove(connection);
        }
    }
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) SENT.remove(player.connection.connection);
    }
    public static void stopped(ServerStoppedEvent event) { SENT.clear(); }
}
