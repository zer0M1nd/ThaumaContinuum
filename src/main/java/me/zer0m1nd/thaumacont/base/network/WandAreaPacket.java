package me.zer0m1nd.thaumacont.base.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import me.zer0m1nd.thaumacont.base.content.ArchitectFocusItem;
import me.zer0m1nd.thaumacont.base.content.CastingWandItem;
import me.zer0m1nd.thaumacont.base.content.WandFocusItem;
import me.zer0m1nd.thaumacont.base.content.WandParts;

public record WandAreaPacket(InteractionHand hand) {
    public void encode(FriendlyByteBuf buffer) { buffer.writeEnum(hand); }
    public static WandAreaPacket decode(FriendlyByteBuf buffer) { return new WandAreaPacket(buffer.readEnum(InteractionHand.class)); }
    public void handle(ServerPlayer player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        var wand = player.getItemInHand(hand);
        if (wand.getItem() instanceof me.zer0m1nd.thaumacont.base.content.ElementalShovelItem) {
            me.zer0m1nd.thaumacont.base.content.ElementalShovelLayout.orientation(wand,me.zer0m1nd.thaumacont.base.content.ElementalShovelLayout.orientation(wand)+1);
            player.getInventory().setChanged(); player.containerMenu.broadcastChanges(); return;
        }
        if (!(wand.getItem() instanceof CastingWandItem casting) || casting.isSceptre(wand)) return;
        var focus = WandFocusItem.attached(wand);
        if (focus.getItem() instanceof ArchitectFocusItem architect) architect.toggle(wand, player.isShiftKeyDown());
        else if (!(focus.getItem() instanceof WandFocusItem item) || !item.toggle(wand, focus, player, player.isShiftKeyDown())) return;
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
    }
}
