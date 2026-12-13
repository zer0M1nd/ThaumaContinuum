package me.zer0m1nd.thaumacont.base.mixin;

import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import me.zer0m1nd.thaumacont.base.content.ArcanePedestalBlock;

@Pseudo
@Mixin(targets = "com.hollingsworth.arsnouveau.client.events.ClientPlayerEvent", remap = false)
public abstract class ArsSpellBookPedestalMixin {
    /** Let Forge dispatch a pedestal click before Ars consumes the spell book's block interaction. */
    @Inject(method = "onBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private static void thaumcraft$allowPedestal(PlayerInteractEvent.RightClickBlock event, CallbackInfo callback) {
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof ArcanePedestalBlock) callback.cancel();
    }
}
