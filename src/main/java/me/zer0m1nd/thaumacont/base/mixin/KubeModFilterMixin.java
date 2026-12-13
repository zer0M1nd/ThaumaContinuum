package me.zer0m1nd.thaumacont.base.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import me.zer0m1nd.thaumacont.base.migration.SeriesNamespaces;

@Pseudo
@Mixin(targets={"dev.latvian.mods.kubejs.recipe.filter.ModFilter",
        "dev.latvian.mods.kubejs.platform.forge.ingredient.ModIngredient"},remap=false)
public abstract class KubeModFilterMixin {
    @ModifyVariable(method="<init>(Ljava/lang/String;)V",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private static String continuum$canonicalFilter(String id) { return SeriesNamespaces.current(id); }
}
