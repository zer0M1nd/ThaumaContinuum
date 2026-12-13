package me.zer0m1nd.thaumacont.base.compat.kubejs;

import dev.latvian.mods.kubejs.script.ScriptType;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.compat.kubejs.component.AspectCosts;
import me.zer0m1nd.thaumacont.base.research.KnowledgeSavedData;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;
import me.zer0m1nd.thaumacont.base.api.ThaumaContinuumApiHelper;
import me.zer0m1nd.thaumacont.base.api.aspects.Aspect;
import me.zer0m1nd.thaumacont.base.api.aspects.AspectList;

/** Script bindings for server-owned knowledge, aspects and wand payments. */
public final class ThaumaContinuumJS {
    private final ScriptType type;
    ThaumaContinuumJS(ScriptType type) { this.type = type; }

    private void requireServer() {
        if (type != ScriptType.SERVER) throw new IllegalStateException("Use Thauma Continuum gameplay functions in server_scripts");
    }
    private ServerPlayer player(Player player) {
        requireServer();
        if (!(player instanceof ServerPlayer server) || !server.server.isSameThread())
            throw new IllegalArgumentException("This operation requires a player on the server thread");
        return server;
    }
    public Aspect aspect(String tag) {
        requireServer();
        var value = Aspect.getAspect(tag);
        if (value == null) throw new IllegalArgumentException("Unknown aspect: " + tag);
        return value;
    }

    public AspectList aspects(Object... pairs) {
        requireServer();
        if (pairs.length == 1) return amounts(pairs[0]);
        if (pairs.length % 2 != 0) throw new IllegalArgumentException("Expected aspect, amount pairs");
        var map = new LinkedHashMap<String,Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            String tag = pairs[i] instanceof Aspect a ? a.getTag() : String.valueOf(pairs[i]);
            if (map.putIfAbsent(tag, pairs[i + 1]) != null) throw new IllegalArgumentException("Repeated aspect: " + tag);
        }
        return amounts(map);
    }
    private static AspectList amounts(Object raw) {
        var list = new AspectList();
        AspectCosts.amounts(raw, false).entrySet().forEach(e ->
                list.add(Aspect.getAspect(e.getKey()), e.getValue().getAsBigDecimal().intValueExact()));
        return list;
    }
    public AspectList getAspects(ItemStack item) { requireServer(); return ThaumaContinuumApiHelper.getObjectAspects(item); }
    public boolean isResearchComplete(Player player, String key) { return ThaumaContinuumApiHelper.isResearchComplete(player(player), key); }
    public boolean completeResearch(Player player, String key) { return ThaumaContinuumApiHelper.completeResearch(player(player), key); }
    public void addResearchPoints(Player player, String aspect, int amount) {
        if (amount < Short.MIN_VALUE || amount > Short.MAX_VALUE) throw new IllegalArgumentException("amount must fit a signed short");
        ThaumaContinuumApiHelper.addResearchPoints(player(player), aspect(aspect), (short)amount);
    }
    public Map<String, Integer> getWarp(Player player) {
        var server = player(player);
        var snapshot = KnowledgeSavedData.get(server.server).snapshot(server.getUUID());
        var result = new LinkedHashMap<String,Integer>();
        for (var kind : PlayerKnowledge.WarpKind.values())
            result.put(kind.name().toLowerCase(Locale.ROOT), snapshot.map(k -> k.warp(kind)).orElse(0));
        return result;
    }
    public void addWarp(Player player, int amount, String kind) {
        var server = player(player);
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "permanent" -> ThaumaContinuumApiHelper.addWarpToPlayer(server, amount, false);
            case "sticky" -> ThaumaContinuumApiHelper.addStickyWarpToPlayer(server, amount);
            case "temporary" -> ThaumaContinuumApiHelper.addWarpToPlayer(server, amount, true);
            default -> throw new IllegalArgumentException("Unknown warp kind: " + kind);
        }
    }
    public boolean consumeVis(Player player, Object cost) {
        var server = player(player);
        var requested = AspectCosts.amounts(cost, true);
        var centivis = new LinkedHashMap<me.zer0m1nd.thaumacont.base.aspect.Aspect, Integer>();
        requested.entrySet().forEach(e -> centivis.put(aspect(e.getKey()).unwrap(),
                e.getValue().getAsBigDecimal().movePointRight(2).intValueExact()));
        return me.zer0m1nd.thaumacont.base.content.WandInventory.consume(server, centivis);
    }
    /** Null clears the corresponding extension and uses the golem's regular material or core. */
    public void configureGolem(me.zer0m1nd.thaumacont.base.content.GolemEntity golem, String material, String task) {
        requireServer();
        me.zer0m1nd.thaumacont.base.api.golems.GolemApi.configure(golem, material == null ? null : net.minecraft.resources.ResourceLocation.parse(material),
                task == null ? null : net.minecraft.resources.ResourceLocation.parse(task), golem.configuration().blockAppearance());
    }
}
