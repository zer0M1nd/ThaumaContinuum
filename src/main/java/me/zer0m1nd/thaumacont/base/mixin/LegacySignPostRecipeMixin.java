package me.zer0m1nd.thaumacont.base.mixin;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import me.zer0m1nd.thaumacont.base.migration.LegacySignPosts;

@Mixin(value = RecipeManager.class, remap = false)
public abstract class LegacySignPostRecipeMixin {
    @Inject(method = {"byKey(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            "m_44043_(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"},
            at = @At("RETURN"), cancellable = true)
    private void continuum$findSignPostRecipe(ResourceLocation id, CallbackInfoReturnable<Optional<? extends Recipe<?>>> result) {
        if (result.getReturnValue().isPresent()) return;
        ResourceLocation target = LegacySignPosts.replacement(id);
        if (target != null) result.setReturnValue(((RecipeManager) (Object) this).byKey(target));
    }
}
