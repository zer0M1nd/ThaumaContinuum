package me.zer0m1nd.thaumacont.base.mixin;

import com.buuz135.functionalstorage.util.IWoodType;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import me.zer0m1nd.thaumacont.base.compat.functionalstorage.DrawerWood;

/** Register before Functional Storage enumerates woods, independent of parallel mod construction. */
@Pseudo
@Mixin(targets = "com.buuz135.functionalstorage.FunctionalStorage", remap = false)
public abstract class FunctionalDrawerWoodMixin {
    @Shadow public static ConcurrentLinkedQueue<IWoodType> WOOD_TYPES;

    @Inject(method = "initModules", at = @At("HEAD"))
    private void thaumcraft$addWoods(CallbackInfo callback) {
        WOOD_TYPES.add(new DrawerWood("greatwood"));
        WOOD_TYPES.add(new DrawerWood("silverwood"));
    }
}
