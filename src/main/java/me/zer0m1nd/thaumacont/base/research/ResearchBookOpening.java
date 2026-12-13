package me.zer0m1nd.thaumacont.base.research;

import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import me.zer0m1nd.thaumacont.base.config.TCConfig;
import me.zer0m1nd.thaumacont.base.network.BookOpenPacket;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;

/** The item supplies book identities; all gameplay settings and knowledge come from the server. */
public  class ResearchBookOpening {
    public static final String OPENED = "thaumacontinuum:opened_thaumonomicon";
    private ResearchBookOpening() {}
    public static ServerResearchBook open(ServerPlayer player, InteractionHand hand,
            Predicate<ItemStack> book, Predicate<ItemStack> cheat) {
        me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.observe(me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.Stage.SERVER_ATTEMPT,player.getUUID(),null,"entered");
        ServerResearchBook opening=null;
        try {
            opening = ResearchBookSessions.LIVE.replace(player, () -> new ServerResearchBook(player, hand, book, cheat,
                    KnowledgeSavedData.get(player.getServer()), () -> new ServerResearchBook.Settings(
                            TCConfig.SERVER.researchDifficulty.get(), TCConfig.SERVER.allowCheatSheet.get(), TCConfig.SERVER.disableWarp.get())));
            me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.observe(me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.Stage.SESSION_CREATED,player.getUUID(),opening.token(),"session created");
            var storage = KnowledgeSavedData.get(player.server);
            if (storage.snapshot(player.getUUID()).filter(k -> k.researchMarkers().contains(OPENED)).isEmpty())
                storage.update(player, player.getRandom()::nextInt, k -> k.rememberResearch(OPENED));
            KnowledgeSync.flushBeforeScreen(player);
            me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.observe(me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.Stage.SYNC_SENT,player.getUUID(),opening.token(),"knowledge synchronized");
            TCNetwork.send(player, new BookOpenPacket(opening.token()));
        } catch (RuntimeException failure) {
            me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.observe(me.zer0m1nd.thaumacont.base.api.research.ResearchBookLifecycle.Stage.FAILED,player.getUUID(),opening==null?null:opening.token(),failure.toString());
            if(opening!=null)ResearchBookSessions.LIVE.close(player, opening.token());
            throw failure;
        }
        return opening;
    }
}
