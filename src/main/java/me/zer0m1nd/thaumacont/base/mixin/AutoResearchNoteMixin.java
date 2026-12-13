package me.zer0m1nd.thaumacont.base.mixin;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Pseudo @Mixin(targets="com.github.tc4auto.service.NoteReader",remap=false)
public abstract class AutoResearchNoteMixin {
    @Inject(method="isResearchNote",at=@At("HEAD"),cancellable=true)
    private static void thaumacont$completed(ItemStack stack,CallbackInfoReturnable<Boolean> cir) {
        if(stack.is(me.zer0m1nd.thaumacont.base.content.TCItems.DISCOVERY.get()))cir.setReturnValue(true);
    }
}
