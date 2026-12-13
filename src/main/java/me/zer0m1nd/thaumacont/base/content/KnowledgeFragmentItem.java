package me.zer0m1nd.thaumacont.base.content;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import me.zer0m1nd.thaumacont.base.aspect.TCAspects;
import me.zer0m1nd.thaumacont.base.network.ScanFeedbackPacket;
import me.zer0m1nd.thaumacont.base.network.TCNetwork;
import me.zer0m1nd.thaumacont.base.research.KnowledgeFragments;
import me.zer0m1nd.thaumacont.base.research.KnowledgeSavedData;
import me.zer0m1nd.thaumacont.base.research.ScanRules;

public  class KnowledgeFragmentItem extends Item implements StoredAspectItem {
    public KnowledgeFragmentItem() { super(new Properties()); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            var rewards = KnowledgeSavedData.get(serverPlayer.getServer()).update(serverPlayer, level.random::nextInt,
                    knowledge -> KnowledgeFragments.consume(knowledge, TCAspects.catalog(), level.random::nextInt));
            if (!player.getAbilities().instabuild) stack.shrink(1);
            TCNetwork.send(serverPlayer, ScanFeedbackPacket.from(new ScanRules.Result(ScanRules.Status.SUCCESS, java.util.Optional.empty(), rewards)));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
