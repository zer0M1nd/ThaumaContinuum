package me.zer0m1nd.thaumacont.base.client;

import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import me.zer0m1nd.thaumacont.base.ThaumaContinuum;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.research.PlayerKnowledge;
import me.zer0m1nd.thaumacont.base.research.sync.KnowledgeTransfer;

/** Client-thread display cache only; it never awards knowledge or writes world storage. */
@Mod.EventBusSubscriber(modid = ThaumaContinuum.MOD_ID, value = Dist.CLIENT)
public class ClientKnowledge {
    private static Connection connection;
    private static KnowledgeTransfer.Receiver receiver;
    private static PlayerKnowledge knowledge;
    private static Optional<PlayerKnowledge> cachedDisplaySnapshot = Optional.empty();
    private static volatile java.util.Set<String> knownAspectTags = java.util.Set.of();
    private static volatile me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader presentationReader = me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader.empty();
    public static me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader presentationReader() { return presentationReader; }
    public static Optional<PlayerKnowledge> displaySnapshot() { requireThread(); return cachedDisplaySnapshot; }
    private static long revision;
    private static volatile boolean openedBook;
    @SubscribeEvent public static void bookTooltip(net.minecraftforge.event.entity.player.ItemTooltipEvent event) {
        if (!openedBook && event.getEntity() != null && event.getItemStack().is(me.zer0m1nd.thaumacont.base.content.TCItems.THAUMONOMICON.get()))
            event.getToolTip().add(Component.translatable("thaumacontinuum.jei.book_creation").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    public static long revision() { return revision; }
    private ClientKnowledge() { }
    public static Optional<PlayerKnowledge> snapshot() {
        requireThread();
        return Optional.ofNullable(knowledge).map(PlayerKnowledge::copy);
    }
    /** Immutable display-only names for recipe viewers that index tooltips on a worker thread. */
    public static java.util.Set<String> knownAspectTags() { return knownAspectTags; }
    @SubscribeEvent
    public static void login(ClientPlayerNetworkEvent.LoggingIn event) {
        requireThread();
        connection = event.getConnection();
        receiver = new KnowledgeTransfer.Receiver(event.getPlayer().getUUID());
        knowledge = null;
        openedBook = false;
        cachedDisplaySnapshot = Optional.empty();
        presentationReader = me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader.empty();
        knownAspectTags = java.util.Set.of();
    }
    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        requireThread();
        if (event.getConnection() == null || event.getConnection() == connection) clear();
    }
    public static void receive(KnowledgeTransfer.Frame frame, Connection source) {
        requireThread();
        var minecraft = Minecraft.getInstance();
        if (receiver == null || source != connection || minecraft.getConnection() == null
                || minecraft.getConnection().getConnection() != source || !source.isConnected()) return;
        try {
            if (receiver.accept(frame)) {
                knowledge = receiver.snapshot().orElseThrow().toKnowledge(TCAspects.catalog());
                openedBook = knowledge.researchMarkers().contains(me.zer0m1nd.thaumacont.base.research.ResearchBookOpening.OPENED);
                revision++;
                var reader = me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader.of(knowledge);
                presentationReader = reader;
                cachedDisplaySnapshot = Optional.of(knowledge.aspectView(aspect -> me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.visible(reader, aspect.tag())));
                knownAspectTags = knowledge.knownAspects().keySet().stream().map(me.zer0m1nd.thaumacont.base.aspect.Aspect::tag)
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());
            }
        } catch (RuntimeException invalid) {
            ThaumaContinuum.LOGGER.error("Invalid Thauma Continuum knowledge synchronization", invalid);
            clear();
            source.disconnect(Component.literal("Unable to synchronize Thauma Continuum knowledge."));
        }
    }
    private static void clear() {
        connection = null;
        receiver = null;
        knowledge = null;
        openedBook = false;
        cachedDisplaySnapshot = Optional.empty();
        presentationReader = me.zer0m1nd.thaumacont.base.api.aspects.AspectViews.Reader.empty();
        knownAspectTags = java.util.Set.of();
        revision++;
    }
    private static void requireThread() {
        if (!Minecraft.getInstance().isSameThread()) throw new IllegalStateException("Client knowledge must be accessed on the client thread");
    }
}
