package me.zer0m1nd.thaumacont.base.mixin;

import java.util.Map;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import me.zer0m1nd.thaumacont.base.migration.LegacyRecipeFunctions;

@Pseudo
@Mixin(targets="dev.latvian.mods.kubejs.recipe.RecipesEventJS", remap=false)
public abstract class KubeRecipeFunctionsMixin {
    @Shadow @Final @Mutable private Map<String,Object> recipeFunctions;
    @Inject(method="<init>()V",at=@At("RETURN"))
    private void continuum$resolvePreviousRecipeNames(CallbackInfo ci) {
        recipeFunctions=new LegacyRecipeFunctions<>(recipeFunctions);
    }
}
