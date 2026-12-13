package me.zer0m1nd.thaumacont.base.research;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.AspectCatalog;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;

/** Overworld-owned, server-only knowledge shared across dimensions and player respawns. */
public  class KnowledgeSavedData extends SavedData {
    private static final String FILE_ID = "thaumacontinuum_knowledge";
    private final AspectCatalog catalog;
    private final Map<UUID, PlayerKnowledge> players = new LinkedHashMap<>();
    private final Map<UUID, Long> revisions = new LinkedHashMap<>();
    private final java.util.Set<UUID> pendingWarp = new java.util.HashSet<>();
    private MinecraftServer server;
    private CompoundTag unreadable;

    public KnowledgeSavedData(AspectCatalog catalog) { this.catalog = catalog; }

    public static KnowledgeSavedData get(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("Knowledge must be accessed on the server thread");
        var data = server.overworld().getDataStorage().computeIfAbsent(
                tag -> load(tag, TCAspects.catalog()), () -> new KnowledgeSavedData(TCAspects.catalog()), FILE_ID);
        data.server = server;
        return data;
    }

    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var data = get(player.getServer());
            if (data.unreadable == null) {
                boolean firstVisit = !data.players.containsKey(player.getUUID());
                data.ensure(player.getUUID(), player.getRandom()::nextInt);
                if (firstVisit) {
                    var book = new net.minecraft.world.item.ItemStack(me.zer0m1nd.thaumacont.base.content.TCItems.THAUMONOMICON.get());
                    player.sendSystemMessage(welcomeAttribution());
                    player.sendSystemMessage(Component.translatable("thaumacontinuum.welcome.book", book.getDisplayName()));
                }
                var progression = ResearchCatalogs.progression();
                // The installed catalog may have gained item-triggered addon research
                // since the item was scanned. Recover it without scanning again.
                data.update(player, player.getRandom()::nextInt, knowledge -> {
                    progression.unlockAutomatic(knowledge, me.zer0m1nd.thaumacont.base.config.TCConfig.SERVER.disableWarp.get());
                    ResearchClues.restoreKnownItems(knowledge);
                    return null;
                });
            }
        }
    }

    static Component welcomeAttribution() {
        var remake = Component.translatable("itemGroup.thaumacontinuum").withStyle(ChatFormatting.LIGHT_PURPLE);
        var original = welcomeLink(Component.translatable("thaumacontinuum.welcome.original"),
                "thaumacontinuum.welcome.original_link", "https://www.curseforge.com/minecraft/mc-mods/thaumcraft/files/2227552");
        var author = welcomeLink(Component.literal("Azanor"), "thaumacontinuum.welcome.author_link",
                "https://www.curseforge.com/members/azanor13/projects");
        // Older clients know only the two-argument welcome.source translation.
        return Component.translatableWithFallback("thaumacontinuum.welcome.attribution",
                "%1$s is an unofficial modern remake of %2$s. The original was created by %3$s.", remake, original, author);
    }

    private static Component welcomeLink(net.minecraft.network.chat.MutableComponent name, String hoverKey, String url) {
        return name.withStyle(Style.EMPTY.withColor(ChatFormatting.LIGHT_PURPLE)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatableWithFallback(hoverKey, "%s", url))));
    }

    public void ensure(UUID player, IntUnaryOperator random) {
        requireWritable();
        if (!players.containsKey(player)) {
            players.put(player, PlayerKnowledge.firstLogin(catalog, random));
            revisions.put(player, 1L);
            setDirty();
        }
    }

    public Optional<PlayerKnowledge> snapshot(UUID player) { return Optional.ofNullable(players.get(me.zer0m1nd.thaumacont.base.api.wands.WandAutomation.readIdentity(player))).map(PlayerKnowledge::copy); }
    public long revision(UUID player) { return revisions.getOrDefault(player, 0L); }

    /** Commit an already validated transaction only against the snapshot it was computed from. */
    public boolean replace(UUID player, long expectedRevision, PlayerKnowledge next) {
        return replace(player, null, expectedRevision, next, null);
    }

    public boolean replace(ServerPlayer actor, long expectedRevision, PlayerKnowledge next, WarpFeedback feedback) {
        return replace(actor.getUUID(), actor, expectedRevision, next, feedback);
    }

    private boolean replace(UUID player, ServerPlayer actor, long expectedRevision, PlayerKnowledge next, WarpFeedback feedback) {
        requireWritable();
        if (!players.containsKey(player) || revision(player) != expectedRevision) return false;
        commit(player, actor, players.get(player), next.copy(), feedback);
        return true;
    }

    /** Edit a copy so failed validations or arithmetic cannot persist a partial reward. */
    public <R> R update(UUID player, IntUnaryOperator random, Function<PlayerKnowledge, R> operation) {
        return update(player, null, random, operation, null);
    }

    public <R> R update(ServerPlayer player, IntUnaryOperator random, Function<PlayerKnowledge,R> operation) {
        return update(player.getUUID(), player, random, operation, null);
    }

    public <R> R update(ServerPlayer player, IntUnaryOperator random, Function<PlayerKnowledge,R> operation, WarpFeedback feedback) {
        return update(player.getUUID(), player, random, operation, feedback);
    }

    public void addWarp(ServerPlayer player, IntUnaryOperator random, PlayerKnowledge.WarpKind kind, int amount) {
        var feedback = new WarpFeedback();
        update(player, random, knowledge -> {
            knowledge.changeWarp(kind, amount);
            knowledge.setWarpCounter(knowledge.totalWarp());
            return null;
        }, feedback);
        feedback.notify(player, kind);
    }

    private <R> R update(UUID player, ServerPlayer actor, IntUnaryOperator random, Function<PlayerKnowledge, R> operation, WarpFeedback feedback) {
        requireWritable();
        if (pendingWarp.contains(player)) throw new IllegalStateException("Edit the pending warp event before changing this player's knowledge again");
        var existing = players.get(player);
        var next = existing == null ? PlayerKnowledge.firstLogin(catalog, random) : existing.copy();
        R result = operation.apply(next);
        commit(player, actor, existing, next, feedback);
        return result;
    }

    private void commit(UUID player, ServerPlayer actor, PlayerKnowledge existing, PlayerKnowledge next, WarpFeedback feedback) {
        if (pendingWarp.contains(player)) throw new IllegalStateException("Another warp change is pending for this player");
        restoreCluesAfterProgress(existing,next);
        if (actor == null && server != null) actor = server.getPlayerList().getPlayer(player);
        if (actor != null) {
            boolean refreshCounter = next.warpCounter() == next.totalWarp();
            boolean adjusted = false;
            pendingWarp.add(player);
            try {
                for (var kind : PlayerKnowledge.WarpKind.values()) {
                    int before = existing == null ? 0 : existing.warp(kind);
                    int requested = next.warp(kind);
                    if (requested == before) continue;
                    var change = new me.zer0m1nd.thaumacont.base.api.research.WarpChangeEvent(actor, kind, before, requested - before);
                    int after = net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(change) ? before : change.getAfter();
                    next.setWarp(kind, after);
                    adjusted |= after != requested;
                }
            } finally { pendingWarp.remove(player); }
            if (adjusted && refreshCounter) {
                boolean unchanged = existing != null && java.util.Arrays.stream(PlayerKnowledge.WarpKind.values())
                        .allMatch(kind -> next.warp(kind) == existing.warp(kind));
                next.setWarpCounter(unchanged ? existing.warpCounter() : next.totalWarp());
            }
        }
        long revision = Math.incrementExact(revision(player));
        players.put(player, next.copy());
        revisions.put(player, revision);
        setDirty();
        if (feedback != null) feedback.committed(existing, next);
        if (actor == null) return;
        // Listeners can immediately query or grant research again against the committed revision.
        for (String key : next.researchMarkers()) {
            if ((existing == null || !existing.researchMarkers().contains(key)) && ResearchCatalogs.catalog().find(key).isPresent()) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new me.zer0m1nd.thaumacont.base.api.research.ResearchCompletedEvent(actor, key));
            }
        }
        if (existing != null) for (var aspect : next.knownAspects().keySet()) {
            if (!existing.knows(aspect)) net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new me.zer0m1nd.thaumacont.base.api.research.AspectDiscoveredEvent(actor, me.zer0m1nd.thaumacont.base.api.aspects.Aspect.wrap(aspect)));
        }
    }

    private static void restoreCluesAfterProgress(PlayerKnowledge before,PlayerKnowledge after){
        if(ResearchDefinitions.server()==null)return; // No authoritative catalog during early load.
        if(before==null || !before.researchMarkers().equals(after.researchMarkers())
                || !before.scannedKeys(PlayerKnowledge.ScanKind.OBJECT).equals(after.scannedKeys(PlayerKnowledge.ScanKind.OBJECT)))
            ResearchClues.restoreKnownItems(after);
    }

    public static KnowledgeSavedData load(CompoundTag root, AspectCatalog catalog) {
        var result = new KnowledgeSavedData(catalog);
        if (!root.contains("version", Tag.TAG_INT) || root.getInt("version") != 1
                || !(root.get("players") instanceof ListTag rows)
                || (!rows.isEmpty() && rows.getElementType() != Tag.TAG_COMPOUND)) {
            return result.preserveUnreadable(root);
        }
        for (Tag value : rows) {
            var row = (CompoundTag) value;
            if (!row.hasUUID("uuid") || !row.contains("knowledge", Tag.TAG_COMPOUND)) {
                return result.preserveUnreadable(root);
            }
            UUID id = row.getUUID("uuid");
            if (result.players.containsKey(id)) return result.preserveUnreadable(root);
            var read = KnowledgeNbt.read(row.getCompound("knowledge"), catalog);
            if (!read.problems().isEmpty()) ThaumaContinuum.LOGGER.warn("Recovered player knowledge {}: {}", id, read.problems());
            result.players.put(id, read.knowledge());
        }
        return result;
    }

    @Override
    public CompoundTag save(CompoundTag root) {
        if (unreadable != null) return unreadable.copy();
        var rows = new ListTag();
        players.forEach((id, knowledge) -> {
            var row = new CompoundTag();
            row.putUUID("uuid", id);
            row.put("knowledge", KnowledgeNbt.write(knowledge));
            rows.add(row);
        });
        root.putInt("version", 1);
        root.put("players", rows);
        return root;
    }

    private KnowledgeSavedData preserveUnreadable(CompoundTag original) {
        // DimensionDataStorage catches load exceptions and would otherwise create a fresh empty file.
        unreadable = original.copy();
        players.clear();
        ThaumaContinuum.LOGGER.error("Thauma Continuum knowledge file has an unsupported or malformed player container; preserving it without changes");
        return this;
    }

    private void requireWritable() {
        if (unreadable != null) throw new IllegalStateException("Thauma Continuum knowledge file requires format recovery before editing");
    }
}
